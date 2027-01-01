package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.domain.Reservation;
import com.logitrack.identityfleet.dto.ReservationByResourceRequest;
import com.logitrack.identityfleet.dto.ReservationRequest;
import com.logitrack.identityfleet.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Réservation de ressources flotte (chauffeur + véhicule) pour une expédition.
 * Endpoints internes utilisés par le service Shipment lors de l'acceptation d'une offre.
 */
@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    public record CarrierVehicle(String vehiclePlate, Integer capacityKg) { }

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    public ResponseEntity<Reservation> reserve(@Valid @RequestBody ReservationRequest request) {
        return ResponseEntity.ok(reservationService.reserve(request));
    }

    /** Contrat utilisé par le service Shipment : chauffeur par utilisateur, véhicule par immatriculation. */
    @PostMapping("/by-resource")
    public ResponseEntity<Reservation> reserveByResource(@Valid @RequestBody ReservationByResourceRequest request) {
        return ResponseEntity.ok(reservationService.reserveByResource(request));
    }

    @GetMapping("/vehicle-by-carrier/{carrierUserId}")
    public ResponseEntity<CarrierVehicle> vehicleByCarrier(@PathVariable String carrierUserId) {
        var vehicle = reservationService.vehicleForCarrier(carrierUserId);
        return ResponseEntity.ok(new CarrierVehicle(vehicle.vehiclePlate(), vehicle.capacityKg()));
    }

    @PostMapping("/{shipmentId}/release")
    public ResponseEntity<Void> release(@PathVariable UUID shipmentId) {
        reservationService.release(shipmentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{shipmentId}")
    public ResponseEntity<Reservation> getActiveByShipmentId(@PathVariable UUID shipmentId) {
        return ResponseEntity.ok(reservationService.getActiveByShipmentId(shipmentId));
    }

    @GetMapping
    public ResponseEntity<List<Reservation>> findByShipmentId(@RequestParam UUID shipmentId) {
        return ResponseEntity.ok(reservationService.findByShipmentId(shipmentId));
    }
}
