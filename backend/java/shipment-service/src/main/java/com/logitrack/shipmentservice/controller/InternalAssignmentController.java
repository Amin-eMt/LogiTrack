package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.InternalAssignmentDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
import com.logitrack.shipmentservice.service.ShipmentAssignmentService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/shipments")
public class InternalAssignmentController {
    private final ShipmentAssignmentService assignments;

    public InternalAssignmentController(ShipmentAssignmentService assignments) {
        this.assignments = assignments;
    }

    @GetMapping("/{shipmentId}/assignment")
    public InternalAssignmentDto findByShipmentId(@PathVariable UUID shipmentId) {
        ShipmentDto shipment = assignments.findById(shipmentId);
        return new InternalAssignmentDto(shipment.getId(), shipment.getDriverUserId(), shipment.getStatus());
    }
}
