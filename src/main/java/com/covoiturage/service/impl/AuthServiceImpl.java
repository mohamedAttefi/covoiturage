package com.covoiturage.service.impl;

import com.covoiturage.dto.AuthResponse;
import com.covoiturage.dto.RegisterConducteurRequest;
import com.covoiturage.dto.RegisterPassagerRequest;
import com.covoiturage.entity.Conducteur;
import com.covoiturage.entity.Passager;
import com.covoiturage.entity.Utilisateur;
import com.covoiturage.enums.Role;
import com.covoiturage.exception.DuplicateResourceException;
import com.covoiturage.repository.ConducteurRepository;
import com.covoiturage.repository.PassagerRepository;
import com.covoiturage.repository.UtilisateurRepository;
import com.covoiturage.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UtilisateurRepository utilisateurRepository;
    private final ConducteurRepository conducteurRepository;
    private final PassagerRepository passagerRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public AuthResponse registerConducteur(RegisterConducteurRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email);

        if (conducteurRepository.existsByNumeroPermis(request.numeroPermis())) {
            throw new DuplicateResourceException("Ce numéro de permis existe déjà.");
        }

        Utilisateur utilisateur = Utilisateur.builder()
                .email(email)
                .motDePasse(passwordEncoder.encode(request.motDePasse()))
                .role(Role.CONDUCTEUR)
                .build();
        utilisateurRepository.save(utilisateur);

        Conducteur conducteur = new Conducteur();
        conducteur.setNom(request.nom());
        conducteur.setPrenom(request.prenom());
        conducteur.setEmail(email);
        conducteur.setTelephone(request.telephone());
        conducteur.setNumeroPermis(request.numeroPermis());
        conducteur.setUtilisateur(utilisateur);
        utilisateur.setConducteur(conducteur);
        conducteurRepository.save(conducteur);

        return new AuthResponse("Inscription conducteur réussie", email, Role.CONDUCTEUR.name());
    }

    @Override
    @Transactional
    public AuthResponse registerPassager(RegisterPassagerRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email);

        Utilisateur utilisateur = Utilisateur.builder()
                .email(email)
                .motDePasse(passwordEncoder.encode(request.motDePasse()))
                .role(Role.PASSAGER)
                .build();
        utilisateurRepository.save(utilisateur);

        Passager passager = new Passager();
        passager.setNom(request.nom());
        passager.setPrenom(request.prenom());
        passager.setEmail(email);
        passager.setTelephone(request.telephone());
        passager.setUtilisateur(utilisateur);
        utilisateur.setPassager(passager);
        passagerRepository.save(passager);

        return new AuthResponse("Inscription passager réussie", email, Role.PASSAGER.name());
    }

    private void ensureEmailAvailable(String email) {
        if (utilisateurRepository.existsByEmail(email)
                || conducteurRepository.existsByEmailIgnoreCase(email)
                || passagerRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Cet email est déjà utilisé.");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
