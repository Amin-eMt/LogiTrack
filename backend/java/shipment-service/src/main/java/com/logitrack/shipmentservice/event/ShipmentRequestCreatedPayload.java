package com.logitrack.shipmentservice.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Payload de l'événement ShipmentRequestCreated.
 * Correspond au contrat dans contracts/events/README.md.
 */
public record ShipmentRequestCreatedPayload(
    UUID shipmentRequestId,
    String clientUserId,
    String origin,
    String destination,
    String goodsDescription,
    int weightKg,
    String status,
    LocalDateTime occurredAt
) {}