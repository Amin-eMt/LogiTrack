package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class RegistrationService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    private final KeycloakRegistrationClient keycloak;
    private final RegistrationProfileService profiles;

    public RegistrationService(KeycloakRegistrationClient keycloak, RegistrationProfileService profiles) {
        this.keycloak = keycloak;
        this.profiles = profiles;
    }

    public void register(RegistrationRequest request) {
        if (request.type() == RegistrationRequest.AccountType.TRANSPORTEUR &&
                (request.immatriculation() == null || request.immatriculation().isBlank()
                 || request.capaciteKg() == null || request.capaciteKg() <= 0)) {
            throw new IllegalArgumentException("Immatriculation et capacité requises");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        var created = keycloak.create(request, email);
        try {
            profiles.create(created.subject(), email, request);
        } catch (RuntimeException ex) {
            log.warn("Registration profile creation failed ({})", ex.getClass().getSimpleName());
            if (!keycloak.remove(created)) {
                log.error("Keycloak registration cleanup failed; manual reconciliation required");
            }
            if (ex instanceof ResourceConflictException conflict) throw conflict;
            if (ex instanceof DataIntegrityViolationException) {
                throw new ResourceConflictException("Cette adresse ou immatriculation est déjà enregistrée");
            }
            throw new RegistrationUnavailableException();
        }
    }
}
