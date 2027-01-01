package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.domain.EventOutbox;
import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.CreateOfferDto;
import com.logitrack.shipmentservice.dto.CreateShipmentRequestDto;
import com.logitrack.shipmentservice.repository.EventOutboxRepository;
import com.logitrack.shipmentservice.repository.ShipmentRepository;
import com.logitrack.shipmentservice.service.OfferService;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;
import com.logitrack.shipmentservice.service.ShipmentRequestService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test d'intégration vérifiant que les 3 événements sont bien écrits dans l'outbox
 * après create request / create offer / accept offer.
 */
@SpringBootTest
class EventOutboxIntegrationTest {

    @MockBean
    private com.logitrack.shipmentservice.client.FleetReservationClient fleet;

    @Autowired ShipmentRequestService requests;
    @Autowired OfferService offers;
    @Autowired ShipmentAssignmentService assignments;
    @Autowired EventOutboxRepository outboxRepository;
    @Autowired ShipmentRepository shipments;

    @DynamicPropertySource
    static void overrideDatasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:logitrack-outbox;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS shipment");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET SCHEMA shipment");
        registry.add("logitrack.fleet.reservation.enabled", () -> "false");
    }

    private AcceptOfferDto offerForRequest(String client, String driver, String plate) {
        CreateShipmentRequestDto req = new CreateShipmentRequestDto();
        req.setClientUserId(client);
        req.setOrigin("Rabat");
        req.setDestination("Casablanca");
        req.setGoodsDescription("Colis");
        req.setWeightKg(10);
        var createdRequest = requests.create(req);

        CreateOfferDto offer = new CreateOfferDto();
        offer.setRequestId(createdRequest.getId().toString());
        offer.setCarrierUserId("carrier-" + client);
        offer.setPrice(new java.math.BigDecimal("100.00"));
        offer.setEstimatedDeliveryDays(1);
        var createdOffer = offers.create(offer);

        AcceptOfferDto acceptance = new AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        return acceptance;
    }

    @Test
    void createRequestThenAcceptOfferWritesFourEventsToOutbox() {
        // Arrange: mock Fleet to return a reservationId
        Mockito.when(fleet.vehiclePlateForCarrier(Mockito.anyString())).thenReturn("XX-999-YY");
        Mockito.when(fleet.vehicleDetailsForCarrier(Mockito.anyString()))
                .thenReturn(new com.logitrack.shipmentservice.client.FleetReservationClient.VehicleDetails("XX-999-YY", 1000));
        Mockito.when(fleet.reserve(Mockito.any(), Mockito.anyString(), Mockito.anyString(), Mockito.anyString(), Mockito.anyInt()))
                .thenReturn(UUID.randomUUID());

        // 1. Create shipment request
        CreateShipmentRequestDto request = new CreateShipmentRequestDto();
        request.setClientUserId("client-outbox");
        request.setOrigin("Tanger");
        request.setDestination("Fès");
        request.setGoodsDescription("Électronique");
        request.setWeightKg(50);
        var createdRequest = requests.create(request);

        // 2. Create offer
        var offerDto = new com.logitrack.shipmentservice.dto.CreateOfferDto();
        offerDto.setRequestId(createdRequest.getId().toString());
        offerDto.setCarrierUserId("carrier-outbox");
        offerDto.setPrice(new java.math.BigDecimal("200.00"));
        offerDto.setEstimatedDeliveryDays(2);
        var createdOffer = offers.create(offerDto);

        // 3. Accept offer (triggers OfferAccepted + ShipmentAssigned events + fleet reservation)
        var acceptance = new com.logitrack.shipmentservice.dto.AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        assignments.acceptOffer(acceptance);

        // Verify 4 events in outbox: request, offer, acceptance, assignment.
        List<EventOutbox> events = outboxRepository.findByPublishedFalseOrderByCreatedAtAsc();
        assertThat(events).hasSize(4);

        // Check event types in order
        assertThat(events.get(0).getEventType()).isEqualTo("ShipmentRequestCreated");
        assertThat(events.get(0).getCorrelationId()).isEqualTo(createdRequest.getId());

        assertThat(events.get(1).getEventType()).isEqualTo("OfferCreated");
        assertThat(events.get(2).getEventType()).isEqualTo("OfferAccepted");
        assertThat(events.get(2).getCorrelationId()).isEqualTo(createdRequest.getId());

        assertThat(events.get(3).getEventType()).isEqualTo("ShipmentAssigned");
        assertThat(events.get(3).getCorrelationId()).isNotNull(); // shipmentId
        assertThat(events.get(3).getPayload()).contains("\"driverUserId\":\"carrier-outbox\"");
        assertThat(events.get(2).getPayload()).contains("\"carrierUserId\":\"carrier-outbox\"");
        var internal = assignments.findInternalAssignmentById(events.get(3).getCorrelationId());
        assertThat(internal.driverUserId()).isEqualTo("carrier-outbox");
        assertThat(internal.clientUserId()).isEqualTo("client-outbox");
        assertThat(internal.status()).isEqualTo("ASSIGNED");
        Mockito.verify(fleet).reserve(Mockito.any(), Mockito.eq("carrier-outbox"),
                Mockito.eq("XX-999-YY"), Mockito.eq("carrier-outbox"), Mockito.eq(50));

        // All events should have proper payload structure
        for (EventOutbox e : events) {
            assertThat(e.getPayload()).isNotBlank();
            assertThat(e.getEventId()).isNotNull();
            assertThat(e.getSchemaVersion()).isEqualTo(1);
            assertThat(e.isPublished()).isFalse();
        }
    }
}
