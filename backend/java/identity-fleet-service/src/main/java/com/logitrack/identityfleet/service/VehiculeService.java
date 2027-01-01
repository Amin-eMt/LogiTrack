package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.exception.ResourceConflictException;
import com.logitrack.identityfleet.exception.ResourceNotFoundException;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.Locale;

@Service
public class VehiculeService {

    private final VehiculeRepository vehiculeRepository;
    private final FleetResourceReferences references;
    private final TransporteurRepository transporteurs;

    public VehiculeService(VehiculeRepository vehiculeRepository, FleetResourceReferences references,
                           TransporteurRepository transporteurs) {
        this.vehiculeRepository = vehiculeRepository;
        this.references = references;
        this.transporteurs = transporteurs;
    }

    @Transactional
    public Vehicule create(Vehicule vehicule) {
        FleetMutationAccess.requireNewId(vehicule.getId());
        if (vehicule.getImmatriculation() == null || vehicule.getImmatriculation().isBlank()
                || vehicule.getImmatriculation().trim().length() > 20
                || vehicule.getCapaciteKg() == null || vehicule.getCapaciteKg() <= 0) {
            throw new IllegalArgumentException("Immatriculation et capacité positive requises");
        }
        vehicule.setImmatriculation(vehicule.getImmatriculation().trim().toUpperCase(Locale.ROOT));
        if (vehiculeRepository.findByImmatriculationIgnoreCase(vehicule.getImmatriculation()).isPresent()) {
            throw new ResourceConflictException("Cette immatriculation est déjà enregistrée");
        }
        references.requireCarrier(vehicule.getTransporteurId());
        transporteurs.findByIdForUpdate(UUID.fromString(vehicule.getTransporteurId()))
                .orElseThrow(() -> new ResourceNotFoundException("Transporteur introuvable"));
        if (!vehiculeRepository.findByTransporteurId(vehicule.getTransporteurId()).isEmpty()) {
            throw new ResourceConflictException("Un seul véhicule est autorisé par transporteur");
        }
        return vehiculeRepository.save(vehicule);
    }

    @Transactional(readOnly = true)
    public Vehicule findById(UUID id) {
        return vehiculeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vehicule not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<Vehicule> findAll() {
        return vehiculeRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Vehicule> findByTransporteurId(String transporteurId) {
        return vehiculeRepository.findByTransporteurId(transporteurId);
    }

    @Transactional(readOnly = true)
    public List<Vehicule> findAvailable() {
        return vehiculeRepository.findAll().stream()
                .filter(v -> v.getDisponible())
                .toList();
    }

    @Transactional
    public void updateDisponible(UUID id, Boolean disponible) {
        Vehicule vehicule = findById(id);
        vehicule.setDisponible(disponible);
        vehicule.setUpdatedAt(LocalDateTime.now());
        vehiculeRepository.save(vehicule);
    }

    @Transactional
    public void delete(UUID id) {
        vehiculeRepository.deleteById(id);
    }
}
