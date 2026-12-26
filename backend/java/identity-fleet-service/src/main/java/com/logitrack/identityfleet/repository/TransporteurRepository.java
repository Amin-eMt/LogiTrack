package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.Transporteur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TransporteurRepository extends JpaRepository<Transporteur, UUID> {

    java.util.Optional<Transporteur> findByUtilisateurId(String utilisateurId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transporteur t WHERE t.id = :id")
    java.util.Optional<Transporteur> findByIdForUpdate(@Param("id") UUID id);
}
