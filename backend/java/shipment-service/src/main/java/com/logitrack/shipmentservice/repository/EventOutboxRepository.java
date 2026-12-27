package com.logitrack.shipmentservice.repository;

import com.logitrack.shipmentservice.domain.EventOutbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Repository
public interface EventOutboxRepository extends JpaRepository<EventOutbox, UUID> {

    List<EventOutbox> findByPublishedFalseOrderByCreatedAtAsc();

    @Modifying
    @Transactional
    @Query("UPDATE EventOutbox o SET o.published = true, o.publishedAt = :now WHERE o.id IN :ids")
    int markPublished(@Param("ids") List<UUID> ids, @Param("now") java.time.LocalDateTime now);
}
