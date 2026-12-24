package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.repository.ChauffeurRepository;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ChauffeurService {

    private final ChauffeurRepository chauffeurRepository;
    private final FleetResourceReferences references;

    public ChauffeurService(ChauffeurRepository chauffeurRepository, FleetResourceReferences references) {
        this.chauffeurRepository = chauffeurRepository;
        this.references = references;
    }

    @Transactional
    public Chauffeur create(Chauffeur chauffeur) {
        FleetMutationAccess.requireNewId(chauffeur.getId());
        references.requireCarrier(chauffeur.getTransporteurId());
        references.requireDriverUser(chauffeur.getUtilisateurId());
        return chauffeurRepository.save(chauffeur);
    }

    @Transactional(readOnly = true)
    public Chauffeur findById(UUID id) {
        return chauffeurRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Chauffeur not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<Chauffeur> findAll() {
        return chauffeurRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Chauffeur> findByTransporteurId(String transporteurId) {
        return chauffeurRepository.findByTransporteurId(transporteurId)
                .map(List::of)
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public List<Chauffeur> findAvailable() {
        return chauffeurRepository.findAll().stream()
                .filter(c -> c.getDisponible())
                .toList();
    }

    @Transactional
    public void updateDisponible(UUID id, Boolean disponible) {
        Chauffeur chauffeur = findById(id);
        chauffeur.setDisponible(disponible);
        chauffeur.setUpdatedAt(LocalDateTime.now());
        chauffeurRepository.save(chauffeur);
    }

    @Transactional
    public void delete(UUID id) {
        chauffeurRepository.deleteById(id);
    }
}
