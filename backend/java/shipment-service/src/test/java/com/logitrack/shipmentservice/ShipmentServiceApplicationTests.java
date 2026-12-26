package com.logitrack.shipmentservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import com.logitrack.shipmentservice.dto.*;
import com.logitrack.shipmentservice.exception.ResourceConflictException;
import com.logitrack.shipmentservice.repository.ShipmentRepository;
import com.logitrack.shipmentservice.service.*;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ShipmentServiceApplicationTests {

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
                () -> "jdbc:h2:mem:logitrack-shipment;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS shipment");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        // Le code applique le schéma shipment ; on cible ce schéma sur la
        // connexion applicative, sinon H2 cherche dans public par défaut.
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET SCHEMA shipment");
    }

    @Test
    void contextLoads() {
        assertThat(shipments.count()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void acceptingAnOfferCreatesOnlyOneShipmentForARequest() {
        CreateShipmentRequestDto request = new CreateShipmentRequestDto();
        request.setClientUserId("client-1");
        request.setOrigin("Rabat");
        request.setDestination("Casablanca");
        request.setGoodsDescription("Colis");
        request.setWeightKg(10);
        var createdRequest = requests.create(request);

        CreateOfferDto offer = new CreateOfferDto();
        offer.setRequestId(createdRequest.getId().toString());
        offer.setCarrierUserId("carrier-1");
        offer.setPrice(new BigDecimal("100.00"));
        offer.setEstimatedDeliveryDays(1);
        var createdOffer = offers.create(offer);

        AcceptOfferDto acceptance = new AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        long before = shipments.count();
        assignments.acceptOffer(acceptance);

        // L'offre est déjà acceptée : le second appel doit être un conflit métier.
        assertThatThrownBy(() -> assignments.acceptOffer(acceptance))
                .isInstanceOf(ResourceConflictException.class);
        assertThat(shipments.count()).isEqualTo(before + 1);
    }

    @Test
    void resolvesDriverFromTheAcceptedOffer() {
        CreateShipmentRequestDto request = new CreateShipmentRequestDto();
        request.setClientUserId("client-driver-check");
        request.setOrigin("Rabat");
        request.setDestination("Casablanca");
        request.setGoodsDescription("Parcel");
        request.setWeightKg(10);
        var createdRequest = requests.create(request);
        CreateOfferDto offer = new CreateOfferDto();
        offer.setRequestId(createdRequest.getId().toString());
        offer.setCarrierUserId("carrier-driver-check");
        offer.setPrice(new BigDecimal("100.00"));
        offer.setEstimatedDeliveryDays(1);
        var createdOffer = offers.create(offer);
        AcceptOfferDto acceptance = new AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        var shipment = assignments.acceptOffer(acceptance);
        assertThat(shipment.getDriverUserId()).isEqualTo("carrier-driver-check");
        assertThat(shipment.getVehiclePlate()).isEqualTo("LOCAL-TEST");
    }

    @Test
    void anotherClientCannotAcceptOfferForThisRequest() {
        CreateShipmentRequestDto request = new CreateShipmentRequestDto();
        request.setClientUserId("request-owner");
        request.setOrigin("Rabat");
        request.setDestination("Casablanca");
        request.setGoodsDescription("Parcel");
        request.setWeightKg(10);
        var createdRequest = requests.create(request);

        CreateOfferDto offer = new CreateOfferDto();
        offer.setRequestId(createdRequest.getId().toString());
        offer.setCarrierUserId("carrier-owner");
        offer.setPrice(new BigDecimal("100.00"));
        offer.setEstimatedDeliveryDays(2);
        var createdOffer = offers.create(offer);

        AcceptOfferDto acceptance = new AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        long before = shipments.count();
        assertThatThrownBy(() -> assignments.acceptOffer(acceptance, "another-client"))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(shipments.count()).isEqualTo(before);
        assertThat(requests.findById(createdRequest.getId()).getStatus()).isEqualTo("OPEN");
        assertThat(offers.findById(createdOffer.getId()).getStatus()).isEqualTo("PENDING");
    }

    @Test
    void anotherClientCannotAcceptOfferForThisRequest() {
        CreateShipmentRequestDto request = new CreateShipmentRequestDto();
        request.setClientUserId("request-owner");
        request.setOrigin("Rabat");
        request.setDestination("Casablanca");
        request.setGoodsDescription("Parcel");
        request.setWeightKg(10);
        var createdRequest = requests.create(request);

        CreateOfferDto offer = new CreateOfferDto();
        offer.setRequestId(createdRequest.getId().toString());
        offer.setCarrierUserId("carrier-owner");
        offer.setPrice(new BigDecimal("100.00"));
        offer.setEstimatedDeliveryDays(2);
        var createdOffer = offers.create(offer);

        AcceptOfferDto acceptance = new AcceptOfferDto();
        acceptance.setOfferId(createdOffer.getId().toString());
        acceptance.setDriverUserId("driver-owner");
        acceptance.setVehiclePlate("TEST-1");
        long before = shipments.count();
        assertThatThrownBy(() -> assignments.acceptOffer(acceptance, "another-client"))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(shipments.count()).isEqualTo(before);
        assertThat(requests.findById(createdRequest.getId()).getStatus()).isEqualTo("OPEN");
        assertThat(offers.findById(createdOffer.getId()).getStatus()).isEqualTo("PENDING");
    }

    @Test
    void offerDetailVerifiesOwnershipByRequest() {
        CreateShipmentRequestDto request = new CreateShipmentRequestDto();
        request.setClientUserId("client-2");
        request.setOrigin("Marrakech");
        request.setDestination("Agadir");
        request.setGoodsDescription("Fruits");
        request.setWeightKg(500);
        var createdRequest = requests.create(request);

        CreateOfferDto offer = new CreateOfferDto();
        offer.setRequestId(createdRequest.getId().toString());
        offer.setCarrierUserId("carrier-2");
        offer.setPrice(new BigDecimal("300.00"));
        offer.setEstimatedDeliveryDays(2);
        var createdOffer = offers.create(offer);

        // L'offre est accessible via la demande à laquelle elle appartient.
        var owned = offers.findOwnedByRequest(createdRequest.getId(), createdOffer.getId());
        assertThat(owned.getId()).isEqualTo(createdOffer.getId());

        // Mais pas via une autre demande.
        CreateShipmentRequestDto otherRequest = new CreateShipmentRequestDto();
        otherRequest.setClientUserId("client-3");
        otherRequest.setOrigin("Casablanca");
        otherRequest.setDestination("Rabat");
        otherRequest.setGoodsDescription("Colis");
        otherRequest.setWeightKg(5);
        var foreignRequest = requests.create(otherRequest);
        assertThatThrownBy(() -> offers.findOwnedByRequest(foreignRequest.getId(), createdOffer.getId()))
                .isInstanceOf(com.logitrack.shipmentservice.exception.ResourceNotFoundException.class);
    }
}
