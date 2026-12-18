package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.service.TransporteurService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/transporteurs")
public class TransporteurController {

    private final TransporteurService transporteurService;

    public TransporteurController(TransporteurService transporteurService) {
        this.transporteurService = transporteurService;
    }

    @PostMapping
    public ResponseEntity<Transporteur> create(@RequestBody Transporteur transporteur) {
        return ResponseEntity.ok(transporteurService.create(transporteur));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Transporteur> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(transporteurService.findById(id));
    }

    @GetMapping
    public ResponseEntity<List<Transporteur>> findAll() {
        return ResponseEntity.ok(transporteurService.findAll());
    }

    @GetMapping("/utilisateur/{utilisateurId}")
    public ResponseEntity<List<Transporteur>> findByUtilisateurId(@PathVariable String utilisateurId) {
        return ResponseEntity.ok(transporteurService.findByUtilisateurId(utilisateurId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable UUID id, @RequestBody Transporteur transporteur) {
        transporteurService.update(id, transporteur);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        transporteurService.delete(id);
        return ResponseEntity.noContent().build();
    }
}