package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.CreateOfferDto;
import com.logitrack.shipmentservice.dto.OfferDto;
import com.logitrack.shipmentservice.service.OfferService;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/shipments/requests/{requestId}/offers")
public class OfferController {

    private final OfferService offerService;

    public OfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @PostMapping
    public ResponseEntity<OfferDto> create(@PathVariable String requestId,
            @Valid @RequestBody CreateOfferDto dto, @AuthenticationPrincipal Jwt caller) {
        if (caller != null && !caller.getSubject().equals(dto.getCarrierUserId())) {
            throw new AccessDeniedException("Carrier identifier does not match the token subject.");
        }
        dto.setRequestId(requestId);
        OfferDto created = offerService.create(dto);
        return ResponseEntity.ok(created);
    }

    @GetMapping
    public ResponseEntity<List<OfferDto>> findByRequest(@PathVariable String requestId) {
        List<OfferDto> offers = offerService.findByRequestId(UUID.fromString(requestId));
        return ResponseEntity.ok(offers);
    }

    @GetMapping("/{offerId}")
    public ResponseEntity<OfferDto> findById(@PathVariable String requestId, @PathVariable String offerId) {
        // Vérifie que l'offre appartient bien à la demande du chemin (sinon 404).
        OfferDto dto = offerService.findOwnedByRequest(UUID.fromString(requestId), UUID.fromString(offerId));
        return ResponseEntity.ok(dto);
    }
}
