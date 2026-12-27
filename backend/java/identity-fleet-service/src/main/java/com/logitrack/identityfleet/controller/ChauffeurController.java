package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.service.ChauffeurService;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/chauffeurs")
public class ChauffeurController {

    private final ChauffeurService chauffeurService;
    private final FleetMutationAccess access;

    public ChauffeurController(ChauffeurService chauffeurService, FleetMutationAccess access) {
        this.chauffeurService = chauffeurService;
        this.access = access;
    }

    @PostMapping
    public ResponseEntity<Chauffeur> create(@RequestBody Chauffeur chauffeur) {
        access.requireCarrier(chauffeur.getTransporteurId());
        return ResponseEntity.ok(chauffeurService.create(chauffeur));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Chauffeur> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(chauffeurService.findById(id));
    }

    @GetMapping
    public ResponseEntity<List<Chauffeur>> findAll() {
        return ResponseEntity.ok(chauffeurService.findAll());
    }

    @GetMapping("/transporteur/{transporteurId}")
    public ResponseEntity<List<Chauffeur>> findByTransporteurId(@PathVariable String transporteurId) {
        return ResponseEntity.ok(chauffeurService.findByTransporteurId(transporteurId));
    }

    @GetMapping("/available")
    public ResponseEntity<List<Chauffeur>> findAvailable() {
        return ResponseEntity.ok(chauffeurService.findAvailable());
    }

    @PatchMapping("/{id}/disponible")
    public ResponseEntity<Void> updateDisponible(@PathVariable UUID id, @RequestParam Boolean disponible) {
        access.requireDriver(id);
        chauffeurService.updateDisponible(id, disponible);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        access.requireDriver(id);
        chauffeurService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
