package com.logitrack.identityfleet.repository;

import com.logitrack.identityfleet.domain.CarrierRegistrationReview;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CarrierRegistrationReviewRepository extends JpaRepository<CarrierRegistrationReview, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from CarrierRegistrationReview r where r.id = :id")
    Optional<CarrierRegistrationReview> lockById(@Param("id") UUID id);
    org.springframework.data.domain.Page<CarrierRegistrationReview> findByStatusIn(
        java.util.Collection<CarrierRegistrationReview.Status> statuses,
        org.springframework.data.domain.Pageable pageable);
}
