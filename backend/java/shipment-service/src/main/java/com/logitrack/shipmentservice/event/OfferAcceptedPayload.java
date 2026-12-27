package com.logitrack.shipmentservice.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Payload de l'événement OfferAccepted.
 * Correspond au contrat dans contracts/events/README.md.
 */
public record OfferAcceptedPayload(
    UUID shipmentRequestId,
    UUID offerId,
    String carrierUserId,
    BigDecimal price,
    int estimatedDeliveryDays,
    LocalDateTime occurredAt
) {}