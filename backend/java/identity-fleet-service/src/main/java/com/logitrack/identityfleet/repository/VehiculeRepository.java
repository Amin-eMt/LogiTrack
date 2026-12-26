package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.Vehicule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface VehiculeRepository extends JpaRepository<Vehicule, UUID> {

    java.util.List<Vehicule> findByTransporteurId(String transporteurId);
    java.util.Optional<Vehicule> findByImmatriculation(String immatriculation);
    java.util.Optional<Vehicule> findByImmatriculationIgnoreCase(String immatriculation);
}
