package com.logitrack.shipmentservice.repository;

import com.logitrack.shipmentservice.domain.ShipmentRequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ShipmentRequestRepository extends JpaRepository<ShipmentRequest, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ShipmentRequest r WHERE r.id = :id")
    Optional<ShipmentRequest> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT r FROM ShipmentRequest r WHERE r.clientUserId = :clientUserId")
    List<ShipmentRequest> findByClientUserId(@Param("clientUserId") String clientUserId);

    @Query("SELECT r FROM ShipmentRequest r WHERE r.status = 'OPEN'")
    List<ShipmentRequest> findOpenRequests();
}
