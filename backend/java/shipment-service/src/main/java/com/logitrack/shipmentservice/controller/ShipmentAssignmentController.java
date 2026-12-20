package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentAssignmentController {

    private final ShipmentAssignmentService assignmentService;

    public ShipmentAssignmentController(ShipmentAssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping("/offers/{offerId}/accept")
    public ResponseEntity<ShipmentDto> accept(@PathVariable String offerId,
            @Valid @RequestBody AcceptOfferDto dto, @AuthenticationPrincipal Jwt caller) {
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
