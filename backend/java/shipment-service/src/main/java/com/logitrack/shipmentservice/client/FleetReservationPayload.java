package com.logitrack.shipmentservice.client;

import java.util.UUID;

/**
 * Charge envoyée à Identity & Fleet (POST /api/reservations/by-resource).
 * Côté Shipment, on ne dépend pas du jar Fleet : ce record reflète le contrat partagé.
 */
public record FleetReservationPayload(UUID shipmentId, String driverUserId, String vehiclePlate) {

    public FleetReservationPayload {
        if (shipmentId == null || driverUserId == null || vehiclePlate == null) {
            throw new IllegalArgumentException("shipmentId, driverUserId et vehiclePlate sont requis");
        }
    }
}
