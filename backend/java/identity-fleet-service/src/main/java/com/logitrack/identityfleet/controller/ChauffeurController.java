package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.service.ChauffeurService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/chauffeurs")
public class ChauffeurController {

    private final ChauffeurService chauffeurService;

    public ChauffeurController(ChauffeurService chauffeurService) {
        this.chauffeurService = chauffeurService;
    }

    @PostMapping
    public ResponseEntity<Chauffeur> create(@RequestBody Chauffeur chauffeur) {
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
        chauffeurService.updateDisponible(id, disponible);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        chauffeurService.delete(id);
        return ResponseEntity.noContent().build();
    }
}