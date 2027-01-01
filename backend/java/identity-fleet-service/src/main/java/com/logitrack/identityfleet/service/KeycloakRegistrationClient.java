package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Confidential Keycloak admin client. Credentials stay on the server. */
@Component
public class KeycloakRegistrationClient {
    private static final Logger log = LoggerFactory.getLogger(KeycloakRegistrationClient.class);
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};
    private final RestClient http;
    private final boolean enabled;
    private final String base, realm, clientId, clientSecret, clientRole, carrierRole;

    @Autowired
    public KeycloakRegistrationClient(
            @Value("${logitrack.registration.enabled:false}") boolean enabled,
            @Value("${logitrack.registration.keycloak-base-url:}") String base,
            @Value("${logitrack.registration.realm:logitrack}") String realm,
            @Value("${logitrack.registration.client-id:}") String clientId,
            @Value("${logitrack.registration.client-secret:}") String clientSecret,
            @Value("${logitrack.registration.client-role:client}") String clientRole,
            @Value("${logitrack.registration.carrier-role:carrier}") String carrierRole) {
        this(createHttp(), enabled, base, realm, clientId, clientSecret, clientRole, carrierRole);
    }

    KeycloakRegistrationClient(RestClient http, boolean enabled, String base, String realm,
            String clientId, String clientSecret, String clientRole, String carrierRole) {
        this.http = http;
        this.enabled = enabled;
        this.base = base.replaceAll("/+$", "");
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.clientRole = clientRole;
        this.carrierRole = carrierRole;
    }

    private static RestClient createHttp() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory).build();
    }

    public record Created(String subject, String token) {
        @Override public String toString() { return "Created[redacted]"; }
    }

    public Created create(RegistrationRequest request, String email) {
        if (!enabled || base.isBlank() || clientId.isBlank() || clientSecret.isBlank()
                || !clientRole.equals("client") || !(carrierRole.equals("carrier") || carrierRole.equals("transporteur"))) {
            throw new RegistrationUnavailableException();
        }
        String token = token();
        String roleName = request.type() == RegistrationRequest.AccountType.CLIENT ? clientRole : carrierRole;
        String admin = base + "/admin/realms/" + realm;
        String id = null;
        boolean creatingUser = false;
        String stage = "role lookup";
        try {
            Map<String, Object> role = http.get().uri(admin + "/roles/{role}", roleName)
                    .headers(h -> h.setBearerAuth(token)).retrieve().body(MAP);
            if (role == null || !roleName.equals(role.get("name"))) {
                log.warn("Keycloak registration role response is invalid");
                throw new RegistrationUnavailableException();
            }
            var user = Map.of("username", email, "email", email, "firstName", request.prenom().trim(),
                    "lastName", request.nom().trim(), "enabled", request.type() == RegistrationRequest.AccountType.CLIENT, "emailVerified", false,
                    "credentials", List.of(Map.of("type", "password", "value", request.password(), "temporary", false)));
            creatingUser = true;
            stage = "user creation";
            var response = http.post().uri(admin + "/users").headers(h -> h.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON).body(user).retrieve().toBodilessEntity();
            creatingUser = false;
            if (response.getStatusCode() != HttpStatus.CREATED || response.getHeaders().getLocation() == null) {
                log.warn("Keycloak registration creation response is incomplete (HTTP {})", response.getStatusCode().value());
                throw new RegistrationUnavailableException();
            }
            String path = response.getHeaders().getLocation().getPath();
            id = UUID.fromString(path.substring(path.lastIndexOf('/') + 1)).toString();
            stage = "role assignment";
            http.post().uri(admin + "/users/{id}/role-mappings/realm", id)
                    .headers(h -> h.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(role)).retrieve().toBodilessEntity();
            return new Created(id, token);
        } catch (RestClientResponseException ex) {
            log.warn("Keycloak registration failed at {} (HTTP {})", stage, ex.getStatusCode().value());
            if (id != null) remove(new Created(id, token));
            if (ex.getStatusCode().value() == 409 && creatingUser) {
                throw new ResourceConflictException("Un compte utilise déjà cette adresse e-mail");
            }
            if (ex.getStatusCode().value() == 400 && creatingUser) {
                throw new IllegalArgumentException("Informations ou mot de passe refusés par Keycloak");
            }
            throw new RegistrationUnavailableException();
        } catch (RestClientException | IllegalArgumentException ex) {
            log.warn("Keycloak registration failed at {} ({})", stage, ex.getClass().getSimpleName());
            if (id != null) remove(new Created(id, token));
            throw new RegistrationUnavailableException();
        }
    }

    /** Enable only an account whose subject was read from a locked review. */
    public void enable(String subject) {
        if (!enabled || base.isBlank() || clientId.isBlank() || clientSecret.isBlank())
            throw new RegistrationUnavailableException();
        String id;
        try { id = UUID.fromString(subject).toString(); }
        catch (IllegalArgumentException ex) { throw new RegistrationUnavailableException(); }
        String access = token();
        try {
            http.put().uri(base + "/admin/realms/{realm}/users/{id}", realm, id)
                .headers(h -> h.setBearerAuth(access)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", true)).retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            log.warn("Keycloak activation failed ({})", ex.getClass().getSimpleName());
            throw new RegistrationUnavailableException();
        }
    }

    private String token() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        try {
            Map<String, Object> result = http.post().uri(base + "/realms/{realm}/protocol/openid-connect/token", realm)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(MAP);
            if (result == null || !(result.get("access_token") instanceof String value) || value.isBlank()) {
                throw new RegistrationUnavailableException();
            }
            return value;
        } catch (RestClientException ex) {
            log.warn("Keycloak registration token unavailable ({})", ex.getClass().getSimpleName());
            throw new RegistrationUnavailableException();
        }
    }

    /** Best-effort compensation only for a user created by this request. */
    public boolean remove(Created created) {
        try {
            http.delete().uri(base + "/admin/realms/{realm}/users/{id}", realm, created.subject())
                    .headers(h -> h.setBearerAuth(created.token())).retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException ex) {
            return false;
        }
    }
}
