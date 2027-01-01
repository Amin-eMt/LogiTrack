package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class KeycloakRegistrationClientTest {
    private static final String ID = "00000000-0000-0000-0000-000000000001";
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder.build(),
            true, "http://keycloak", "logitrack", "registration", "test-secret", "client", "carrier");
    private final RegistrationRequest request = new RegistrationRequest("Test", "User",
            "user@example.invalid", "test-password-only", RegistrationRequest.AccountType.TRANSPORTEUR, "TEST-1", 1000);

    private void tokenAndRole() {
        server.expect(requestTo("http://keycloak/realms/logitrack/protocol/openid-connect/token"))
                .andRespond(withSuccess("{\"access_token\":\"test-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/roles/carrier"))
                .andRespond(withSuccess("{\"name\":\"carrier\"}", MediaType.APPLICATION_JSON));
    }

    @Test
    void createsAccountAndAssignsOnlyCarrierRole() {
        tokenAndRole();
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/users"))
                .andExpect(jsonPath("$.username").value("user@example.invalid"))
                .andExpect(jsonPath("$.credentials[0].temporary").value(false))
                .andExpect(jsonPath("$.enabled").value(false))
                .andRespond(withCreatedEntity(URI.create("http://keycloak/admin/realms/logitrack/users/" + ID)));
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/users/" + ID + "/role-mappings/realm"))
                .andExpect(jsonPath("$[0].name").value("carrier")).andRespond(withNoContent());
        assertThat(client.create(request, request.email()).subject()).isEqualTo(ID);
        server.verify();
    }

    @Test
    void cleansUpWhenRoleAssignmentFails() {
        tokenAndRole();
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/users"))
                .andRespond(withCreatedEntity(URI.create("http://keycloak/admin/realms/logitrack/users/" + ID)));
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/users/" + ID + "/role-mappings/realm"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/users/" + ID))
                .andRespond(withNoContent());
        assertThatThrownBy(() -> client.create(request, request.email()))
                .isInstanceOf(RegistrationUnavailableException.class);
        server.verify();
    }

    @Test
    void duplicateDoesNotDeleteExistingAccount() {
        tokenAndRole();
        server.expect(requestTo("http://keycloak/admin/realms/logitrack/users"))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> client.create(request, request.email())).isInstanceOf(ResourceConflictException.class);
        server.verify();
    }
}
