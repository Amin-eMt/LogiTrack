package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
import com.logitrack.shipmentservice.dto.OfferDto;
import com.logitrack.shipmentservice.service.OfferService;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentAssignmentController {

    private final ShipmentAssignmentService assignmentService;
    private final OfferService offerService;

    public ShipmentAssignmentController(ShipmentAssignmentService assignmentService, OfferService offerService) {
        this.assignmentService = assignmentService;
        this.offerService = offerService;
    }

    @GetMapping("/missions")
    public ShipmentAssignmentService.MissionPage missions(@AuthenticationPrincipal Jwt caller,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") int page,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") int size) {
        if (caller == null) throw new org.springframework.security.access.AccessDeniedException("Connexion requise");
        return assignmentService.missions(caller.getSubject(), page, size);
    }

    @PostMapping("/offers/{offerId}/accept")
    public ResponseEntity<ShipmentDto> accept(@PathVariable String offerId,
            @AuthenticationPrincipal Jwt caller) {
        AcceptOfferDto dto = new AcceptOfferDto();
        dto.setOfferId(offerId);
        ShipmentDto shipment = assignmentService.acceptOffer(dto, caller == null ? null : caller.getSubject());
        return ResponseEntity.ok(shipment);
    }

    @PostMapping("/offers/{offerId}/reject")
    public ResponseEntity<OfferDto> reject(@PathVariable String offerId,
            @AuthenticationPrincipal Jwt caller) {
        OfferDto rejected = offerService.reject(java.util.UUID.fromString(offerId),
                caller == null ? null : caller.getSubject());
        return ResponseEntity.ok(rejected);
    }
    @GetMapping("/{requestId}/assignment")
    public ResponseEntity<ShipmentDto> findByRequest(@PathVariable String requestId) {
        ShipmentDto shipment = assignmentService.findByRequestId(java.util.UUID.fromString(requestId));
        return ResponseEntity.ok(shipment);
    }
}
