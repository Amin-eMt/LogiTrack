package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.domain.Offer;
import com.logitrack.shipmentservice.domain.Offer.Status;
import com.logitrack.shipmentservice.domain.Shipment;
import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
import com.logitrack.shipmentservice.repository.OfferRepository;
import com.logitrack.shipmentservice.repository.ShipmentRequestRepository;
import com.logitrack.shipmentservice.repository.ShipmentRepository;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentAssignmentService {

    private final OfferRepository offerRepository;
    private final ShipmentRequestRepository requestRepository;
    private final ShipmentRepository shipmentRepository;

    public ShipmentAssignmentService(OfferRepository offerRepository,
            ShipmentRequestRepository requestRepository,
            ShipmentRepository shipmentRepository) {
        this.offerRepository = offerRepository;
        this.requestRepository = requestRepository;
        this.shipmentRepository = shipmentRepository;
    }

    @Transactional
    public ShipmentDto acceptOffer(AcceptOfferDto dto) {
        UUID offerId = UUID.fromString(dto.getOfferId());

        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new IllegalArgumentException("Offer not found: " + offerId));

        if (offer.getStatus() != Status.PENDING) {
            throw new IllegalStateException("Offer is no longer pending: " + offerId);
        }

        ShipmentRequest request = requestRepository.findByIdForUpdate(offer.getRequest().getId())
                .orElseThrow(() -> new IllegalArgumentException("Shipment request not found"));
        if (request.getStatus() != ShipmentRequest.Status.OPEN) {
            throw new IllegalStateException("Request is no longer open: " + request.getId());
        }

        // Accept the offer and mark the request as accepted
        offer.setStatus(Status.ACCEPTED);
        offerRepository.save(offer);

        request.setStatus(ShipmentRequest.Status.ACCEPTED);
        requestRepository.save(request);

        // Create the shipment
        Shipment shipment = new Shipment(request, dto.getDriverUserId(), dto.getVehiclePlate());
        shipment.setStatus(Shipment.Status.ASSIGNED);
        shipment = shipmentRepository.save(shipment);

        return toDto(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentDto findByRequestId(UUID requestId) {
        Shipment shipment = shipmentRepository.findByRequestId(requestId);
        if (shipment == null) {
            throw new IllegalArgumentException("Shipment not found for request: " + requestId);
        }
        return toDto(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentDto findById(UUID id) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Shipment not found: " + id));
        return toDto(shipment);
    }

    private ShipmentDto toDto(Shipment shipment) {
        ShipmentDto dto = new ShipmentDto();
        dto.setId(shipment.getId());
        dto.setRequestId(shipment.getRequest().getId());
        dto.setDriverUserId(shipment.getDriverUserId());
        dto.setVehiclePlate(shipment.getVehiclePlate());
        dto.setStatus(shipment.getStatus().name());
        dto.setCreatedAt(shipment.getCreatedAt());
        dto.setUpdatedAt(shipment.getUpdatedAt());
        return dto;
    }
}
