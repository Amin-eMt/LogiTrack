package com.logitrack.shipmentservice.repository;

import com.logitrack.shipmentservice.domain.ShipmentRequest;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ShipmentRequestRepository extends JpaRepository<ShipmentRequest, UUID> {

    @Query("SELECT r FROM ShipmentRequest r WHERE r.clientUserId = :clientUserId")
    List<ShipmentRequest> findByClientUserId(@Param("clientUserId") String clientUserId);

    @Query("SELECT r FROM ShipmentRequest r WHERE r.status = 'OPEN'")
    List<ShipmentRequest> findOpenRequests();
}
