package com.logitrack.shipmentservice.client;

import com.logitrack.shipmentservice.exception.ResourceConflictException;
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

    private record CarrierVehicle(String vehiclePlate, Integer capacityKg) { }

    @Override
    public String vehiclePlateForCarrier(String carrierUserId) {
        CarrierVehicle vehicle = vehicleDetails(carrierUserId);
        return vehicle.vehiclePlate();
    }

    @Override
    public VehicleDetails vehicleDetailsForCarrier(String carrierUserId) {
        CarrierVehicle vehicle = vehicleDetails(carrierUserId);
        return new VehicleDetails(vehicle.vehiclePlate(), vehicle.capacityKg());
    }

    private CarrierVehicle vehicleDetails(String carrierUserId) {
        try {
            CarrierVehicle vehicle = restClient.get()
                    .uri(baseUrl + "/api/reservations/vehicle-by-carrier/{carrierUserId}", carrierUserId)
                    .retrieve().body(CarrierVehicle.class);
            if (vehicle == null || vehicle.vehiclePlate() == null || vehicle.vehiclePlate().isBlank()
                    || vehicle.capacityKg() == null) {
                throw new FleetReservationException("Fleet returned no vehicle plate");
            }
            return vehicle;
        } catch (HttpStatusCodeException ex) {
            if (ex.getStatusCode().value() == 404 || ex.getStatusCode().value() == 409) {
                throw new ResourceConflictException("Le transporteur doit avoir un seul véhicule disponible. Vérifiez son inscription Fleet.", ex);
            }
            throw new FleetReservationException("Impossible de consulter la flotte", ex);
        } catch (RestClientException ex) {
            throw new FleetReservationException("Service flotte injoignable", ex);
        }
    }

    @Override
    public UUID reserve(UUID shipmentId, String driverUserId, String vehiclePlate, String carrierUserId, int weightKg) {
        FleetReservationPayload payload = new FleetReservationPayload(shipmentId, driverUserId, vehiclePlate, carrierUserId, weightKg);
        try {
            // Fleet renvoie la réservation créée (avec son id)
            ReservationResponse response = restClient.post()
                    .uri(baseUrl + "/api/reservations/by-resource")
                    .body(payload)
                    .retrieve()
                    .body(ReservationResponse.class);
            if (response == null || response.id() == null) {
                throw new FleetReservationException("Fleet returned a reservation without an id", null);
            }
            return response.id();
        } catch (HttpStatusCodeException ex) {
            if (ex.getStatusCode().value() == 409) {
                throw new ResourceConflictException("Véhicule ou chauffeur déjà réservé, ou capacité du véhicule insuffisante", ex);
            }
            throw new FleetReservationException(
                    "Réservation flotte refusée : HTTP " + ex.getStatusCode(), ex);
        } catch (RestClientException ex) {
            throw new FleetReservationException("Service flotte injoignable : " + ex.getMessage(), ex);
        }
    }

    private record ReservationResponse(UUID id) { }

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
}
