package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.client.FleetAccessTokenProvider;
import com.logitrack.shipmentservice.client.HttpFleetReservationClient;
import com.logitrack.shipmentservice.client.FleetReservationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class FleetHttpClientTest {

    @Test
    void resolvesCarrierVehicleFromFleet() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://fleet/api/reservations/vehicle-by-carrier/carrier-sub"))
                .andRespond(withSuccess("{\"vehiclePlate\":\"PLATE-1\",\"capacityKg\":250}", MediaType.APPLICATION_JSON));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThat(client.vehiclePlateForCarrier("carrier-sub")).isEqualTo("PLATE-1");
        server.verify();
    }

    @Test
    void resolvesCarrierVehicleCapacityFromFleet() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://fleet/api/reservations/vehicle-by-carrier/carrier-sub"))
                .andRespond(withSuccess("{\"vehiclePlate\":\"PLATE-1\",\"capacityKg\":250}", MediaType.APPLICATION_JSON));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThat(client.vehicleDetailsForCarrier("carrier-sub"))
                .isEqualTo(new com.logitrack.shipmentservice.client.FleetReservationClient.VehicleDetails("PLATE-1", 250));
        server.verify();
    }

    @Test
    void mapsMissingCarrierVehicleToConflict() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://fleet/api/reservations/vehicle-by-carrier/carrier-sub"))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThatThrownBy(() -> client.vehiclePlateForCarrier("carrier-sub"))
                .isInstanceOf(com.logitrack.shipmentservice.exception.ResourceConflictException.class);
        server.verify();
    }
    @Test
    void fetchesClientCredentialsTokenAndCachesUntilExpiry() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://keycloak/token"))
                .andExpect(content().string("grant_type=client_credentials&client_id=shipment&client_secret=test-only"))
                .andRespond(withSuccess("{\"access_token\":\"test-token\",\"expires_in\":300}", MediaType.APPLICATION_JSON));
        var provider = new FleetAccessTokenProvider(builder.build(), "http://keycloak/token", "shipment", "test-only");
        assertThat(provider.accessToken()).isEqualTo("test-token");
        assertThat(provider.accessToken()).isEqualTo("test-token");
        server.verify();
    }

    @Test
    void rejectsMissingToken() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://keycloak/token"))
                .andRespond(withSuccess("{\"expires_in\":300}", MediaType.APPLICATION_JSON));
        var provider = new FleetAccessTokenProvider(builder.build(), "http://keycloak/token", "shipment", "test-only");
        assertThatThrownBy(provider::accessToken).isInstanceOf(IllegalStateException.class);
        server.verify();
    }

    @Test
    void readsActualReservationIdFromFleetObject() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var id = UUID.randomUUID();
        server.expect(requestTo("http://fleet/api/reservations/by-resource"))
                .andExpect(jsonPath("$.carrierUserId").value("carrier-sub"))
                .andExpect(jsonPath("$.driverUserId").value("carrier-sub"))
                .andExpect(jsonPath("$.weightKg").value(1000))
                .andRespond(withSuccess("{\"id\":\"" + id + "\",\"statut\":\"ACTIVE\"}", MediaType.APPLICATION_JSON));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThat(client.reserve(UUID.randomUUID(), "carrier-sub", "DEMO", "carrier-sub", 1000)).isEqualTo(id);
        server.verify();
    }

    @Test
    void rejectsDifferentCarrierAndDriverSubjects() {
        assertThatThrownBy(() -> new com.logitrack.shipmentservice.client.FleetReservationPayload(
                UUID.randomUUID(), "other-sub", "DEMO", "carrier-sub", 1000))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsReservationWithoutId() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://fleet/api/reservations/by-resource"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThatThrownBy(() -> client.reserve(UUID.randomUUID(), "carrier-sub", "DEMO", "carrier-sub", 1000))
                .isInstanceOf(FleetReservationException.class);
        server.verify();
    }

    @Test
    void mapsFleetConflictToBusinessConflict() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://fleet/api/reservations/by-resource"))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThatThrownBy(() -> client.reserve(UUID.randomUUID(), "carrier-sub", "DEMO", "carrier-sub", 1000))
                .isInstanceOf(com.logitrack.shipmentservice.exception.ResourceConflictException.class);
        server.verify();
    }

    @Test
    void propagatesFleetRefusal() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://fleet/api/reservations/by-resource"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        var client = new HttpFleetReservationClient(builder.build(), "http://fleet");
        assertThatThrownBy(() -> client.reserve(UUID.randomUUID(), "carrier-sub", "DEMO", "carrier-sub", 1000))
                .isInstanceOf(FleetReservationException.class);
        server.verify();
    }
}
