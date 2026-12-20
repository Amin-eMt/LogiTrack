package com.logitrack.shipmentservice;

import com.logitrack.shipmentservice.config.SecurityConfig;
import com.logitrack.shipmentservice.controller.OfferController;
import com.logitrack.shipmentservice.controller.ShipmentAssignmentController;
import com.logitrack.shipmentservice.controller.ShipmentRequestController;
import com.logitrack.shipmentservice.service.OfferService;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;
import com.logitrack.shipmentservice.service.ShipmentRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ShipmentRequestController.class, OfferController.class, ShipmentAssignmentController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = "security.oauth2.enabled=true")
class ShipmentActorAuthorizationTest {

    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean ShipmentRequestService requests;
    @MockitoBean OfferService offers;
    @MockitoBean ShipmentAssignmentService assignments;

    private void configureTokens() {
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            String[] parts = token.split("-", 2);
            return Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(parts[1])
                    .claim("realm_access", Map.of("roles", List.of(parts[0])))
                    .build();
        });
    }

    @Test
    void requestCreationRequiresClientAndMatchingSubject() throws Exception {
        configureTokens();
        String body = """
                {"clientUserId":"owner","origin":"Rabat","destination":"Casablanca",
                 "goodsDescription":"Parcel","weightKg":10}
                """;
        var request = post("/api/shipments/requests").contentType(MediaType.APPLICATION_JSON).content(body);
        mvc.perform(request).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/shipments/requests").contentType(MediaType.APPLICATION_JSON)
                .content(body).header("Authorization", "Bearer carrier-owner"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/shipments/requests").contentType(MediaType.APPLICATION_JSON)
                .content(body).header("Authorization", "Bearer client-other"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/shipments/requests").contentType(MediaType.APPLICATION_JSON)
                .content(body).header("Authorization", "Bearer client-owner"))
                .andExpect(status().isOk());
    }

    @Test
    void offerCreationRequiresCarrierAndMatchingSubject() throws Exception {
        configureTokens();
        UUID requestId = UUID.randomUUID();
        String url = "/api/shipments/requests/" + requestId + "/offers";
        String body = """
                {"carrierUserId":"carrier-owner","requestId":"%s","price":100,"estimatedDeliveryDays":2}
                """.formatted(requestId);
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer client-carrier-owner"))
                .andExpect(status().isForbidden());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer carrier-other"))
                .andExpect(status().isForbidden());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer transporteur-carrier-owner"))
                .andExpect(status().isOk());
    }

    @Test
    void offerAcceptanceRequiresClientRole() throws Exception {
        configureTokens();
        String url = "/api/shipments/offers/" + UUID.randomUUID() + "/accept";
        String body = """
                {"driverUserId":"driver","vehiclePlate":"TEST-1"}
                """;
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer carrier-owner"))
                .andExpect(status().isForbidden());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer client-owner"))
                .andExpect(status().isOk());
    }
}
