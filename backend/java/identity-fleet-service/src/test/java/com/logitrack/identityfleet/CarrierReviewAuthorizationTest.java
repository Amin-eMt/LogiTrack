package com.logitrack.identityfleet;

import com.logitrack.identityfleet.controller.CarrierReviewController;
import com.logitrack.identityfleet.security.SecurityConfig;
import com.logitrack.identityfleet.service.CarrierReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.data.domain.Page;
import java.util.List;
import java.util.Map;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CarrierReviewController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = "security.oauth2.enabled=true")
class CarrierReviewAuthorizationTest {
    @Autowired MockMvc mvc;
    @MockitoBean CarrierReviewService reviews;
    @MockitoBean CarrierReviewService.Decisions decisions;
    @MockitoBean JwtDecoder decoder;
    @Test void onlyAdministratorsCanListReviews() throws Exception {
        when(decoder.decode(anyString())).thenAnswer(i -> {
            String token = i.getArgument(0);
            return Jwt.withTokenValue(token).header("alg", "none").subject("test-subject")
                .audience(List.of(token.equals("wrong-audience") ? "other-api" : "logitrack-identity-fleet-api"))
                .claim("realm_access", Map.of("roles", List.of((token.equals("admin") || token.equals("wrong-audience")) ? "admin" : "client"))).build();
        });
        when(reviews.pending(0, 20)).thenReturn(Page.empty());
        String path = "/api/admin/carrier-registrations";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer client")).andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", "Bearer wrong-audience")).andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", "Bearer admin")).andExpect(status().isOk());
    }
}
