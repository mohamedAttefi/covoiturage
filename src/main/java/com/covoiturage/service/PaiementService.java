package com.covoiturage.service;

import com.covoiturage.dto.PaiementRequest;
import com.covoiturage.dto.PaiementResponse;

public interface PaiementService {

    PaiementResponse create(PaiementRequest request);
}
