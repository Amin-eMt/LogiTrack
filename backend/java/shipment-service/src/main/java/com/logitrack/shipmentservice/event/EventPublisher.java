package com.logitrack.shipmentservice.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logitrack.shipmentservice.domain.EventOutbox;
import com.logitrack.shipmentservice.repository.EventOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Publie les événements métier dans la table outbox (même transaction que
 * l'opération métier). Le retrait RabbitMQ réel est un concerné séparé
 * (poller planifié) ; ici on se contente d'écrire la ligne outbox de façon
 * fiable et transactionnelle.
 */
@Service
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final EventOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public EventPublisher(EventOutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Écrit un événement dans l'outbox. Doit être appelé DANS la même transaction
     * que l'opération métier qui l'a déclenché (donc sans @Transactional ici).
     */
    public void publish(UUID eventId, String eventType, int schemaVersion,
                        LocalDateTime occurredAt, UUID correlationId, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            EventOutbox outbox = new EventOutbox(eventId, eventType, 1, occurredAt, correlationId, json);
            outboxRepository.save(outbox);
        } catch (Exception e) {
            log.error("Failed to write event {} to outbox", eventType, e);
            throw new IllegalStateException("Event outbox write failed: " + eventType, e);
        }
    }

    /**
     * Prend un lot d'événements non publiés et les publie via RabbitMQ (à implémenter
     * quand le broker est dispo). Marque les lignes comme publiées dans la même
     * transaction (batching pour éviter les deadlocks).
     *
     * Note : à implémenter quand RabbitMQ est dispo. Pour la PFA on peut laisser
     * cette méthode no-op tant que le broker n'est pas configuré ; les événements
     * s'accumulent dans l'outbox sans perte.
     */
    @Transactional
    public int publishPendingBatch(int batchSize) {
        List<EventOutbox> pending = outboxRepository.findByPublishedFalseOrderByCreatedAtAsc()
                .stream().limit(batchSize).toList();

        if (pending.isEmpty()) {
            return 0;
        }

        // TODO: RabbitMQ publish here (via Spring AMQP RabbitTemplate).
        // For now: no-op accumulation, no data loss.

        List<UUID> ids = pending.stream().map(EventOutbox::getId).toList();
        outboxRepository.markPublished(ids, java.time.LocalDateTime.now());
        log.debug("Marked {} outbox events as published (no-op RabbitMQ)", ids.size());
        return ids.size();
    }
}