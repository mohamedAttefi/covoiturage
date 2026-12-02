
package com.covoiturage.controller;

import com.covoiturage.dto.AuthResponse;
import com.covoiturage.dto.RegisterConducteurRequest;
import com.covoiturage.dto.RegisterPassagerRequest;
import com.covoiturage.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register/conducteur")
    public ResponseEntity<AuthResponse> registerConducteur(
            @Valid @RequestBody RegisterConducteurRequest request) {

        AuthResponse response = authService.registerConducteur(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/register/passager")
    public ResponseEntity<AuthResponse> registerPassager(
            @Valid @RequestBody RegisterPassagerRequest request) {

        AuthResponse response = authService.registerPassager(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
