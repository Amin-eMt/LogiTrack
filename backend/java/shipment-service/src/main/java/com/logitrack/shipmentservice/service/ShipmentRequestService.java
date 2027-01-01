package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.domain.ShipmentRequest.Status;
import com.logitrack.shipmentservice.dto.CreateShipmentRequestDto;
import com.logitrack.shipmentservice.dto.ShipmentRequestDto;
import com.logitrack.shipmentservice.event.EventPublisher;
import com.logitrack.shipmentservice.event.ShipmentRequestCreatedPayload;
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
    private final EventPublisher eventPublisher;

    public ShipmentRequestService(ShipmentRequestRepository requestRepository,
                                  EventPublisher eventPublisher) {
        this.requestRepository = requestRepository;
        this.eventPublisher = eventPublisher;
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
        request.setOriginLatitude(dto.getOriginLatitude());
        request.setOriginLongitude(dto.getOriginLongitude());
        request.setDestinationLatitude(dto.getDestinationLatitude());
        request.setDestinationLongitude(dto.getDestinationLongitude());
        request.setStatus(Status.OPEN);
        request = requestRepository.save(request);

        // Publish ShipmentRequestCreated event (outbox)
        eventPublisher.publish(
                UUID.randomUUID(),
                "ShipmentRequestCreated",
                1,
                request.getCreatedAt(),
                request.getId(),
                new ShipmentRequestCreatedPayload(
                        request.getId(),
                        request.getClientUserId(),
                        request.getOrigin(),
                        request.getDestination(),
                        request.getGoodsDescription(),
                        request.getWeightKg(),
                        request.getStatus().name(),
                        request.getCreatedAt()
                )
        );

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
        dto.setOriginLatitude(request.getOriginLatitude());
        dto.setOriginLongitude(request.getOriginLongitude());
        dto.setDestinationLatitude(request.getDestinationLatitude());
        dto.setDestinationLongitude(request.getDestinationLongitude());
        dto.setGoodsDescription(request.getGoodsDescription());
        dto.setWeightKg(request.getWeightKg());
        dto.setStatus(request.getStatus().name());
        dto.setCreatedAt(request.getCreatedAt());
        dto.setUpdatedAt(request.getUpdatedAt());
        return dto;
    }
}
