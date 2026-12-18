package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.service.UtilisateurService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/utilisateurs")
public class UtilisateurController {

    private final UtilisateurService utilisateurService;

    public UtilisateurController(UtilisateurService utilisateurService) {
        this.utilisateurService = utilisateurService;
    }

    @PostMapping
    public ResponseEntity<Utilisateur> create(@RequestBody Utilisateur utilisateur) {
        return ResponseEntity.ok(utilisateurService.create(utilisateur));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Utilisateur> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(utilisateurService.findById(id));
    }

    @GetMapping
    public ResponseEntity<List<Utilisateur>> findAll() {
        return ResponseEntity.ok(utilisateurService.findAll());
    }

    @GetMapping("/role/{role}")
    public ResponseEntity<List<Utilisateur>> findByRole(@PathVariable String role) {
        return ResponseEntity.ok(utilisateurService.findByRole(Utilisateur.Role.valueOf(role)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable UUID id, @RequestBody Utilisateur utilisateur) {
        utilisateurService.update(id, utilisateur);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        utilisateurService.delete(id);
        return ResponseEntity.noContent().build();
    }
}