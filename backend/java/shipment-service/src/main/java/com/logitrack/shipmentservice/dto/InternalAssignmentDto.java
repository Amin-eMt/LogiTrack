package com.logitrack.shipmentservice.dto;

import java.util.UUID;

/** Minimal assignment view for Tracking; driverUserId is the driver's Keycloak sub. */
public record InternalAssignmentDto(UUID shipmentId, String driverUserId, String status) {}
