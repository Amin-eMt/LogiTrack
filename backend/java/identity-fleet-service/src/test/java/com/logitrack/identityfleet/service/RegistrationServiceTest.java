package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    private final KeycloakRegistrationClient keycloak = mock(KeycloakRegistrationClient.class);
    private final RegistrationProfileService profiles = mock(RegistrationProfileService.class);
    private final RegistrationDocumentCipher cipher = mock(RegistrationDocumentCipher.class);
    private final RegistrationService service = new RegistrationService(keycloak, profiles, cipher);
    private final MockMultipartFile file = new MockMultipartFile("document", "test.pdf", "application/pdf", new byte[]{1});
    private RegistrationRequest request(RegistrationRequest.AccountType type, String plate, Integer capacity) {
        return new RegistrationRequest("Test", "User", "USER@example.invalid", "test-password-only", type, plate, capacity);
    }
    @Test void clientIsActive() {
        var req = request(RegistrationRequest.AccountType.CLIENT, null, null);
        when(keycloak.create(req, "user@example.invalid")).thenReturn(new KeycloakRegistrationClient.Created("subject", "token"));
        assertThat(service.register(req, null).status()).isEqualTo("ACTIVE");
        verify(profiles).create("subject", "user@example.invalid", req, null);
    }
    @Test void carrierIsPendingWithReviewId() {
        var req = request(RegistrationRequest.AccountType.TRANSPORTEUR, "TEST-1", 1000);
        var encrypted = new RegistrationDocumentCipher.Encrypted("application/pdf", new byte[]{2}, new byte[12]);
        var id = UUID.randomUUID();
        when(cipher.encrypt(file)).thenReturn(encrypted);
        when(keycloak.create(req, "user@example.invalid")).thenReturn(new KeycloakRegistrationClient.Created("subject", "token"));
        when(profiles.create("subject", "user@example.invalid", req, encrypted)).thenReturn(id);
        assertThat(service.register(req, file)).isEqualTo(new RegistrationService.Result("TRANSPORTEUR", "PENDING", id));
        verify(keycloak, never()).enable(anyString());
    }
    @Test void carrierRequiresVehicleBeforeCreatingAccount() {
        assertThatThrownBy(() -> service.register(request(RegistrationRequest.AccountType.TRANSPORTEUR, "", 0), file))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(keycloak, profiles);
    }
    @Test void failedProfileCreationRemovesOnlyNewAccount() {
        var req = request(RegistrationRequest.AccountType.CLIENT, null, null);
        var created = new KeycloakRegistrationClient.Created("subject", "token");
        when(keycloak.create(req, "user@example.invalid")).thenReturn(created);
        doThrow(new ResourceConflictException("duplicate")).when(profiles).create("subject", "user@example.invalid", req, null);
        assertThatThrownBy(() -> service.register(req, null)).isInstanceOf(ResourceConflictException.class);
        verify(keycloak).remove(created);
    }
    @Test void unavailableKeycloakDoesNotCreateProfile() {
        var req = request(RegistrationRequest.AccountType.CLIENT, null, null);
        when(keycloak.create(req, "user@example.invalid")).thenThrow(new RegistrationUnavailableException());
        assertThatThrownBy(() -> service.register(req, null)).isInstanceOf(RegistrationUnavailableException.class);
        verifyNoInteractions(profiles);
    }
}
