package com.covoiturage.repository;

import com.covoiturage.entity.Passager;
import com.covoiturage.enums.StatutTrajet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface PassagerRepository extends JpaRepository<Passager, Long> {



    //Extraction paginée et triée des passagers confirmés sur un trajet à partir d'un ordre d'arrêt et d'un montant minimal


    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<Passager> findByNomContainingIgnoreCaseOrPrenomContainingIgnoreCaseOrEmailContainingIgnoreCase(
            String nom, String prenom, String email
    );
}
