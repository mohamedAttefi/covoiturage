package com.covoiturage.service.impl;

import com.covoiturage.dto.PaiementRequest;
import com.covoiturage.dto.PaiementResponse;
import com.covoiturage.entity.Paiement;
import com.covoiturage.entity.Passager;
import com.covoiturage.entity.Reservation;
import com.covoiturage.enums.StatutPaiement;
import com.covoiturage.enums.StatutReservation;
import com.covoiturage.exception.BusinessRuleException;
import com.covoiturage.exception.DuplicateResourceException;
import com.covoiturage.exception.ForbiddenActionException;
import com.covoiturage.exception.ResourceNotFoundException;
import com.covoiturage.mapper.PaiementMapper;
import com.covoiturage.repository.PaiementRepository;
import com.covoiturage.repository.PassagerRepository;
import com.covoiturage.repository.ReservationRepository;
import com.covoiturage.security.SecurityUtils;
import com.covoiturage.service.PaiementService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class PaiementServiceImpl implements PaiementService {

    private final PaiementRepository paiementRepository;
    private final ReservationRepository reservationRepository;
    private final PassagerRepository passagerRepository;
    private final PaiementMapper mapper;

    public PaiementServiceImpl(
            PaiementRepository paiementRepository,
            ReservationRepository reservationRepository,
            PassagerRepository passagerRepository,
            PaiementMapper mapper) {
        this.paiementRepository = paiementRepository;
        this.reservationRepository = reservationRepository;
        this.passagerRepository = passagerRepository;
        this.mapper = mapper;
    }

    @Override
    public PaiementResponse create(PaiementRequest request) {
        Long utilisateurId = SecurityUtils.currentUser().id();
        Passager passager = passagerRepository.findByUtilisateur_Id(utilisateurId)
                .orElseThrow(() -> new ForbiddenActionException("Profil passager introuvable pour cet utilisateur"));

        Reservation reservation = reservationRepository.findById(request.reservationId())
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

        if (reservation.getPassager() == null
                || !reservation.getPassager().getId().equals(passager.getId())) {
            throw new ForbiddenActionException("Vous ne pouvez payer que vos propres réservations");
        }

        if (reservation.getStatut() == StatutReservation.ANNULEE) {
            throw new BusinessRuleException("Cannot pay for a cancelled reservation");
        }

        if (paiementRepository.existsByReservation_Id(reservation.getId())) {
            throw new DuplicateResourceException("Reservation already has a payment");
        }

        Paiement paiement = new Paiement();
        paiement.setReservation(reservation);
        paiement.setMontant(reservation.getMontantTotal());
        paiement.setDatePaiement(LocalDateTime.now());
        paiement.setStatut(StatutPaiement.PAYE);
        paiement.setModePaiement(request.modePaiement());

        return mapper.toResponse(paiementRepository.save(paiement));
    }
}
