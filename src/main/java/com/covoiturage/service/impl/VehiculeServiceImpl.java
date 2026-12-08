package com.covoiturage.service.impl;

import com.covoiturage.dto.VehiculeRequest;
import com.covoiturage.dto.VehiculeResponse;
import com.covoiturage.entity.Conducteur;
import com.covoiturage.entity.Vehicule;
import com.covoiturage.exception.BusinessRuleException;
import com.covoiturage.exception.DuplicateResourceException;
import com.covoiturage.exception.ResourceNotFoundException;
import com.covoiturage.mapper.VehiculeMapper;
import com.covoiturage.repository.ConducteurRepository;
import com.covoiturage.repository.TrajetRepository;
import com.covoiturage.repository.VehiculeRepository;
import com.covoiturage.service.VehiculeService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
public class VehiculeServiceImpl implements VehiculeService {

    private final VehiculeRepository vehiculeRepository;
    private final TrajetRepository trajetRepository;
    private final ConducteurRepository conducteurRepository;
    private final VehiculeMapper mapper;

    public VehiculeServiceImpl(
            VehiculeRepository vehiculeRepository, TrajetRepository trajetRepository,
            ConducteurRepository conducteurRepository,
            VehiculeMapper mapper) {
        this.vehiculeRepository = vehiculeRepository;
        this.trajetRepository = trajetRepository;
        this.conducteurRepository = conducteurRepository;
        this.mapper = mapper;
    }

    private Conducteur getAuthenticatedConducteur() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return conducteurRepository.findByUtilisateur_Email(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Driver profile not found"));
    }

    @Override
    public VehiculeResponse create(VehiculeRequest request) {

        if (vehiculeRepository.existsByImmatriculation(request.immatriculation())) {
            throw new DuplicateResourceException("Immatriculation already exists");
        }

        Conducteur conducteur = getAuthenticatedConducteur();

        Vehicule vehicule = mapper.toEntity(request);
        vehicule.setConducteur(conducteur);

        return mapper.toResponse(vehiculeRepository.save(vehicule));
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehiculeResponse> findAll() {
        return vehiculeRepository.findAll()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public VehiculeResponse findById(Long id) {
        Vehicule vehicule = vehiculeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        return mapper.toResponse(vehicule);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehiculeResponse> findByConducteurId(Long conducteurId) {
        if (!conducteurRepository.existsById(conducteurId)) {
            throw new ResourceNotFoundException("Driver not found");
        }

        return vehiculeRepository.findByConducteur_Id(conducteurId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public VehiculeResponse update(Long id, VehiculeRequest request) {

        Conducteur conducteur = getAuthenticatedConducteur();

        Vehicule vehicule = vehiculeRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Vehicle not found"));

        if (!vehicule.getConducteur().getId().equals(conducteur.getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You cannot modify another driver's vehicle"
            );
        }

        if (!vehicule.getImmatriculation().equals(request.immatriculation())
                && vehiculeRepository.existsByImmatriculation(request.immatriculation())) {
            throw new DuplicateResourceException("Immatriculation already exists");
        }
        vehicule.setMarque(request.marque());
        vehicule.setModele(request.modele());
        vehicule.setImmatriculation(request.immatriculation());
        vehicule.setCouleur(request.couleur());
        vehicule.setCapacite(request.capacite());


        return mapper.toResponse(vehiculeRepository.save(vehicule));
    }

    @Override
    public void delete(Long id) {

        Conducteur conducteur = getAuthenticatedConducteur();

        Vehicule vehicule = vehiculeRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Vehicle not found"));

        if (!vehicule.getConducteur().getId().equals(conducteur.getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You cannot delete another driver's vehicle"
            );
        }

        if (trajetRepository.existsByVehicule_Id(id)) {
            throw new BusinessRuleException(
                    "Cannot delete a vehicle associated with a journey"
            );
        }

        vehiculeRepository.delete(vehicule);
    }
}