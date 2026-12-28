package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.dto.CarrierOnboardingRequest;
import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationProfileService {
    private final UtilisateurRepository users;
    private final CarrierOnboardingService carriers;

    private final com.logitrack.identityfleet.repository.CarrierRegistrationReviewRepository reviews;
    public RegistrationProfileService(UtilisateurRepository users, CarrierOnboardingService carriers,
            com.logitrack.identityfleet.repository.CarrierRegistrationReviewRepository reviews) {
        this.reviews = reviews;
        this.users = users;
        this.carriers = carriers;
    }

    @Transactional
    public java.util.UUID create(String subject, String email, RegistrationRequest request,
            RegistrationDocumentCipher.Encrypted document) {
        boolean carrier = request.type() == RegistrationRequest.AccountType.TRANSPORTEUR;
        users.saveAndFlush(new Utilisateur(subject, email, request.nom().trim(), request.prenom().trim(),
                carrier ? Utilisateur.Role.TRANSPORTEUR : Utilisateur.Role.CLIENT));
        if (carrier) {
            carriers.onboard(subject, email, request.prenom().trim() + " " + request.nom().trim(),
                    new CarrierOnboardingRequest(request.immatriculation(), request.capaciteKg()));
            return reviews.saveAndFlush(new com.logitrack.identityfleet.domain.CarrierRegistrationReview(
                subject, email, document.type(), document.ciphertext(), document.nonce())).getId();
        }
        return null;
    }
}
