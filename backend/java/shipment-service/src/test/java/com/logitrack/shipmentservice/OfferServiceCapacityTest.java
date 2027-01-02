package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.domain.Offer;
import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.dto.CreateOfferDto;
import com.logitrack.shipmentservice.exception.ResourceConflictException;
import com.logitrack.shipmentservice.repository.OfferRepository;
import com.logitrack.shipmentservice.repository.ShipmentRequestRepository;
import com.logitrack.shipmentservice.service.OfferService;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferServiceCapacityTest {
    @Mock com.logitrack.shipmentservice.event.EventPublisher events;
    @Mock OfferRepository offers;
    @Mock ShipmentRequestRepository requests;
    @Mock FleetReservationClient fleet;
    @InjectMocks OfferService service;

    @Test
    void rejectsOfferBeforePublicationWhenVehicleCapacityIsTooSmall() {
        UUID requestId = UUID.randomUUID();
        when(requests.findById(requestId)).thenReturn(Optional.of(
                request(requestId)));
        when(fleet.vehicleDetailsForCarrier("carrier-sub"))
                .thenReturn(new FleetReservationClient.VehicleDetails("CAR-1", 40));

        assertThatThrownBy(() -> service.create(offer(requestId)))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("capacité du véhicule est insuffisante");
        verify(offers, never()).save(any(Offer.class));
    }

    @Test
    void acceptsOfferWhenVehicleCapacityCoversRequestWeight() {
        UUID requestId = UUID.randomUUID();
        when(requests.findById(requestId)).thenReturn(Optional.of(
                request(requestId)));
        when(fleet.vehicleDetailsForCarrier("carrier-sub"))
                .thenReturn(new FleetReservationClient.VehicleDetails("CAR-1", 250));
        when(offers.save(any(Offer.class))).thenAnswer(invocation -> { Offer saved = invocation.getArgument(0); saved.setId(UUID.randomUUID()); return saved; });

        var created = service.create(offer(requestId));

        assertThat(created.getStatus()).isEqualTo("PENDING");
        assertThat(created.getCarrierUserId()).isEqualTo("carrier-sub");
        verify(offers).save(any(Offer.class));
    }

    private ShipmentRequest request(UUID id) {
        var request = new ShipmentRequest("client-sub", "Tanger", "Casa", "Colis", 45);
        request.setId(id);
        return request;
    }

    private CreateOfferDto offer(UUID requestId) {
        CreateOfferDto dto = new CreateOfferDto();
        dto.setRequestId(requestId.toString());
        dto.setCarrierUserId("carrier-sub");
        dto.setPrice(new BigDecimal("500.00"));
        dto.setEstimatedDeliveryDays(2);
        return dto;
    }
}
