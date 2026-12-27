package com.logitrack.shipmentservice.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Payload de l'événement ShipmentAssigned.
 * Correspond au contrat dans contracts/events/README.md.
 */
public record ShipmentAssignedPayload(
    UUID shipmentId,
    UUID shipmentRequestId,
    UUID acceptedOfferId,
    String driverUserId,
    String vehiclePlate,
    String status,
    UUID reservationId,
    LocalDateTime occurredAt
) {}