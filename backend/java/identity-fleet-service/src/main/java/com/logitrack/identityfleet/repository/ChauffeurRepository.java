package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.Chauffeur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ChauffeurRepository extends JpaRepository<Chauffeur, UUID> {

    java.util.Optional<Chauffeur> findByUtilisateurId(String utilisateurId);
    java.util.Optional<Chauffeur> findByTransporteurId(String transporteurId);
}