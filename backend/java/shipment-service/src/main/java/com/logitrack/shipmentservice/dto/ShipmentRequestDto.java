package com.logitrack.shipmentservice.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public class ShipmentRequestDto {

    private UUID id;
    private String clientUserId;
    private String origin;
    private String destination;
    private Double originLatitude;
    private Double originLongitude;
    private Double destinationLatitude;
    private Double destinationLongitude;
    private String goodsDescription;
    private Integer weightKg;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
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
