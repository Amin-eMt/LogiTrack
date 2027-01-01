package com.logitrack.shipmentservice.domain;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(name = "shipment_request", schema = "shipment")
public class ShipmentRequest {

    public enum Status {
        OPEN, ACCEPTED, CANCELLED
    }

    @Id
    @GeneratedValue
    private UUID id;

    @NotBlank
    @Column(name = "client_user_id", nullable = false)
    private String clientUserId;

    @NotBlank
    @Column(name = "origin", nullable = false)
    private String origin;

    @NotBlank
    @Column(name = "destination", nullable = false)
    private String destination;

    @Column(name = "origin_latitude")
    private Double originLatitude;

    @Column(name = "origin_longitude")
    private Double originLongitude;

    @Column(name = "destination_latitude")
    private Double destinationLatitude;

    @Column(name = "destination_longitude")
    private Double destinationLongitude;

    @NotBlank
    @Column(name = "goods_description", nullable = false)
    private String goodsDescription;

    @NotNull
    @Column(name = "weight_kg")
    private Integer weightKg;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status = Status.OPEN;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // Constructors
    public ShipmentRequest() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public ShipmentRequest(String clientUserId, String origin, String destination,
            String goodsDescription, Integer weightKg) {
        this();
        this.clientUserId = clientUserId;
        this.origin = origin;
        this.destination = destination;
        this.goodsDescription = goodsDescription;
        this.weightKg = weightKg;
    }

    // Getters / Setters
    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getClientUserId() {
        return clientUserId;
    }

    public void setClientUserId(String clientUserId) {
        this.clientUserId = clientUserId;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public Double getOriginLatitude() { return originLatitude; }
    public void setOriginLatitude(Double value) { this.originLatitude = value; }
    public Double getOriginLongitude() { return originLongitude; }
    public void setOriginLongitude(Double value) { this.originLongitude = value; }
    public Double getDestinationLatitude() { return destinationLatitude; }
    public void setDestinationLatitude(Double value) { this.destinationLatitude = value; }
    public Double getDestinationLongitude() { return destinationLongitude; }
    public void setDestinationLongitude(Double value) { this.destinationLongitude = value; }

    public String getGoodsDescription() {
        return goodsDescription;
    }

    public void setGoodsDescription(String goodsDescription) {
        this.goodsDescription = goodsDescription;
    }

    public Integer getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(Integer weightKg) {
        this.weightKg = weightKg;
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
