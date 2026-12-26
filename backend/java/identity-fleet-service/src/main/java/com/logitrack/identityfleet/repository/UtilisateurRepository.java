package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface UtilisateurRepository extends JpaRepository<Utilisateur, UUID> {

    @Query("SELECT u FROM Utilisateur u WHERE u.keycloakSub = :keycloakSub")
    java.util.Optional<Utilisateur> findByKeycloakSub(@Param("keycloakSub") String keycloakSub);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Utilisateur u WHERE u.keycloakSub = :keycloakSub")
    java.util.Optional<Utilisateur> findByKeycloakSubForUpdate(@Param("keycloakSub") String keycloakSub);

    @Query("SELECT u FROM Utilisateur u WHERE u.email = :email")
    java.util.Optional<Utilisateur> findByEmail(@Param("email") String email);
}
