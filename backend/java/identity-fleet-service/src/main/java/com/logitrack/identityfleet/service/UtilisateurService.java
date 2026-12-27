package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class UtilisateurService {

    private final UtilisateurRepository utilisateurRepository;

    public UtilisateurService(UtilisateurRepository utilisateurRepository) {
        this.utilisateurRepository = utilisateurRepository;
    }

    @Transactional
    public Utilisateur create(Utilisateur utilisateur) {
        FleetMutationAccess.requireNewId(utilisateur.getId());
        requireSupportedNewRole(utilisateur.getRole());
        return utilisateurRepository.save(utilisateur);
    }

    @Transactional(readOnly = true)
    public Utilisateur findById(UUID id) {
        return utilisateurRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<Utilisateur> findAll() {
        return utilisateurRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Utilisateur> findByRole(Utilisateur.Role role) {
        return utilisateurRepository.findAll().stream()
                .filter(u -> u.getRole() == role)
                .toList();
    }

    @Transactional
    public void update(UUID id, Utilisateur updatedUtilisateur) {
        Utilisateur existing = findById(id);
        if (existing.getRole() != updatedUtilisateur.getRole()) {
            requireSupportedNewRole(updatedUtilisateur.getRole());
        }
        existing.setKeycloakSub(updatedUtilisateur.getKeycloakSub());
        existing.setEmail(updatedUtilisateur.getEmail());
        existing.setNom(updatedUtilisateur.getNom());
        existing.setPrenom(updatedUtilisateur.getPrenom());
        existing.setRole(updatedUtilisateur.getRole());
        existing.setUpdatedAt(LocalDateTime.now());
        utilisateurRepository.save(existing);
    }

    private void requireSupportedNewRole(Utilisateur.Role role) {
        if (role == Utilisateur.Role.CHAUFFEUR) {
            throw new IllegalArgumentException("Le transporteur assure la conduite");
        }
    }

    @Transactional
    public void delete(UUID id) {
        utilisateurRepository.deleteById(id);
    }
}
