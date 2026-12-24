package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class VehiculeService {

    private final VehiculeRepository vehiculeRepository;
    private final FleetResourceReferences references;

    public VehiculeService(VehiculeRepository vehiculeRepository, FleetResourceReferences references) {
        this.vehiculeRepository = vehiculeRepository;
        this.references = references;
    }

    @Transactional
    public Vehicule create(Vehicule vehicule) {
        FleetMutationAccess.requireNewId(vehicule.getId());
        references.requireCarrier(vehicule.getTransporteurId());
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
        return vehiculeRepository.findByTransporteurId(transporteurId)
                .map(List::of)
                .orElse(List.of());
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
