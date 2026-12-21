package com.logitrack.shipmentservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

/**
 * Implémentation HTTP du client de réservation flotte, via Identity & Fleet.
 * Active uniquement quand {@code logitrack.fleet.reservation.enabled=true}.
 *
 * <p>Toute erreur (conflit 409, ressource introuvable 404, service injoignable)
 * est traduite en {@link FleetReservationException} pour que l'acceptation
 * d'offre échoue proprement et que sa transaction se déroule.
 */
@Component
@ConditionalOnProperty(name = "logitrack.fleet.reservation.enabled", havingValue = "true")
public class HttpFleetReservationClient implements FleetReservationClient {

    private final RestClient restClient;
    private final String baseUrl;

    public HttpFleetReservationClient(
            RestClient fleetRestClient,
            @Value("${logitrack.fleet.reservation.base-url:http://localhost:8081}") String baseUrl) {
        this.restClient = fleetRestClient;
        this.baseUrl = baseUrl;
    }

    @Override
    public UUID reserve(UUID shipmentId, String driverUserId, String vehiclePlate) {
        FleetReservationPayload payload = new FleetReservationPayload(shipmentId, driverUserId, vehiclePlate);
        try {
            // Fleet renvoie un objet réservation dont le champ id identifie la réservation.
            FleetReservationResponse response = restClient.post()
                    .uri(baseUrl + "/api/reservations/by-resource")
                    .body(payload)
                    .retrieve()
                    .body(FleetReservationResponse.class);
            if (response == null || response.id() == null) {
                throw new RestClientException("Fleet returned a reservation without an id.");
            }
            return response.id();
        } catch (HttpStatusCodeException ex) {
            throw new FleetReservationException(
                    "Réservation flotte refusée : HTTP " + ex.getStatusCode() + " (" + ex.getResponseBodyAsString() + ")", ex);
        } catch (RestClientException ex) {
            throw new FleetReservationException("Service flotte injoignable : " + ex.getMessage(), ex);
        }
    }

    @Override
    public void release(UUID shipmentId) {
        try {
            restClient.post()
                    .uri(baseUrl + "/api/reservations/" + shipmentId + "/release")
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new FleetReservationException("Échec de libération de la réservation flotte : " + ex.getMessage(), ex);
        }
    }

    private record FleetReservationResponse(UUID id) { }
}
