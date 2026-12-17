package com.logitrack.shipmentservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import com.logitrack.shipmentservice.dto.*;
import com.logitrack.shipmentservice.repository.ShipmentRepository;
import com.logitrack.shipmentservice.service.*;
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
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:logitrack;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS shipment");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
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
        acceptance.setDriverUserId("driver-1");
        acceptance.setVehiclePlate("AA-123");
        assignments.acceptOffer(acceptance);

        assertThatThrownBy(() -> assignments.acceptOffer(acceptance))
                .isInstanceOf(IllegalStateException.class);
        assertThat(shipments.count()).isEqualTo(1);
    }
}
