package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.Transporteur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TransporteurRepository extends JpaRepository<Transporteur, UUID> {

    java.util.Optional<Transporteur> findByUtilisateurId(String utilisateurId);
}