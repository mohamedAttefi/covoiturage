package com.covoiturage.repository;

import com.covoiturage.entity.Paiement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    boolean existsByReservation_Id(Long reservationId);
}
