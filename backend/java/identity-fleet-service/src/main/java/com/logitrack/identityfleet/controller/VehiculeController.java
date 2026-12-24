package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.service.VehiculeService;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/vehicules")
public class VehiculeController {

    private final VehiculeService vehiculeService;
    private final FleetMutationAccess access;

    public VehiculeController(VehiculeService vehiculeService, FleetMutationAccess access) {
        this.vehiculeService = vehiculeService;
        this.access = access;
    }

    @PostMapping
    public ResponseEntity<Vehicule> create(@RequestBody Vehicule vehicule) {
        access.requireCarrier(vehicule.getTransporteurId());
        return ResponseEntity.ok(vehiculeService.create(vehicule));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Vehicule> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(vehiculeService.findById(id));
    }

    @GetMapping
    public ResponseEntity<List<Vehicule>> findAll() {
        return ResponseEntity.ok(vehiculeService.findAll());
    }

    @GetMapping("/transporteur/{transporteurId}")
    public ResponseEntity<List<Vehicule>> findByTransporteurId(@PathVariable String transporteurId) {
        return ResponseEntity.ok(vehiculeService.findByTransporteurId(transporteurId));
    }

    @GetMapping("/available")
    public ResponseEntity<List<Vehicule>> findAvailable() {
        return ResponseEntity.ok(vehiculeService.findAvailable());
    }

    @PatchMapping("/{id}/disponible")
    public ResponseEntity<Void> updateDisponible(@PathVariable UUID id, @RequestParam Boolean disponible) {
        access.requireVehicle(id);
        vehiculeService.updateDisponible(id, disponible);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        access.requireVehicle(id);
        vehiculeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
