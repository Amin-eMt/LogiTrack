package com.logitrack.identityfleet.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Demande de réservation d'une ressource flotte pour une expédition.
 * Le transporteur choisit un chauffeur et un véhicule ; le service vérifie
 * que les deux sont disponibles et les réserve de façon atomique.
 */
public class ReservationRequest {

    @NotNull
    private UUID shipmentId;

    @NotNull
    private UUID chauffeurId;

    @NotNull
    private UUID vehiculeId;

    public ReservationRequest() {}

    public ReservationRequest(UUID shipmentId, UUID chauffeurId, UUID vehiculeId) {
        this.shipmentId = shipmentId;
        this.chauffeurId = chauffeurId;
        this.vehiculeId = vehiculeId;
    }

    public UUID getShipmentId() { return shipmentId; }
    public void setShipmentId(UUID shipmentId) { this.shipmentId = shipmentId; }

    public UUID getChauffeurId() { return chauffeurId; }
    public void setChauffeurId(UUID chauffeurId) { this.chauffeurId = chauffeurId; }

    public UUID getVehiculeId() { return vehiculeId; }
    public void setVehiculeId(UUID vehiculeId) { this.vehiculeId = vehiculeId; }
}
