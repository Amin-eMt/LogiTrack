package com.logitrack.shipmentservice.dto;

import java.util.UUID;

/** Minimal assignment view for Tracking; user IDs are Keycloak subjects. */
public record InternalAssignmentDto(UUID shipmentId, String driverUserId, String status, String clientUserId) {}
