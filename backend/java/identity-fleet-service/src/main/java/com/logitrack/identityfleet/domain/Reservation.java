package com.logitrack.identityfleet.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "reservation", schema = "identity_fleet")
public class Reservation {

    @Id
    @GeneratedValue
    private UUID id;

    @NotNull
    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @NotNull
    @Column(name = "chauffeur_id", nullable = false)
    private UUID chauffeurId;

    @NotNull
    @Column(name = "vehicule_id", nullable = false)
    private UUID vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false)
    private Statut statut = Statut.ACTIVE;

    // Colonnes d'appoint : = id de la ressource tant que ACTIVE, NULL si RELEASED.
    // Garantissent l'unicité d'usage via un index UNIQUE (portable H2 + PostgreSQL).
    @Column(name = "active_chauffeur_uuid")
    private UUID activeChauffeurUuid;

    @Column(name = "active_vehicule_uuid")
    private UUID activeVehiculeUuid;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum Statut {
        ACTIVE, RELEASED
    }

    public Reservation() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Reservation(UUID shipmentId, UUID chauffeurId, UUID vehiculeId) {
        this.shipmentId = shipmentId;
        this.chauffeurId = chauffeurId;
        this.vehiculeId = vehiculeId;
        this.statut = Statut.ACTIVE;
        this.activeChauffeurUuid = chauffeurId;
        this.activeVehiculeUuid = vehiculeId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    /** Marque la réservation comme libérée et libère les ressources pour une future réservation. */
    public void release() {
        this.statut = Statut.RELEASED;
        this.activeChauffeurUuid = null;
        this.activeVehiculeUuid = null;
        this.releasedAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getShipmentId() { return shipmentId; }
    public void setShipmentId(UUID shipmentId) { this.shipmentId = shipmentId; }

    public UUID getChauffeurId() { return chauffeurId; }
    public void setChauffeurId(UUID chauffeurId) { this.chauffeurId = chauffeurId; }

    public UUID getVehiculeId() { return vehiculeId; }
    public void setVehiculeId(UUID vehiculeId) { this.vehiculeId = vehiculeId; }

    public Statut getStatut() { return statut; }
    public void setStatut(Statut statut) { this.statut = statut; }

    public UUID getActiveChauffeurUuid() { return activeChauffeurUuid; }
    public void setActiveChauffeurUuid(UUID activeChauffeurUuid) { this.activeChauffeurUuid = activeChauffeurUuid; }

    public UUID getActiveVehiculeUuid() { return activeVehiculeUuid; }
    public void setActiveVehiculeUuid(UUID activeVehiculeUuid) { this.activeVehiculeUuid = activeVehiculeUuid; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getReleasedAt() { return releasedAt; }
    public void setReleasedAt(LocalDateTime releasedAt) { this.releasedAt = releasedAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
