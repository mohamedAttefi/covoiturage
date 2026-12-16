package com.covoiturage.dto;

import com.covoiturage.enums.ModePaiement;
import jakarta.validation.constraints.NotNull;

public record PaiementRequest(
        @NotNull
        Long reservationId,

        @NotNull
        ModePaiement modePaiement
) {
}
