package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.CarrierRegistrationReview;
import com.logitrack.identityfleet.domain.CarrierRegistrationReview.Status;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.exception.ResourceNotFoundException;
import com.logitrack.identityfleet.repository.CarrierRegistrationReviewRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CarrierReviewService {
    private final CarrierRegistrationReviewRepository reviews;
    private final RegistrationDocumentCipher cipher;
    private final KeycloakRegistrationClient keycloak;
    public CarrierReviewService(CarrierRegistrationReviewRepository reviews, RegistrationDocumentCipher cipher,
            KeycloakRegistrationClient keycloak) {
        this.reviews = reviews; this.cipher = cipher; this.keycloak = keycloak;
    }
    public record Summary(UUID id, String email, Status status, java.time.Instant createdAt) {}
    public record Document(String type, byte[] bytes) {
        @Override public String toString() { return "Document[redacted]"; }
    }
    private Summary summary(CarrierRegistrationReview r) {
        return new Summary(r.getId(), r.getEmail(), r.getStatus(), r.getCreatedAt());
    }
    private CarrierRegistrationReview locked(UUID id) {
        return reviews.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Dossier introuvable"));
    }
    @Transactional(readOnly = true)
    public Page<Summary> pending(int page, int size) {
        return reviews.findByStatusIn(java.util.List.of(Status.PENDING, Status.APPROVING),
                PageRequest.of(page, size, org.springframework.data.domain.Sort.by("createdAt", "id")))
                .map(this::summary);
    }
    @Transactional
    public Document document(UUID id) {
        var r = locked(id);
        if (r.getCiphertext() == null) throw new ResourceNotFoundException("Justificatif indisponible");
        return new Document(r.getDocumentType(), cipher.decrypt(r.getCiphertext(), r.getNonce()));
    }
    // Commit APPROVING before enabling the account. A failed Keycloak call can be retried.
    @Transactional
    public String prepareApproval(UUID id, String admin) {
        var r = locked(id);
        if (r.getStatus() == Status.APPROVED) return null;
        if (r.getStatus() != Status.PENDING && r.getStatus() != Status.APPROVING)
            throw new ResourceConflictException("Dossier déjà refusé");
        if (r.getStatus() == Status.PENDING) r.approving(admin);
        return r.getSubject();
    }
    @Transactional
    public Summary finishApproval(UUID id, String admin) {
        var r = locked(id);
        if (r.getStatus() == Status.APPROVED) return summary(r);
        if (r.getStatus() != Status.APPROVING) throw new ResourceConflictException("État du dossier invalide");
        r.finish(Status.APPROVED, admin);
        return summary(r);
    }
    @Transactional
    public Summary reject(UUID id, String admin) {
        var r = locked(id);
        if (r.getStatus() == Status.REJECTED) return summary(r);
        if (r.getStatus() != Status.PENDING) throw new ResourceConflictException("Dossier déjà traité");
        r.finish(Status.REJECTED, admin);
        return summary(r);
    }
    public static class Decisions {
        private final CarrierReviewService reviews;
        private final KeycloakRegistrationClient keycloak;
        public Decisions(CarrierReviewService reviews, KeycloakRegistrationClient keycloak) {
            this.reviews = reviews; this.keycloak = keycloak;
        }
        public Summary approve(UUID id, String admin) {
            String subject = reviews.prepareApproval(id, admin);
            if (subject != null) keycloak.enable(subject);
            return reviews.finishApproval(id, admin);
        }
    }
}
