package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.service.CarrierReviewService;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/carrier-registrations")
public class CarrierReviewController {
    private final CarrierReviewService reviews;
    private final CarrierReviewService.Decisions decisions;
    public CarrierReviewController(CarrierReviewService reviews, CarrierReviewService.Decisions decisions) {
        this.reviews = reviews; this.decisions = decisions;
    }
    @Configuration
    static class DecisionConfig {
        @Bean CarrierReviewService.Decisions decisions(CarrierReviewService reviews,
                com.logitrack.identityfleet.service.KeycloakRegistrationClient keycloak) {
            return new CarrierReviewService.Decisions(reviews, keycloak);
        }
    }
    @GetMapping
    public Page<CarrierReviewService.Summary> pending(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException();
        return reviews.pending(page, size);
    }
    @GetMapping("/{id}/document")
    public ResponseEntity<byte[]> document(@PathVariable UUID id) {
        var doc = reviews.document(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(doc.type()))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=justificatif")
            .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore()).body(doc.bytes());
    }
    @PostMapping("/{id}/approve")
    public CarrierReviewService.Summary approve(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return decisions.approve(id, jwt.getSubject());
    }
    @PostMapping("/{id}/reject")
    public CarrierReviewService.Summary reject(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return reviews.reject(id, jwt.getSubject());
    }
}
