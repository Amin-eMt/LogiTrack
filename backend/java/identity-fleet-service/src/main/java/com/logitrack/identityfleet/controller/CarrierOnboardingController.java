package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.dto.CarrierOnboardingRequest;
import com.logitrack.identityfleet.service.CarrierOnboardingService;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transporteurs")
public class CarrierOnboardingController {
    private final CarrierOnboardingService onboarding;

    public CarrierOnboardingController(CarrierOnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    @GetMapping("/onboarding")
    public CarrierOnboardingService.Result current(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) throw new AccessDeniedException("Connexion transporteur requise");
        return onboarding.current(jwt.getSubject());
    }

    @PostMapping("/onboarding")
    public CarrierOnboardingService.Result onboard(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CarrierOnboardingRequest request) {
        if (jwt == null) throw new AccessDeniedException("Connexion transporteur requise");
        return onboarding.onboard(jwt.getSubject(), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("preferred_username"), request);
    }
}
