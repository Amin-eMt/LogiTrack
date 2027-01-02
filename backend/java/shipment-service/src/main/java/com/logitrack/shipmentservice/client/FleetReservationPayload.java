package com.logitrack.shipmentservice.client;

import java.util.UUID;

/**
 * Charge envoyée à Identity & Fleet (POST /api/reservations/by-resource).
 * Côté Shipment, on ne dépend pas du jar Fleet : ce record reflète le contrat partagé.
 */
public record FleetReservationPayload(UUID shipmentId, String driverUserId, String vehiclePlate, String carrierUserId, int weightKg) {

    public FleetReservationPayload {
        if (shipmentId == null || driverUserId == null || driverUserId.isBlank() || vehiclePlate == null || vehiclePlate.isBlank() || carrierUserId == null || carrierUserId.isBlank() || !driverUserId.equals(carrierUserId) || weightKg <= 0) {
            throw new IllegalArgumentException("Réservation invalide : le transporteur et le chauffeur doivent partager le même sub");
        }
    }
}
