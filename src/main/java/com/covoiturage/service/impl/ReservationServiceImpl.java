package com.covoiturage.service.impl;

import com.covoiturage.dto.ReservationRequest;
import com.covoiturage.dto.ReservationResponse;
import com.covoiturage.entity.*;
import com.covoiturage.enums.*;
import com.covoiturage.exception.*;
import com.covoiturage.mapper.ReservationMapper;
import com.covoiturage.repository.*;
import com.covoiturage.service.ReservationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Comparator;
import java.math.RoundingMode;
import com.covoiturage.exception.InvalidRequestException;


@Service
@Transactional
public class ReservationServiceImpl implements ReservationService {
    private static final Logger log = LoggerFactory.getLogger(ReservationServiceImpl.class);

    private final ReservationRepository reservationRepository;
    private final PassagerRepository passagerRepository;
    private final TrajetRepository trajetRepository;
    private final ReservationMapper mapper;

    public ReservationServiceImpl(
            ReservationRepository reservationRepository,
            PassagerRepository passagerRepository,
            TrajetRepository trajetRepository,
            ReservationMapper mapper) {
        this.reservationRepository = reservationRepository;
        this.passagerRepository = passagerRepository;
        this.trajetRepository = trajetRepository;
        this.mapper = mapper;
    }

    @Override
    public ReservationResponse create(ReservationRequest request) {

        Passager passager = passagerRepository.findById(request.passagerId())
                .orElseThrow(() -> new ResourceNotFoundException("Passenger not found"));

        Trajet trajet = trajetRepository.findByIdForUpdate(request.trajetId())
                .orElseThrow(() -> new ResourceNotFoundException("Journey not found"));

        if (trajet.getStatut() != StatutTrajet.PUBLIE) {
            throw new BusinessRuleException("Journey is not available");
        }

        PointArret montee = trajet.getPointsArret().stream()
                .filter(p -> p.getId().equals(request.pointMonteeId()))
                .findFirst()
                .orElseThrow(() -> new InvalidRequestException("Boarding stop does not belong to this journey"));

        PointArret descente = trajet.getPointsArret().stream()
                .filter(p -> p.getId().equals(request.pointDescenteId()))
                .findFirst()
                .orElseThrow(() -> new InvalidRequestException("Arrival stop does not belong to this journey"));

        if (montee.getOrdre() >= descente.getOrdre()) {
            throw new InvalidRequestException("The boarding stop must be before the arrival stop");
        }

        if (reservationRepository.existsByPassager_IdAndTrajet_IdAndStatut(
                passager.getId(), trajet.getId(), StatutReservation.CONFIRMEE)) {
            throw new BusinessRuleException("Passenger already has a reservation");
        }

        long reservedSeats = reservationRepository.sumReservedSeats(
                trajet.getId(), StatutReservation.CONFIRMEE);

        if (reservedSeats + request.nombrePlaces() > trajet.getPlacesProposees()) {
            throw new BusinessRuleException("Not enough available seats");
        }

        Reservation reservation = mapper.toEntity(request);
        reservation.setPassager(passager);
        reservation.setTrajet(trajet);
        reservation.setPointMontee(montee);
        reservation.setPointDescente(descente);
        reservation.setMontantTotal(
                descente.getPrixDepuisDepart()
                        .subtract(montee.getPrixDepuisDepart())
                        .multiply(java.math.BigDecimal.valueOf(request.nombrePlaces()))
                        .setScale(2, RoundingMode.HALF_UP)
        );
        reservation.setDateReservation(LocalDateTime.now());
        reservation.setStatut(StatutReservation.CONFIRMEE);

        Reservation saved = reservationRepository.save(reservation);
        log.info("Reservation {} created for passenger {} on journey {}", saved.getId(),
                passager.getId(), trajet.getId());

        if (reservedSeats + request.nombrePlaces() == trajet.getPlacesProposees()) {
            trajet.setStatut(StatutTrajet.COMPLET);
        }

        return mapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReservationResponse> findAll() {
        return reservationRepository.findAll()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReservationResponse findById(Long id) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

        return mapper.toResponse(reservation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReservationResponse> findByPassagerId(Long passagerId, Long requestingPassagerId) {

        if (requestingPassagerId == null || !requestingPassagerId.equals(passagerId)) {
            throw new ForbiddenActionException("A passenger can only view their own reservations");
        }

        if (!passagerRepository.existsById(passagerId)) {
            throw new ResourceNotFoundException("Passenger not found");
        }

        return reservationRepository.findByPassager_Id(passagerId)
                .stream()
                .sorted(Comparator.comparing(
                        Reservation::getDateReservation,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public void cancel(Long id, Long passagerId) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));

        if (passagerId != null && !reservation.getPassager().getId().equals(passagerId)) {
            throw new com.covoiturage.exception.ForbiddenActionException("Only the reservation owner can cancel it");
        }

        if (reservation.getStatut() != StatutReservation.CONFIRMEE) {
            throw new BusinessRuleException("Only a confirmed reservation can be cancelled");
        }

        LocalDateTime departure = reservation.getTrajet()
                .getPointsArret().get(0).getHeurePassage();

        if (LocalDateTime.now().isAfter(departure.minusHours(24))) {
            throw new BusinessRuleException("Cancellation is only allowed 24 hours before departure");
        }

        reservation.setStatut(StatutReservation.ANNULEE);
        log.info("Reservation {} cancelled by passenger {}", id, reservation.getPassager().getId());

        if (reservation.getTrajet().getStatut() == StatutTrajet.COMPLET) {
            reservation.getTrajet().setStatut(StatutTrajet.PUBLIE);
        }
    }

    // Retained for existing service-level callers; the REST API always supplies the owner id.
    public void cancel(Long id) {
        cancel(id, null);
    }
}
