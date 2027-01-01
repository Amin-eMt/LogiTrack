package com.logitrack.shipmentservice.repository;

import com.logitrack.shipmentservice.domain.Offer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OfferRepository extends JpaRepository<Offer, UUID> {

    @Query("SELECT o FROM Offer o WHERE o.request.id = :requestId")
    List<Offer> findByRequestId(@Param("requestId") UUID requestId);

    @Query("SELECT o FROM Offer o WHERE o.request.id = :requestId AND o.id = :offerId")
    Optional<Offer> findOwnedByRequest(@Param("requestId") UUID requestId, @Param("offerId") UUID offerId);

    @Query("SELECT o FROM Offer o WHERE o.carrierUserId = :carrierUserId")
    List<Offer> findByCarrierUserId(@Param("carrierUserId") String carrierUserId);

    @Query("SELECT o FROM Offer o WHERE o.request.id = :requestId AND o.status = 'PENDING'")
    List<Offer> findPendingOffersByRequestId(@Param("requestId") UUID requestId);
}
