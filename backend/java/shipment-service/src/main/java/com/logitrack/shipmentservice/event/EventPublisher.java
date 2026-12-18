package com.logitrack.shipmentservice.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logitrack.shipmentservice.domain.EventOutbox;
import com.logitrack.shipmentservice.repository.EventOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Publie les événements métier dans la table outbox (même transaction que
 * l'opération métier). Un poller planifié lit les événements non publiés
 * et les envoie à RabbitMQ, puis les marque publiés.
 */
@Service
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final EventOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final RabbitTemplate rabbitTemplate;

    @Value("${event.publisher.exchange:logitrack.events}")
    private String exchange;

    @Value("${event.publisher.batch-size:100}")
    private int batchSize;

    public EventPublisher(EventOutboxRepository outboxRepository,
                          ObjectMapper objectMapper,
                          RabbitTemplate rabbitTemplate) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.rabbitTemplate = rabbitTemplate;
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
     * Poller planifié : lit un lot d'événements non publiés, les envoie à RabbitMQ,
     * et les marque publiés. Exécuté toutes les 5 secondes par défaut.
     */
    @Scheduled(fixedDelayString = "${event.publisher.poll-interval-ms:5000}")
    @Transactional
    public void publishPendingBatch() {
        List<EventOutbox> pending = outboxRepository.findByPublishedFalseOrderByCreatedAtAsc()
                .stream().limit(batchSize).toList();

        if (pending.isEmpty()) {
            return;
        }

        int sent = 0;
        for (EventOutbox outbox : pending) {
            try {
                // Routing key: shipment.<eventType.lower> (ex: shipment.shipmentrequestcreated)
                String routingKey = "shipment." + outbox.getEventType().toLowerCase();

                rabbitTemplate.convertAndSend(
                        exchange,
                        routingKey,
                        outbox.getPayload(),
                        message -> {
                            message.getMessageProperties().setContentType("application/json");
                            message.getMessageProperties().setHeader("x-logitrack.event-id", outbox.getEventId().toString());
                            message.getMessageProperties().setHeader("x-logitrack.event-type", outbox.getEventType());
                            message.getMessageProperties().setHeader("x-logitrack.correlation-id", outbox.getCorrelationId().toString());
                            message.getMessageProperties().setHeader("x-logitrack.schema-version", outbox.getSchemaVersion());
                            return message;
                        });

                sent++;
            } catch (Exception e) {
                log.error("Failed to publish event {} (eventId={}) to RabbitMQ",
                        outbox.getEventType(), outbox.getEventId(), e);
                // On s'arrête au premier échec pour ne pas marquer d'événements comme publiés
                // sans qu'ils ne soient réellement envoyés. Le prochain run réessaiera.
                break;
            }
        }

        if (sent > 0) {
            List<UUID> ids = pending.stream()
                    .limit(sent)
                    .map(EventOutbox::getId)
                    .toList();
            outboxRepository.markPublished(ids, java.time.LocalDateTime.now());
            log.debug("Published {} outbox events to RabbitMQ (exchange={})", sent, exchange);
        }
    }
}
