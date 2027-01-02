package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.CarrierRegistrationReview;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.repository.CarrierRegistrationReviewRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CarrierReviewServiceTest {
    private final CarrierRegistrationReviewRepository repo = mock(CarrierRegistrationReviewRepository.class);
    private final KeycloakRegistrationClient keycloak = mock(KeycloakRegistrationClient.class);
    private final CarrierReviewService service = new CarrierReviewService(repo, mock(RegistrationDocumentCipher.class), keycloak);
    private final UUID id = UUID.randomUUID();
    private final CarrierRegistrationReview review = new CarrierRegistrationReview("subject", "x@example.invalid",
        "application/pdf", new byte[]{1}, new byte[12]);
    @Test void approvalEnablesAndErasesDocument() {
        when(repo.lockById(id)).thenReturn(Optional.of(review));
        new CarrierReviewService.Decisions(service, keycloak).approve(id, "admin");
        verify(keycloak).enable("subject");
        assertThat(review.getStatus()).isEqualTo(CarrierRegistrationReview.Status.APPROVED);
        assertThat(review.getCiphertext()).isNull();
    }
    @Test void failedActivationRemainsRetryableAndCannotBeRejected() {
        when(repo.lockById(id)).thenReturn(Optional.of(review));
        doThrow(new RuntimeException()).when(keycloak).enable("subject");
        assertThatThrownBy(() -> new CarrierReviewService.Decisions(service, keycloak).approve(id, "admin"))
            .isInstanceOf(RuntimeException.class);
        assertThat(review.getStatus()).isEqualTo(CarrierRegistrationReview.Status.APPROVING);
        assertThatThrownBy(() -> service.reject(id, "admin")).isInstanceOf(ResourceConflictException.class);
    }
    @Test void rejectionErasesDocumentAndPreventsApproval() {
        when(repo.lockById(id)).thenReturn(Optional.of(review));
        service.reject(id, "admin");
        assertThat(review.getCiphertext()).isNull();
        assertThatThrownBy(() -> service.prepareApproval(id, "admin")).isInstanceOf(ResourceConflictException.class);
        verifyNoInteractions(keycloak);
    }
}
