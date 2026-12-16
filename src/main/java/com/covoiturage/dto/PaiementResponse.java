package com.covoiturage.dto;

import com.covoiturage.enums.ModePaiement;
import com.covoiturage.enums.StatutPaiement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaiementResponse(
        Long id,
        Long reservationId,
        BigDecimal montant,
        LocalDateTime datePaiement,
        StatutPaiement statut,
        ModePaiement modePaiement
) {
}
