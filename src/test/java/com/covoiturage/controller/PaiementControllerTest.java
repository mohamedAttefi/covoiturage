package com.covoiturage.controller;

import com.covoiturage.config.SecurityConfig;
import com.covoiturage.dto.PaiementResponse;
import com.covoiturage.enums.ModePaiement;
import com.covoiturage.enums.StatutPaiement;
import com.covoiturage.exception.BusinessRuleException;
import com.covoiturage.exception.DuplicateResourceException;
import com.covoiturage.exception.ForbiddenActionException;
import com.covoiturage.exception.ResourceNotFoundException;
import com.covoiturage.security.CustomUserDetailsService;
import com.covoiturage.security.JwtAuthenticationFilter;
import com.covoiturage.security.JwtService;
import com.covoiturage.security.RestAccessDeniedHandler;
import com.covoiturage.security.RestAuthenticationEntryPoint;
import com.covoiturage.service.PaiementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaiementController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class PaiementControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean PaiementService paiementService;
    @MockitoBean JwtService jwtService;
    @MockitoBean CustomUserDetailsService userDetailsService;

    private static final String VALID_REQUEST = """
            {
              "reservationId": 12,
              "modePaiement": "CARTE"
            }
            """;

    @Test
    @WithMockUser(roles = "PASSAGER")
    void createsPaymentAndReturnsCreated() throws Exception {
        when(paiementService.create(any())).thenReturn(new PaiementResponse(
                21L, 12L, new BigDecimal("125.50"), LocalDateTime.parse("2026-12-16T12:00:00"),
                StatutPaiement.PAYE, ModePaiement.CARTE));

        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(21))
                .andExpect(jsonPath("$.reservationId").value(12))
                .andExpect(jsonPath("$.montant").value(125.50))
                .andExpect(jsonPath("$.statut").value("PAYE"))
                .andExpect(jsonPath("$.modePaiement").value("CARTE"));
    }

    @Test
    @WithMockUser(roles = "PASSAGER")
    void rejectsInvalidRequest() throws Exception {
        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reservationId": null
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(paiementService);
    }

    @Test
    @WithMockUser(roles = "PASSAGER")
    void mapsDuplicatePaymentToConflict() throws Exception {
        when(paiementService.create(any())).thenThrow(new DuplicateResourceException("Payment already exists"));

        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "PASSAGER")
    void mapsOtherPassengersReservationToForbidden() throws Exception {
        when(paiementService.create(any())).thenThrow(new ForbiddenActionException("Not your reservation"));

        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "PASSAGER")
    void mapsCancelledReservationToConflict() throws Exception {
        when(paiementService.create(any())).thenThrow(new BusinessRuleException("Reservation cancelled"));

        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "PASSAGER")
    void mapsMissingReservationToNotFound() throws Exception {
        when(paiementService.create(any())).thenThrow(new ResourceNotFoundException("Reservation not found"));

        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "CONDUCTEUR")
    void rejectsDriver() throws Exception {
        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isForbidden());

        verifyNoInteractions(paiementService);
    }

    @Test
    void rejectsRequestWithoutToken() throws Exception {
        mockMvc.perform(post("/api/paiements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(paiementService);
    }
}
