package com.logitrack.shipmentservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Obtains and briefly caches Shipment's service token for authenticated Fleet calls. */
@Component
@ConditionalOnProperty(prefix = "logitrack.fleet.reservation",
        name = {"enabled", "service-auth.enabled"}, havingValue = "true")
public class FleetServiceTokenProvider {

    private final RestClient authClient = RestClient.create();
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant refreshAt = Instant.EPOCH;

    public FleetServiceTokenProvider(
            @Value("${logitrack.fleet.reservation.service-auth.token-url:}") String tokenUrl,
            @Value("${logitrack.fleet.reservation.service-auth.client-id:}") String clientId,
            @Value("${logitrack.fleet.reservation.service-auth.client-secret:}") String clientSecret) {
        if (tokenUrl.isBlank() || clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException("Fleet service authentication is enabled but its credentials are missing.");
        }
        this.tokenUrl = tokenUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public synchronized String getToken() {
        if (token != null && Instant.now().isBefore(refreshAt)) {
            return token;
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        TokenResponse response = authClient.post()
                .uri(tokenUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);
        if (response == null || response.accessToken() == null || response.accessToken().isBlank()
                || response.expiresIn() <= 0) {
            throw new RestClientException("Keycloak returned an invalid Fleet service token response.");
        }
        token = response.accessToken();
        refreshAt = Instant.now().plusSeconds(Math.max(1, response.expiresIn() - 15));
        return token;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn) { }
}
