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

    private final RegistrationDocumentCipher cipher;
    public RegistrationService(KeycloakRegistrationClient keycloak, RegistrationProfileService profiles,
            RegistrationDocumentCipher cipher) {
        this.cipher = cipher;
        this.keycloak = keycloak;
        this.profiles = profiles;
    }

    public record Result(String role, String status, java.util.UUID registrationId) {}
    public Result register(RegistrationRequest request, org.springframework.web.multipart.MultipartFile file) {
        if (request.type() == RegistrationRequest.AccountType.TRANSPORTEUR &&
                (request.immatriculation() == null || request.immatriculation().isBlank()
                 || request.capaciteKg() == null || request.capaciteKg() <= 0)) {
            throw new IllegalArgumentException("Immatriculation et capacité requises");
        }
        boolean carrier = request.type() == RegistrationRequest.AccountType.TRANSPORTEUR;
        if (!carrier && file != null) throw new IllegalArgumentException("Justificatif réservé au transporteur");
        var document = carrier ? cipher.encrypt(file) : null;
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        var created = keycloak.create(request, email);
        try {
            var id = profiles.create(created.subject(), email, request, document);
            return new Result(carrier ? "TRANSPORTEUR" : "CLIENT", carrier ? "PENDING" : "ACTIVE", id);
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
