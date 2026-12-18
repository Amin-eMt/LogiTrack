package com.logitrack.shipmentservice.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public class ShipmentDto {

    private UUID id;
    private UUID requestId;
    private UUID acceptedOfferId;
    private String driverUserId;
    private String vehiclePlate;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public UUID getAcceptedOfferId() {
        return acceptedOfferId;
    }

    public void setAcceptedOfferId(UUID acceptedOfferId) {
        this.acceptedOfferId = acceptedOfferId;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public void setRequestId(UUID requestId) {
        this.requestId = requestId;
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
