package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.exception.ResourceNotFoundException;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Validates the persisted references supplied when creating Fleet resources. */
@Component
public class FleetResourceReferences {
    private final TransporteurRepository carriers;
    private final UtilisateurRepository users;

    public FleetResourceReferences(TransporteurRepository carriers, UtilisateurRepository users) {
        this.carriers = carriers;
        this.users = users;
    }

    public void requireCarrier(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Transporteur requis");
        carriers.findById(UUID.fromString(id))
                .orElseThrow(() -> new ResourceNotFoundException("Transporteur introuvable"));
    }

    public void requireDriverUser(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Utilisateur requis");
        users.findById(UUID.fromString(id))
                .filter(user -> (user.getRole() == Utilisateur.Role.CHAUFFEUR || user.getRole() == Utilisateur.Role.TRANSPORTEUR))
                .orElseThrow(() -> new ResourceNotFoundException("Profil chauffeur introuvable"));
    }
}
