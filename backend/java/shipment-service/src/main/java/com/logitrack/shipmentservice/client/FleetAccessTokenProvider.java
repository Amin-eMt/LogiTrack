package com.logitrack.shipmentservice.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/** Client credentials for Shipment -> Fleet. Tokens never enter application logs. */
public class FleetAccessTokenProvider {
    private final RestClient client;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant refreshAt = Instant.MIN;

    public FleetAccessTokenProvider(RestClient client, String tokenUri, String clientId, String clientSecret) {
        this.client = client;
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public synchronized String accessToken() {
        if (token != null && Instant.now().isBefore(refreshAt)) return token;
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        TokenResponse response = client.post().uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(TokenResponse.class);
        if (response == null || response.accessToken() == null || response.accessToken().isBlank()
                || response.expiresIn() <= 0) {
            throw new IllegalStateException("Keycloak returned an invalid Fleet access token response");
        }
        token = response.accessToken();
        refreshAt = Instant.now().plusSeconds(Math.max(0, response.expiresIn() - 30));
        return token;
    }

    private record TokenResponse(@JsonProperty("access_token") String accessToken,
                                 @JsonProperty("expires_in") long expiresIn) { }
}
