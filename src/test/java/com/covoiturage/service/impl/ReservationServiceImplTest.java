package com.covoiturage.service.impl;

import com.covoiturage.dto.ReservationRequest;
import com.covoiturage.dto.ReservationResponse;
import com.covoiturage.entity.*;
import com.covoiturage.enums.StatutReservation;
import com.covoiturage.enums.StatutTrajet;
import com.covoiturage.exception.BusinessRuleException;
import com.covoiturage.exception.ForbiddenActionException;
import com.covoiturage.exception.InvalidRequestException;
import com.covoiturage.mapper.ReservationMapper;
import com.covoiturage.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceImplTest {
    @Mock ReservationRepository reservationRepository;
    @Mock PassagerRepository passagerRepository;
    @Mock TrajetRepository trajetRepository;
    @Mock ReservationMapper mapper;
    @InjectMocks ReservationServiceImpl service;

    private Passager passenger(long id) {
        Passager passenger = new Passager();
        passenger.setId(id);
        return passenger;
    }

    private PointArret stop(long id, int order, String price, LocalDateTime time) {
        PointArret stop = new PointArret();
        stop.setId(id);
        stop.setOrdre(order);
        stop.setPrixDepuisDepart(new BigDecimal(price));
        stop.setHeurePassage(time);
        return stop;
    }

    private Trajet journey(StatutTrajet status, int seats) {
        LocalDateTime departure = LocalDateTime.now().plusDays(4);
        Trajet journey = new Trajet();
        journey.setId(3L);
        journey.setStatut(status);
        journey.setPlacesProposees(seats);
        journey.setPointsArret(List.of(
                stop(10L, 0, "0.00", departure),
                stop(11L, 1, "40.00", departure.plusHours(1)),
                stop(12L, 2, "120.00", departure.plusHours(3))));
        return journey;
    }

    private void arrangeCreate(Passager passenger, Trajet journey, long reserved) {
        when(passagerRepository.findById(passenger.getId())).thenReturn(Optional.of(passenger));
        when(trajetRepository.findByIdForUpdate(journey.getId())).thenReturn(Optional.of(journey));
        lenient().when(reservationRepository.existsByPassager_IdAndTrajet_IdAndStatut(
                passenger.getId(), journey.getId(), StatutReservation.CONFIRMEE)).thenReturn(false);
        lenient().when(reservationRepository.sumReservedSeats(journey.getId(), StatutReservation.CONFIRMEE))
                .thenReturn(reserved);
    }

    @Test
    void calculatesSegmentPriceAndMovesJourneyToFull() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.PUBLIE, 2);
        Reservation entity = new Reservation();
        when(mapper.toEntity(any())).thenReturn(entity);
        when(reservationRepository.save(entity)).thenReturn(entity);
        arrangeCreate(passenger, journey, 1);

        ReservationResponse response = service.create(new ReservationRequest(1L, 3L, 11L, 12L, 1));

        assertEquals(new BigDecimal("80.00"), entity.getMontantTotal());
        assertEquals(StatutTrajet.COMPLET, journey.getStatut());
        assertSame(passenger, entity.getPassager());
        assertSame(journey.getPointsArret().get(1), entity.getPointMontee());
        assertNotNull(entity.getDateReservation());
        verify(reservationRepository).save(entity);
    }

    @Test
    void rejectsBookingOnUnavailableJourney() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.ANNULE, 2);
        arrangeCreate(passenger, journey, 0);
        assertThrows(BusinessRuleException.class,
                () -> service.create(new ReservationRequest(1L, 3L, 10L, 12L, 1)));
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void rejectsIncorrectStopDirection() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.PUBLIE, 3);
        arrangeCreate(passenger, journey, 0);
        assertThrows(InvalidRequestException.class,
                () -> service.create(new ReservationRequest(1L, 3L, 12L, 11L, 1)));
    }

    @Test
    void rejectsDuplicateConfirmedBooking() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.PUBLIE, 3);
        when(passagerRepository.findById(1L)).thenReturn(Optional.of(passenger));
        when(trajetRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(journey));
        when(reservationRepository.existsByPassager_IdAndTrajet_IdAndStatut(
                1L, 3L, StatutReservation.CONFIRMEE)).thenReturn(true);
        assertThrows(BusinessRuleException.class,
                () -> service.create(new ReservationRequest(1L, 3L, 10L, 12L, 1)));
    }

    @Test
    void rejectsBookingWhenNoSeatsRemain() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.PUBLIE, 3);
        arrangeCreate(passenger, journey, 3);
        assertThrows(BusinessRuleException.class,
                () -> service.create(new ReservationRequest(1L, 3L, 10L, 12L, 1)));
    }

    @Test
    void rejectsCancellationInsideTwentyFourHours() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.COMPLET, 1);
        journey.getPointsArret().get(0).setHeurePassage(LocalDateTime.now().plusHours(12));
        Reservation reservation = new Reservation();
        reservation.setPassager(passenger);
        reservation.setTrajet(journey);
        reservation.setStatut(StatutReservation.CONFIRMEE);
        when(reservationRepository.findById(8L)).thenReturn(Optional.of(reservation));
        assertThrows(BusinessRuleException.class, () -> service.cancel(8L, 1L));
        assertEquals(StatutReservation.CONFIRMEE, reservation.getStatut());
        assertEquals(StatutTrajet.COMPLET, journey.getStatut());
    }

    @Test
    void rejectsCancellationByAnotherPassenger() {
        Reservation reservation = new Reservation();
        reservation.setPassager(passenger(1L));
        when(reservationRepository.findById(8L)).thenReturn(Optional.of(reservation));
        assertThrows(ForbiddenActionException.class, () -> service.cancel(8L, 2L));
    }

    @Test
    void cancellationReopensFullJourney() {
        Passager passenger = passenger(1L);
        Trajet journey = journey(StatutTrajet.COMPLET, 1);
        Reservation reservation = new Reservation();
        reservation.setPassager(passenger);
        reservation.setTrajet(journey);
        reservation.setStatut(StatutReservation.CONFIRMEE);
        when(reservationRepository.findById(8L)).thenReturn(Optional.of(reservation));

        service.cancel(8L, 1L);

        assertEquals(StatutReservation.ANNULEE, reservation.getStatut());
        assertEquals(StatutTrajet.PUBLIE, journey.getStatut());
    }

    @Test
    void returnsPassengerHistoryNewestFirst() {
        LocalDateTime now = LocalDateTime.now();
        Reservation older = new Reservation();
        older.setDateReservation(now.minusDays(1));
        older.setId(1L);
        Reservation newer = new Reservation();
        newer.setDateReservation(now);
        newer.setId(2L);
        when(passagerRepository.existsById(1L)).thenReturn(true);
        when(reservationRepository.findByPassager_Id(1L)).thenReturn(List.of(older, newer));
        when(mapper.toResponse(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation r = invocation.getArgument(0);
            return new ReservationResponse(r.getId(), 1L, 3L, 10L, 12L, 1,
                    BigDecimal.ONE, r.getDateReservation(), r.getStatut());
        });

        List<ReservationResponse> result = service.findByPassagerId(1L, 1L);

        assertEquals(List.of(2L, 1L), result.stream().map(ReservationResponse::id).toList());
    }

    @Test
    void refusesPassengerHistoryRequestForDifferentPassenger() {
        assertThrows(ForbiddenActionException.class, () -> service.findByPassagerId(1L, 2L));
        verifyNoInteractions(passagerRepository, reservationRepository);
    }
}
