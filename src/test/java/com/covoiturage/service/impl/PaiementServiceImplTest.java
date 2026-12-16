package com.covoiturage.service.impl;

import com.covoiturage.dto.PaiementRequest;
import com.covoiturage.dto.PaiementResponse;
import com.covoiturage.entity.Paiement;
import com.covoiturage.entity.Passager;
import com.covoiturage.entity.Reservation;
import com.covoiturage.enums.ModePaiement;
import com.covoiturage.enums.Role;
import com.covoiturage.enums.StatutPaiement;
import com.covoiturage.enums.StatutReservation;
import com.covoiturage.exception.BusinessRuleException;
import com.covoiturage.exception.DuplicateResourceException;
import com.covoiturage.exception.ForbiddenActionException;
import com.covoiturage.exception.ResourceNotFoundException;
import com.covoiturage.exception.UnauthorizedException;
import com.covoiturage.mapper.PaiementMapper;
import com.covoiturage.repository.PaiementRepository;
import com.covoiturage.repository.PassagerRepository;
import com.covoiturage.repository.ReservationRepository;
import com.covoiturage.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaiementServiceImplTest {

    @Mock PaiementRepository paiementRepository;
    @Mock ReservationRepository reservationRepository;
    @Mock PassagerRepository passagerRepository;
    @Mock PaiementMapper mapper;
    @InjectMocks PaiementServiceImpl service;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(Role role, Passager passager) {
        AuthenticatedUser user = new AuthenticatedUser(100L, "user@test.com", "password", role, true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        when(passagerRepository.findByUtilisateur_Id(100L)).thenReturn(Optional.ofNullable(passager));
    }

    private Passager passager(long id) {
        Passager passager = new Passager();
        passager.setId(id);
        return passager;
    }

    private Reservation reservation(long id, Passager passager, StatutReservation statut) {
        Reservation reservation = new Reservation();
        reservation.setId(id);
        reservation.setPassager(passager);
        reservation.setMontantTotal(new BigDecimal("125.50"));
        reservation.setStatut(statut);
        return reservation;
    }

    @Test
    void createsPaidPaymentForReservationOwner() {
        Passager passager = passager(7L);
        Reservation reservation = reservation(12L, passager, StatutReservation.CONFIRMEE);
        authenticateAs(Role.PASSAGER, passager);
        when(reservationRepository.findById(12L)).thenReturn(Optional.of(reservation));
        when(paiementRepository.existsByReservation_Id(12L)).thenReturn(false);
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(invocation -> {
            Paiement saved = invocation.getArgument(0);
            saved.setId(21L);
            return saved;
        });
        when(mapper.toResponse(any(Paiement.class))).thenAnswer(invocation -> {
            Paiement saved = invocation.getArgument(0);
            return new PaiementResponse(saved.getId(), saved.getReservation().getId(), saved.getMontant(),
                    saved.getDatePaiement(), saved.getStatut(), saved.getModePaiement());
        });

        PaiementResponse response = service.create(new PaiementRequest(12L, ModePaiement.CARTE));

        ArgumentCaptor<Paiement> paiementCaptor = ArgumentCaptor.forClass(Paiement.class);
        verify(paiementRepository).save(paiementCaptor.capture());
        Paiement paiement = paiementCaptor.getValue();
        assertSame(reservation, paiement.getReservation());
        assertEquals(new BigDecimal("125.50"), paiement.getMontant());
        assertNotNull(paiement.getDatePaiement());
        assertEquals(StatutPaiement.PAYE, paiement.getStatut());
        assertEquals(ModePaiement.CARTE, paiement.getModePaiement());
        assertEquals(21L, response.id());
    }

    @Test
    void rejectsDuplicatePayment() {
        Passager passager = passager(7L);
        authenticateAs(Role.PASSAGER, passager);
        when(reservationRepository.findById(12L))
                .thenReturn(Optional.of(reservation(12L, passager, StatutReservation.CONFIRMEE)));
        when(paiementRepository.existsByReservation_Id(12L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class,
                () -> service.create(new PaiementRequest(12L, ModePaiement.ESPECES)));
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void rejectsPaymentForAnotherPassengersReservation() {
        Passager currentPassager = passager(7L);
        authenticateAs(Role.PASSAGER, currentPassager);
        when(reservationRepository.findById(12L))
                .thenReturn(Optional.of(reservation(12L, passager(8L), StatutReservation.CONFIRMEE)));

        assertThrows(ForbiddenActionException.class,
                () -> service.create(new PaiementRequest(12L, ModePaiement.CARTE)));
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void rejectsDriverWithoutPassengerProfile() {
        authenticateAs(Role.CONDUCTEUR, null);

        assertThrows(ForbiddenActionException.class,
                () -> service.create(new PaiementRequest(12L, ModePaiement.CARTE)));
        verifyNoInteractions(reservationRepository, paiementRepository);
    }

    @Test
    void rejectsPaymentForCancelledReservation() {
        Passager passager = passager(7L);
        authenticateAs(Role.PASSAGER, passager);
        when(reservationRepository.findById(12L))
                .thenReturn(Optional.of(reservation(12L, passager, StatutReservation.ANNULEE)));

        assertThrows(BusinessRuleException.class,
                () -> service.create(new PaiementRequest(12L, ModePaiement.CARTE)));
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void rejectsMissingReservation() {
        authenticateAs(Role.PASSAGER, passager(7L));
        when(reservationRepository.findById(12L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.create(new PaiementRequest(12L, ModePaiement.CARTE)));
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void rejectsUnauthenticatedPaymentCreation() {
        assertThrows(UnauthorizedException.class,
                () -> service.create(new PaiementRequest(12L, ModePaiement.CARTE)));
        verifyNoInteractions(passagerRepository, reservationRepository, paiementRepository);
    }
}
