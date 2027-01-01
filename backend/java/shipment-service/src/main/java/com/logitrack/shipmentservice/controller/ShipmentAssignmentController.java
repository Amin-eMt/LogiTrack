package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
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

    public ShipmentAssignmentController(ShipmentAssignmentService assignmentService) {
        this.assignmentService = assignmentService;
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

    @GetMapping("/{requestId}/assignment")
    public ResponseEntity<ShipmentDto> findByRequest(@PathVariable String requestId) {
        ShipmentDto shipment = assignmentService.findByRequestId(java.util.UUID.fromString(requestId));
        return ResponseEntity.ok(shipment);
    }
}
