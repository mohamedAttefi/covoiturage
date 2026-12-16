package com.covoiturage.mapper;

import com.covoiturage.dto.PassagerResponse;
import com.covoiturage.entity.Passager;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PassagerMapperTest {

    private final PassagerMapper mapper = Mappers.getMapper(PassagerMapper.class);

    @Test
    void mapsPassengerToResponse() {
        Passager passager = new Passager();
        passager.setId(42L);
        passager.setNom("Bahmoun");
        passager.setPrenom("Younes");
        passager.setEmail("younes@example.com");
        passager.setTelephone("0612345678");

        PassagerResponse response = mapper.toResponse(passager);

        assertEquals(42L, response.id());
        assertEquals("Bahmoun", response.nom());
        assertEquals("Younes", response.prenom());
        assertEquals("younes@example.com", response.email());
        assertEquals("0612345678", response.telephone());
    }

    @Test
    void mapsNullPassengerToNull() {
        assertNull(mapper.toResponse(null));
    }
}
