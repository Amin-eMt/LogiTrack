package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shipments/offers/{offerId}/accept")
public class ShipmentAssignmentController {

    private final ShipmentAssignmentService assignmentService;

    public ShipmentAssignmentController(ShipmentAssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping
    public ResponseEntity<ShipmentDto> accept(@PathVariable String offerId,
            @RequestBody AcceptOfferDto dto) {
        dto.setOfferId(offerId);
        ShipmentDto shipment = assignmentService.acceptOffer(dto);
        return ResponseEntity.ok(shipment);
    }

    @RequestMapping("/api/shipments/{requestId}/assignment")
    public ResponseEntity<ShipmentDto> findByRequest(@PathVariable String requestId) {
        ShipmentDto shipment = assignmentService.findByRequestId(java.util.UUID.fromString(requestId));
        return ResponseEntity.ok(shipment);
    }
}
