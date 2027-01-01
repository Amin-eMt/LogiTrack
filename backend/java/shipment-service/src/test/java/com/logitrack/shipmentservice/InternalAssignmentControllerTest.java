package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.dto.InternalAssignmentDto;
import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.exception.ResourceNotFoundException;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InternalAssignmentControllerTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("security.oauth2.enabled", () -> "true");
        // H2 en mode PostgreSQL + Flyway : le schéma shipment et les tables
        // (dont event_outbox V3) sont créés par les migrations.
        // DATABASE_TO_LOWER=TRUE : identifiants en minuscules, cohérent avec le mode
        // PostgreSQL (sinon H2 crée SHIPMENT et shipment en double).
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:internal-assignment;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS shipment");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET SCHEMA shipment");
    }

    @Autowired MockMvc mvc;
    @MockBean ShipmentAssignmentService assignments;
    @MockBean FleetReservationClient fleet;
    @MockBean JwtDecoder jwtDecoder;

    private void token(String value, String role) {
        Jwt jwt = Jwt.withTokenValue(value).header("alg", "RS256")
                .subject("tracking-account").audience(List.of("logitrack-shipment-api"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60))
                .claim("realm_access", Map.of("roles", List.of(role))).build();
        when(jwtDecoder.decode(value)).thenReturn(jwt);
    }

    @Test
    void missionListUsesAuthenticatedCarrierSubject() throws Exception {
        token("carrier-token", "transporteur");
        when(assignments.missions("tracking-account", 0, 20)).thenReturn(
            new ShipmentAssignmentService.MissionPage(List.of(), 0, 20, 0));
        mvc.perform(get("/api/shipments/missions").header("Authorization", "Bearer carrier-token"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        org.mockito.Mockito.verify(assignments).missions("tracking-account", 0, 20);
    }

    @Test
    void clientCannotUseCarrierMissionList() throws Exception {
        token("client-token", "client");
        mvc.perform(get("/api/shipments/missions").header("Authorization", "Bearer client-token"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/shipments/missions")).andExpect(status().isUnauthorized());
    }

    @Test
    void foundReturnsOnlyMinimalAssignment() throws Exception {
        UUID id = UUID.randomUUID();
        when(assignments.findInternalAssignmentById(id)).thenReturn(
                new InternalAssignmentDto(id, "keycloak-driver-sub", "ASSIGNED", "keycloak-client-sub"));
        token("tracking-token", "tracking-service");

        mvc.perform(get("/internal/shipments/{id}/assignment", id)
                .header("Authorization", "Bearer tracking-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentId").value(id.toString()))
                .andExpect(jsonPath("$.driverUserId").value("keycloak-driver-sub"))
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.clientUserId").value("keycloak-client-sub"))
                .andExpect(jsonPath("$.vehiclePlate").doesNotExist());
    }

    @Test
    void missingShipmentReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(assignments.findInternalAssignmentById(id)).thenThrow(new ResourceNotFoundException("Shipment not found"));
        token("tracking-token-missing", "tracking-service");
        mvc.perform(get("/internal/shipments/{id}/assignment", id)
                .header("Authorization", "Bearer tracking-token-missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void otherRoleCannotReadAssignment() throws Exception {
        token("driver-token", "driver");
        mvc.perform(get("/internal/shipments/{id}/assignment", UUID.randomUUID())
                .header("Authorization", "Bearer driver-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotReadAssignment() throws Exception {
        mvc.perform(get("/internal/shipments/{id}/assignment", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }
}
