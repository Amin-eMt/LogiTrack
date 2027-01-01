package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.client.FleetReservationException;
import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.CreateOfferDto;
import com.logitrack.shipmentservice.dto.CreateShipmentRequestDto;
import com.logitrack.shipmentservice.event.EventPublisher;
import com.logitrack.shipmentservice.repository.ShipmentRepository;
import com.logitrack.shipmentservice.service.OfferService;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;
import com.logitrack.shipmentservice.service.ShipmentRequestService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Vérifie le comportement de l'acceptation d'offre vis-à-vis de la réservation flotte :
 *  - la réservation est demandée (chauffeur + véhicule) après création de l'expédition ;
 *  - si elle échoue, toute la transaction (offre, demande, expédition) est annulée.
 *
 * Le client de réservation est mocké : aucune dépendance réelle vers Identity & Fleet.
 */
@SpringBootTest
class FleetReservationRollbackTest {

    @MockitoBean
    private FleetReservationClient fleet;

    @MockitoBean
    private EventPublisher events;

    @Autowired ShipmentRequestService requests;
    @Autowired OfferService offers;
    @Autowired ShipmentAssignmentService assignments;
    @Autowired ShipmentRepository shipments;

    @DynamicPropertySource
    static void overrideDatasourceProperties(DynamicPropertyRegistry registry) {
        // H2 en mode PostgreSQL + Flyway : le schéma shipment et les tables
        // (dont event_outbox V3) sont créés par les migrations.
        // DATABASE_TO_LOWER=TRUE : identifiants en minuscules, cohérent avec le mode
        // PostgreSQL (sinon H2 crée SHIPMENT et shipment en double).
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:logitrack-rollback;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS shipment");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET SCHEMA shipment");
        // Le client est mocké via @MockitoBean ; on ne doit pas activer l'implémentation HTTP.
        registry.add("logitrack.fleet.reservation.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    private AcceptOfferDto offerForRequest(String client, String plate) {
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
        offer.setPrice(new BigDecimal("100.00"));
        offer.setEstimatedDeliveryDays(1);
        Mockito.when(fleet.vehicleDetailsForCarrier("carrier-" + client))
                .thenReturn(new FleetReservationClient.VehicleDetails(plate, 1000));
        var createdOffer = offers.create(offer);

        AcceptOfferDto acceptance = new AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        return acceptance;
    }

    @Test
    void acceptReservesFleetThenPersistsShipment() {
        AcceptOfferDto acceptance = offerForRequest("client-a", "AA-1");
        Mockito.reset(fleet);
        Mockito.when(fleet.vehiclePlateForCarrier(Mockito.anyString())).thenReturn("AA-1");
        Mockito.when(fleet.reserve(Mockito.any(), Mockito.anyString(), Mockito.anyString(), Mockito.anyString(), Mockito.anyInt()))
                .thenReturn(UUID.randomUUID());
        long before = shipments.count();

        assignments.acceptOffer(acceptance);

        // La réservation a bien été demandée pour l'expédition créée.
        UUID shippedId = shipments.findAll().get((int) (shipments.count() - 1)).getId();
        Mockito.verify(fleet).reserve(shippedId, "carrier-client-a", "AA-1", "carrier-client-a", 10);
        // ...et l'expédition est bien persistée (un de plus).
        assertThat(shipments.count()).isEqualTo(before + 1);
    }

    @Test
    void failedReservationRollsBackTheWholeAcceptance() {
        AcceptOfferDto acceptance = offerForRequest("client-b", "BB-2");
        Mockito.reset(fleet);
        Mockito.when(fleet.vehiclePlateForCarrier(Mockito.anyString())).thenReturn("BB-2");
        Mockito.doThrow(new FleetReservationException("chauffeur déjà réservé"))
                .when(fleet).reserve(Mockito.any(), Mockito.anyString(), Mockito.anyString(), Mockito.anyString(), Mockito.anyInt());
        long before = shipments.count();

        // L'acceptation échoue.
        assertThatThrownBy(() -> assignments.acceptOffer(acceptance))
                .isInstanceOf(FleetReservationException.class);

        // Rollback : aucune expédition de plus n'est persistée (l'offre et la demande reviennent à leur état antérieur).
        assertThat(shipments.count()).isEqualTo(before);
    }

    @Test
    void failureAfterFleetReserveReleasesReservationAndRollsBackShipment() {
        AcceptOfferDto acceptance = offerForRequest("client-c", "CC-3");
        UUID offerId = UUID.fromString(acceptance.getOfferId());
        UUID requestId = offers.findById(offerId).getRequestId();
        Mockito.reset(fleet, events);
        Mockito.when(fleet.vehiclePlateForCarrier(Mockito.anyString())).thenReturn("CC-3");
        Mockito.when(fleet.reserve(Mockito.any(), Mockito.anyString(), Mockito.anyString(), Mockito.anyString(), Mockito.anyInt()))
                .thenReturn(UUID.randomUUID());
        Mockito.doAnswer(invocation -> {
            if ("ShipmentAssigned".equals(invocation.getArgument(1))) {
                throw new IllegalStateException("Simulated outbox failure after Fleet reservation");
            }
            return null;
        }).when(events).publish(Mockito.any(), Mockito.anyString(), Mockito.anyInt(),
                Mockito.any(), Mockito.any(), Mockito.any());
        long before = shipments.count();

        assertThatThrownBy(() -> assignments.acceptOffer(acceptance))
                .isInstanceOf(IllegalStateException.class);

        var shipmentId = org.mockito.ArgumentCaptor.forClass(UUID.class);
        Mockito.verify(fleet).reserve(shipmentId.capture(), Mockito.eq("carrier-client-c"), Mockito.eq("CC-3"), Mockito.eq("carrier-client-c"), Mockito.eq(10));
        Mockito.verify(fleet).release(shipmentId.getValue());
        assertThat(shipments.count()).isEqualTo(before);
        assertThat(requests.findById(requestId).getStatus()).isEqualTo("OPEN");
        assertThat(offers.findById(offerId).getStatus()).isEqualTo("PENDING");
    }
}
