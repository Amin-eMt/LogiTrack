package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    private final KeycloakRegistrationClient keycloak = mock(KeycloakRegistrationClient.class);
    private final RegistrationProfileService profiles = mock(RegistrationProfileService.class);
    private final RegistrationService service = new RegistrationService(keycloak, profiles);

    private RegistrationRequest request(RegistrationRequest.AccountType type, String plate, Integer capacity) {
        return new RegistrationRequest("Test", "User", "USER@example.invalid", "test-password-only",
                type, plate, capacity);
    }

    @Test
    void createsClientProfileWithKeycloakSubject() {
        var request = request(RegistrationRequest.AccountType.CLIENT, null, null);
        when(keycloak.create(request, "user@example.invalid"))
                .thenReturn(new KeycloakRegistrationClient.Created("subject", "test-token"));
        service.register(request);
        verify(profiles).create("subject", "user@example.invalid", request);
    }

    @Test
    void carrierRequiresVehicleBeforeCreatingAccount() {
        assertThatThrownBy(() -> service.register(request(RegistrationRequest.AccountType.TRANSPORTEUR, "", 0)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(keycloak, profiles);
    }

    @Test
    void failedProfileCreationRemovesOnlyTheNewKeycloakAccount() {
        var request = request(RegistrationRequest.AccountType.TRANSPORTEUR, "TEST-1", 1000);
        var created = new KeycloakRegistrationClient.Created("subject", "test-token");
        when(keycloak.create(request, "user@example.invalid")).thenReturn(created);
        when(keycloak.remove(created)).thenReturn(true);
        doThrow(new ResourceConflictException("Immatriculation déjà utilisée"))
                .when(profiles).create("subject", "user@example.invalid", request);
        assertThatThrownBy(() -> service.register(request)).isInstanceOf(ResourceConflictException.class);
        verify(keycloak).remove(created);
    }

    @Test
    void unavailableKeycloakDoesNotCreateLocalProfile() {
        var request = request(RegistrationRequest.AccountType.CLIENT, null, null);
        when(keycloak.create(request, "user@example.invalid")).thenThrow(new RegistrationUnavailableException());
        assertThatThrownBy(() -> service.register(request)).isInstanceOf(RegistrationUnavailableException.class);
        verifyNoInteractions(profiles);
    }
}
