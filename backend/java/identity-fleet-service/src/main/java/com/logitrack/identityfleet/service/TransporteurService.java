package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class TransporteurService {

    private final TransporteurRepository transporteurRepository;

    public TransporteurService(TransporteurRepository transporteurRepository) {
        this.transporteurRepository = transporteurRepository;
    }

    @Transactional
    public Transporteur create(Transporteur transporteur) {
        FleetMutationAccess.requireNewId(transporteur.getId());
        return transporteurRepository.save(transporteur);
    }

    @Transactional(readOnly = true)
    public Transporteur findById(UUID id) {
        return transporteurRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Transporteur not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<Transporteur> findAll() {
        return transporteurRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Transporteur> findByUtilisateurId(String utilisateurId) {
        return transporteurRepository.findByUtilisateurId(utilisateurId)
                .map(List::of)
                .orElse(List.of());
    }

    @Transactional
    public void update(UUID id, Transporteur updatedTransporteur) {
        Transporteur existing = findById(id);
        existing.setUtilisateurId(updatedTransporteur.getUtilisateurId());
        existing.setNomEntreprise(updatedTransporteur.getNomEntreprise());
        existing.setSiret(updatedTransporteur.getSiret());
        existing.setUpdatedAt(LocalDateTime.now());
        transporteurRepository.save(existing);
    }

    @Transactional
    public void delete(UUID id) {
        transporteurRepository.deleteById(id);
    }
}
