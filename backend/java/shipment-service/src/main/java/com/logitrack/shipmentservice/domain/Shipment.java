package com.logitrack.shipmentservice.domain;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(name = "shipment", schema = "shipment",
        uniqueConstraints = @UniqueConstraint(name = "uq_shipment_request", columnNames = "request_id"))
public class Shipment {

    public enum Status {
        ASSIGNED, IN_TRANSIT, DELIVERED, CANCELLED
    }

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private ShipmentRequest request;

    /** Identifiant de l'offre acceptée qui a déclenché cette expédition. */
    @NotNull
    @Column(name = "accepted_offer_id", nullable = false)
    private UUID acceptedOfferId;

    @NotBlank
    @Column(name = "driver_user_id", nullable = false)
    private String driverUserId;

    @NotBlank
    @Column(name = "vehicle_plate", nullable = false)
    private String vehiclePlate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status = Status.ASSIGNED;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Shipment() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Shipment(ShipmentRequest request, UUID acceptedOfferId, String driverUserId, String vehiclePlate) {
        this();
        this.request = request;
        this.acceptedOfferId = acceptedOfferId;
        this.driverUserId = driverUserId;
        this.vehiclePlate = vehiclePlate;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public ShipmentRequest getRequest() {
        return request;
    }

    public void setRequest(ShipmentRequest request) {
        this.request = request;
    }

    public UUID getAcceptedOfferId() {
        return acceptedOfferId;
    }

    public void setAcceptedOfferId(UUID acceptedOfferId) {
        this.acceptedOfferId = acceptedOfferId;
    }

    public String getDriverUserId() {
        return driverUserId;
    }

    public void setDriverUserId(String driverUserId) {
        this.driverUserId = driverUserId;
    }

    public String getVehiclePlate() {
        return vehiclePlate;
    }

    public void setVehiclePlate(String vehiclePlate) {
        this.vehiclePlate = vehiclePlate;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
