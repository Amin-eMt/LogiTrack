package com.logitrack.shipmentservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CreateShipmentRequestDto {

    @NotBlank
    private String clientUserId;

    @NotBlank
    private String origin;

    @NotBlank
    private String destination;

    private Double originLatitude;
    private Double originLongitude;
    private Double destinationLatitude;
    private Double destinationLongitude;

    @NotBlank
    private String goodsDescription;

    @Positive
    @NotNull
    private Integer weightKg;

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
}
