package com.logitrack.shipmentservice.controller;

import com.logitrack.shipmentservice.dto.CreateShipmentRequestDto;
import com.logitrack.shipmentservice.dto.ShipmentRequestDto;
import com.logitrack.shipmentservice.service.ShipmentRequestService;

import java.util.List;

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
@RequestMapping("/api/shipments/requests")
public class ShipmentRequestController {

    private final ShipmentRequestService requestService;

    public ShipmentRequestController(ShipmentRequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    public ResponseEntity<ShipmentRequestDto> create(@Valid @RequestBody CreateShipmentRequestDto dto,
            @AuthenticationPrincipal Jwt caller) {
        if (caller != null && !caller.getSubject().equals(dto.getClientUserId())) {
            throw new AccessDeniedException("Client identifier does not match the token subject.");
        }
        ShipmentRequestDto created = requestService.create(dto);
        return ResponseEntity.ok(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ShipmentRequestDto> findById(@PathVariable String id) {
        ShipmentRequestDto dto = requestService.findById(java.util.UUID.fromString(id));
        return ResponseEntity.ok(dto);
    }

    @GetMapping
    public ResponseEntity<List<ShipmentRequestDto>> findAllOpen() {
        List<ShipmentRequestDto> requests = requestService.findOpenRequests();
        return ResponseEntity.ok(requests);
    }

    @GetMapping("/client/{clientUserId}")
    public ResponseEntity<List<ShipmentRequestDto>> findByClient(@PathVariable String clientUserId) {
        List<ShipmentRequestDto> requests = requestService.findByClientUserId(clientUserId);
        return ResponseEntity.ok(requests);
    }
}
