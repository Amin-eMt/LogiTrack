package com.logitrack.shipmentservice.repository;

import com.logitrack.shipmentservice.domain.Shipment;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    @Query("SELECT s FROM Shipment s WHERE s.request.id = :requestId")
    Shipment findByRequestId(@Param("requestId") UUID requestId);

    @Query("SELECT s FROM Shipment s WHERE s.driverUserId = :driverUserId")
    java.util.List<Shipment> findByDriverUserId(@Param("driverUserId") String driverUserId);
}
