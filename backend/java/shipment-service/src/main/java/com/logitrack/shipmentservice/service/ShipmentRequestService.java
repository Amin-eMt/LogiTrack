package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.domain.ShipmentRequest.Status;
import com.logitrack.shipmentservice.dto.CreateShipmentRequestDto;
import com.logitrack.shipmentservice.dto.ShipmentRequestDto;
import com.logitrack.shipmentservice.exception.ResourceNotFoundException;
import com.logitrack.shipmentservice.repository.ShipmentRequestRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentRequestService {

    private final ShipmentRequestRepository requestRepository;

    public ShipmentRequestService(ShipmentRequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    @Transactional
    public ShipmentRequestDto create(CreateShipmentRequestDto dto) {
        ShipmentRequest request = new ShipmentRequest(
                dto.getClientUserId(),
                dto.getOrigin(),
                dto.getDestination(),
                dto.getGoodsDescription(),
                dto.getWeightKg()
        );
        request.setStatus(Status.OPEN);
        request = requestRepository.save(request);
        return toDto(request);
    }

    @Transactional(readOnly = true)
    public ShipmentRequestDto findById(UUID id) {
        ShipmentRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment request not found: " + id));
        return toDto(request);
    }

    @Transactional(readOnly = true)
    public List<ShipmentRequestDto> findByClientUserId(String clientUserId) {
        return requestRepository.findByClientUserId(clientUserId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ShipmentRequestDto> findOpenRequests() {
        return requestRepository.findOpenRequests()
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private ShipmentRequestDto toDto(ShipmentRequest request) {
        ShipmentRequestDto dto = new ShipmentRequestDto();
        dto.setId(request.getId());
        dto.setClientUserId(request.getClientUserId());
        dto.setOrigin(request.getOrigin());
        dto.setDestination(request.getDestination());
        dto.setGoodsDescription(request.getGoodsDescription());
        dto.setWeightKg(request.getWeightKg());
        dto.setStatus(request.getStatus().name());
        dto.setCreatedAt(request.getCreatedAt());
        dto.setUpdatedAt(request.getUpdatedAt());
        return dto;
    }
}
