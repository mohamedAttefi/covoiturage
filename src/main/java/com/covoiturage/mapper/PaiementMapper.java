package com.covoiturage.mapper;

import com.covoiturage.dto.PaiementResponse;
import com.covoiturage.entity.Paiement;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface PaiementMapper {

    @Mapping(target = "reservationId", source = "reservation.id")
    PaiementResponse toResponse(Paiement paiement);
}
