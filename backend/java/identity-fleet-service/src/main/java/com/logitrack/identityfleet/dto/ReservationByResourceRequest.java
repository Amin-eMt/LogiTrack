package com.logitrack.identityfleet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

/**
 * Réservation de flotte par identifiants métier : le chauffeur est référencé par
 * son utilisateur (profil), le véhicule par son immatriculation. C'est le contrat
 * appelé par le service Shipment, qui ne connaît pas les UUIDs internes de la flotte.
 */
public class ReservationByResourceRequest {

    @NotNull
    private UUID shipmentId;

    @NotBlank
    private String driverUserId;

    @NotBlank
    private String vehiclePlate;

    @NotBlank
    private String carrierUserId;

    @NotNull @Positive
    private Integer weightKg;

    public ReservationByResourceRequest() {}

    public ReservationByResourceRequest(UUID shipmentId, String driverUserId, String vehiclePlate, String carrierUserId, Integer weightKg) {
        this.shipmentId = shipmentId;
        this.driverUserId = driverUserId;
        this.vehiclePlate = vehiclePlate;
        this.carrierUserId = carrierUserId;
        this.weightKg = weightKg;
    }

    public UUID getShipmentId() { return shipmentId; }
    public void setShipmentId(UUID shipmentId) { this.shipmentId = shipmentId; }

    public String getDriverUserId() { return driverUserId; }
    public void setDriverUserId(String driverUserId) { this.driverUserId = driverUserId; }

    public String getVehiclePlate() { return vehiclePlate; }
    public void setVehiclePlate(String vehiclePlate) { this.vehiclePlate = vehiclePlate; }
    public String getCarrierUserId() { return carrierUserId; }
    public void setCarrierUserId(String carrierUserId) { this.carrierUserId = carrierUserId; }
    public Integer getWeightKg() { return weightKg; }
    public void setWeightKg(Integer weightKg) { this.weightKg = weightKg; }
}
