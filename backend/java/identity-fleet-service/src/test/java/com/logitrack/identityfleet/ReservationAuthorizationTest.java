package com.logitrack.identityfleet;

import com.logitrack.identityfleet.controller.ReservationController;
import com.logitrack.identityfleet.security.SecurityConfig;
import com.logitrack.identityfleet.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReservationController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
@TestPropertySource(properties = "security.oauth2.enabled=true")
class ReservationAuthorizationTest {

    @Autowired MockMvc mvc;
    @MockitoBean ReservationService reservationService;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void reservationRequiresServiceRole() throws Exception {
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            String role = token.equals("service-token") ? "tracking-service" : "client";
            return Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject("test-subject")
                    .claim("realm_access", Map.of("roles", List.of(role)))
                    .build();
        });

        String url = "/api/reservations?shipmentId=" + UUID.randomUUID();
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header("Authorization", "Bearer client-token"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reservations/" + UUID.randomUUID() + "/release")
                        .header("Authorization", "Bearer client-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get(url).header("Authorization", "Bearer service-token"))
                .andExpect(status().isOk());
    }
}
