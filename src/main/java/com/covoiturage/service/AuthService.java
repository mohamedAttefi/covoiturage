package com.covoiturage.service;

import com.covoiturage.dto.AuthResponse;
import com.covoiturage.dto.RegisterConducteurRequest;
import com.covoiturage.dto.RegisterPassagerRequest;

public interface AuthService {
    AuthResponse registerConducteur(RegisterConducteurRequest request);
    AuthResponse registerPassager(RegisterPassagerRequest request);
}
