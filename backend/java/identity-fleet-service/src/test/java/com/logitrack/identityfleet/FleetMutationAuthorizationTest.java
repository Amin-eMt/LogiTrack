package com.logitrack.identityfleet;

import com.logitrack.identityfleet.controller.ChauffeurController;
import com.logitrack.identityfleet.controller.TransporteurController;
import com.logitrack.identityfleet.controller.UtilisateurController;
import com.logitrack.identityfleet.controller.VehiculeController;
import com.logitrack.identityfleet.domain.Chauffeur;
import com.logitrack.identityfleet.domain.Transporteur;
import com.logitrack.identityfleet.domain.Utilisateur;
import com.logitrack.identityfleet.domain.Vehicule;
import com.logitrack.identityfleet.repository.ChauffeurRepository;
import com.logitrack.identityfleet.repository.TransporteurRepository;
import com.logitrack.identityfleet.repository.UtilisateurRepository;
import com.logitrack.identityfleet.repository.VehiculeRepository;
import com.logitrack.identityfleet.security.FleetMutationAccess;
import com.logitrack.identityfleet.security.SecurityConfig;
import com.logitrack.identityfleet.config.GlobalExceptionHandler;
import com.logitrack.identityfleet.service.ChauffeurService;
import com.logitrack.identityfleet.service.TransporteurService;
import com.logitrack.identityfleet.service.UtilisateurService;
import com.logitrack.identityfleet.service.VehiculeService;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ChauffeurController.class, VehiculeController.class,
        UtilisateurController.class, TransporteurController.class})
@Import({SecurityConfig.class, FleetMutationAccess.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "security.oauth2.enabled=true")
class FleetMutationAuthorizationTest {
    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean UtilisateurRepository users;
    @MockitoBean TransporteurRepository carriers;
    @MockitoBean ChauffeurRepository drivers;
    @MockitoBean VehiculeRepository vehicles;
    @MockitoBean UtilisateurService userService;
    @MockitoBean TransporteurService carrierService;
    @MockitoBean ChauffeurService driverService;
    @MockitoBean VehiculeService vehicleService;

    private final UUID userId = UUID.randomUUID();
    private final UUID carrierId = UUID.randomUUID();
    private final UUID otherCarrierId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        when(decoder.decode(anyString())).thenAnswer(call -> {
            String token = call.getArgument(0);
            String role = switch (token) {
                case "carrier", "unknown-carrier" -> "transporteur";
                case "admin" -> "admin";
                case "service" -> "tracking-service";
                default -> "client";
            };
            return Jwt.withTokenValue(token).header("alg", "none").subject(token + "-sub")
                    .claim("realm_access", Map.of("roles", List.of(role))).build();
        });
        Utilisateur user = new Utilisateur("carrier-sub", "carrier@test.invalid", "", "",
                Utilisateur.Role.TRANSPORTEUR);
        user.setId(userId);
        Transporteur carrier = new Transporteur(userId.toString(), "Carrier", "");
        carrier.setId(carrierId);
        when(users.findByKeycloakSub("carrier-sub")).thenReturn(Optional.of(user));
        when(carriers.findByUtilisateurId(userId.toString())).thenReturn(Optional.of(carrier));
    }

    @Test
    void profilesAndCarrierRecordsRequireAdministrator() throws Exception {
        for (String path : List.of("/api/utilisateurs", "/api/transporteurs")) {
            mvc.perform(post(path).header("Authorization", "Bearer carrier")
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
            mvc.perform(post(path).header("Authorization", "Bearer admin")
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
            mvc.perform(put(path + "/" + userId).header("Authorization", "Bearer carrier")
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
            mvc.perform(delete(path + "/" + userId).header("Authorization", "Bearer carrier"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void carrierCanCreateOnlyForOwnCarrier() throws Exception {
        for (String path : List.of("/api/chauffeurs", "/api/vehicules")) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"transporteurId\":\"" + carrierId + "\"}")).andExpect(status().isUnauthorized());
            mvc.perform(post(path).header("Authorization", "Bearer client")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"transporteurId\":\"" + carrierId + "\"}")).andExpect(status().isForbidden());
            mvc.perform(post(path).header("Authorization", "Bearer carrier")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"transporteurId\":\"" + otherCarrierId + "\"}")).andExpect(status().isForbidden());
            mvc.perform(post(path).header("Authorization", "Bearer unknown-carrier")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"transporteurId\":\"" + carrierId + "\"}")).andExpect(status().isForbidden());
            mvc.perform(post(path).header("Authorization", "Bearer carrier")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"transporteurId\":\"" + carrierId + "\"}")).andExpect(status().isOk());
        }
        verify(driverService, times(1)).create(any());
        verify(vehicleService, times(1)).create(any());
    }

    @Test
    void updatesAndDeletesCheckPersistedOwnership() throws Exception {
        Chauffeur driver = new Chauffeur("user", otherCarrierId.toString(), "");
        Vehicule vehicle = new Vehicule(carrierId.toString(), "plate", "", "", 1);
        when(drivers.findById(driverId)).thenReturn(Optional.of(driver));
        when(vehicles.findById(vehicleId)).thenReturn(Optional.of(vehicle));
        mvc.perform(patch("/api/chauffeurs/" + driverId + "/disponible").param("disponible", "false")
                .header("Authorization", "Bearer carrier")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/chauffeurs/" + driverId).header("Authorization", "Bearer carrier"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/vehicules/" + vehicleId + "/disponible").param("disponible", "false")
                .header("Authorization", "Bearer carrier")).andExpect(status().isOk());
        mvc.perform(delete("/api/vehicules/" + vehicleId).header("Authorization", "Bearer carrier"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/chauffeurs/" + driverId).header("Authorization", "Bearer admin"))
                .andExpect(status().isNoContent());
        verify(driverService, never()).updateDisponible(any(), any());
        verify(driverService, times(1)).delete(driverId);
    }

    @Test
    void serviceRoleCannotManageFleet() throws Exception {
        mvc.perform(delete("/api/vehicules/" + vehicleId).header("Authorization", "Bearer service"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(vehicleService);
    }
}
