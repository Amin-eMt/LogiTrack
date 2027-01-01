package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    Optional<Reservation> findFirstByShipmentId(UUID shipmentId);

    List<Reservation> findByShipmentId(UUID shipmentId);

    boolean existsByShipmentIdAndStatut(UUID shipmentId, Reservation.Statut statut);

    boolean existsByChauffeurIdAndStatut(UUID chauffeurId, Reservation.Statut statut);

    boolean existsByVehiculeIdAndStatut(UUID vehiculeId, Reservation.Statut statut);
}
