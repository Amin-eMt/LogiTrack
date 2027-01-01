package com.logitrack.identityfleet;

import com.logitrack.identityfleet.controller.ReservationController;
import com.logitrack.identityfleet.controller.CarrierOnboardingController;
import com.logitrack.identityfleet.controller.RegistrationController;
import com.logitrack.identityfleet.service.RegistrationService;
import com.logitrack.identityfleet.service.CarrierOnboardingService;
import com.logitrack.identityfleet.dto.CarrierOnboardingRequest;
import com.logitrack.identityfleet.security.SecurityConfig;
import com.logitrack.identityfleet.service.ReservationService;
import com.logitrack.identityfleet.dto.ReservationByResourceRequest;
import com.logitrack.identityfleet.dto.ReservationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@WebMvcTest({ReservationController.class, CarrierOnboardingController.class, RegistrationController.class})
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
@TestPropertySource(properties = "security.oauth2.enabled=true")
class ReservationAuthorizationTest {

    @Autowired MockMvc mvc;
    @MockitoBean ReservationService reservationService;
    @MockitoBean CarrierOnboardingService onboarding;
    @MockitoBean RegistrationService registrations;
    @MockitoBean JwtDecoder jwtDecoder;

    @BeforeEach
    void configureDecoder() {
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            String role = token.equals("carrier-token") ? "carrier" :
                    token.equals("service-token") || token.equals("other-token") ? "tracking-service" : "client";
            return Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject("test-subject")
                    .claim("email", "carrier@test.invalid")
                    .claim("azp", token.equals("service-token") ? "shipment-service" : "demo-cli")
                    .claim("realm_access", Map.of("roles", List.of(role)))
                    .build();
        });
    }

    @Test
    void registrationIsPublicButCannotCreateAnAdministrator() throws Exception {
        when(registrations.register(any(), isNull())).thenReturn(new RegistrationService.Result("CLIENT", "ACTIVE", null));
        String valid = "{\"nom\":\"Test\",\"prenom\":\"User\",\"email\":\"user@example.invalid\","
                + "\"password\":\"test-password-only\",\"type\":\"CLIENT\"}";
        mvc.perform(post("/api/registrations").contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/registrations").contentType(MediaType.APPLICATION_JSON)
                .content(valid.replace("CLIENT", "ADMINISTRATEUR"))).andExpect(status().isBadRequest());
        verify(registrations, times(1)).register(any(), isNull());
    }

    @Test
    void carrierRegistrationAcceptsMultipartAndRejectsInjectedRoles() throws Exception {
        String json = "{\"nom\":\"Test\",\"prenom\":\"User\",\"email\":\"user@example.invalid\","
                + "\"password\":\"test-password-only\",\"type\":\"TRANSPORTEUR\","
                + "\"immatriculation\":\"TEST-1\",\"capaciteKg\":1000}";
        when(registrations.register(any(), any())).thenReturn(
                new RegistrationService.Result("TRANSPORTEUR", "PENDING", UUID.randomUUID()));
        var registration = new org.springframework.mock.web.MockMultipartFile(
                "registration", "", "application/json", json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var document = new org.springframework.mock.web.MockMultipartFile(
                "document", "test.pdf", "application/pdf", new byte[]{37,80,68,70,45});
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .multipart("/api/registrations").file(registration).file(document))
                .andExpect(status().isAccepted());
        String injected = json.substring(0, json.length() - 1) + ",\"role\":\"ADMINISTRATEUR\"}";
        mvc.perform(post("/api/registrations").contentType(MediaType.APPLICATION_JSON).content(injected))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onboardingRequiresCarrierAndUsesTokenIdentity() throws Exception {
        String body = "{\"immatriculation\":\"AB-123\",\"capaciteKg\":1000}";
        String url = "/api/transporteurs/onboarding";
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(url).header("Authorization", "Bearer client-token")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(url).header("Authorization", "Bearer carrier-token")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        verify(onboarding).onboard("test-subject", "carrier@test.invalid", null,
                new CarrierOnboardingRequest("AB-123", 1000));
        mvc.perform(post(url).header("Authorization", "Bearer carrier-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"immatriculation\":\"\",\"capaciteKg\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reservationRequiresServiceRole() throws Exception {
        String url = "/api/reservations?shipmentId=" + UUID.randomUUID();
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header("Authorization", "Bearer client-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get(url).header("Authorization", "Bearer other-token"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reservations/" + UUID.randomUUID() + "/release")
                        .header("Authorization", "Bearer client-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get(url).header("Authorization", "Bearer service-token"))
                .andExpect(status().isOk());
        String vehicleUrl = "/api/reservations/vehicle-by-carrier/carrier-sub";
        mvc.perform(get(vehicleUrl).header("Authorization", "Bearer client-token"))
                .andExpect(status().isForbidden());
        when(reservationService.vehicleForCarrier("carrier-sub"))
                .thenReturn(new ReservationService.CarrierVehicle("PLATE", 1000));
        mvc.perform(get(vehicleUrl).header("Authorization", "Bearer service-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehiclePlate").value("PLATE"))
                .andExpect(jsonPath("$.capacityKg").value(1000));
    }

    @Test
    void reservationRequiresCarrierAndBindsResourceIdentifiers() throws Exception {
        UUID shipment = UUID.randomUUID(), driver = UUID.randomUUID(), vehicle = UUID.randomUUID();
        String byId = "{\"shipmentId\":\"" + shipment + "\",\"chauffeurId\":\"" + driver
                + "\",\"vehiculeId\":\"" + vehicle + "\"";
        String byResource = "{\"shipmentId\":\"" + shipment
                + "\",\"driverUserId\":\"driver-sub\",\"vehiclePlate\":\"PLATE\",\"weightKg\":1000";
        for (var entry : Map.of("/api/reservations", byId,
                "/api/reservations/by-resource", byResource).entrySet()) {
            mvc.perform(post(entry.getKey()).header("Authorization", "Bearer service-token")
                    .contentType(MediaType.APPLICATION_JSON).content(entry.getValue() + "}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post(entry.getKey()).header("Authorization", "Bearer service-token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(entry.getValue() + ",\"carrierUserId\":\"carrier-sub\"}"))
                    .andExpect(status().isOk());
        }
        var ids = org.mockito.ArgumentCaptor.forClass(ReservationRequest.class);
        var resources = org.mockito.ArgumentCaptor.forClass(ReservationByResourceRequest.class);
        verify(reservationService).reserve(ids.capture());
        verify(reservationService).reserveByResource(resources.capture());
        assertThat(ids.getValue().getVehiculeId()).isEqualTo(vehicle);
        assertThat(ids.getValue().getCarrierUserId()).isEqualTo("carrier-sub");
        assertThat(resources.getValue().getVehiclePlate()).isEqualTo("PLATE");
        assertThat(resources.getValue().getCarrierUserId()).isEqualTo("carrier-sub");
    }
}
