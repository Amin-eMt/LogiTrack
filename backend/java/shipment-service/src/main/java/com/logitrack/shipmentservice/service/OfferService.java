package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.domain.Offer;
import com.logitrack.shipmentservice.domain.Offer.Status;
import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.dto.CreateOfferDto;
import com.logitrack.shipmentservice.dto.OfferDto;
import com.logitrack.shipmentservice.exception.ResourceConflictException;
import com.logitrack.shipmentservice.exception.ResourceNotFoundException;
import com.logitrack.shipmentservice.repository.OfferRepository;
import com.logitrack.shipmentservice.repository.ShipmentRequestRepository;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfferService {

    private final com.logitrack.shipmentservice.event.EventPublisher events;
    private final OfferRepository offerRepository;
    private final ShipmentRequestRepository requestRepository;
    private final FleetReservationClient fleetReservationClient;

    public OfferService(OfferRepository offerRepository,
            ShipmentRequestRepository requestRepository,
            FleetReservationClient fleetReservationClient, com.logitrack.shipmentservice.event.EventPublisher events) {
        this.events = events;
        this.offerRepository = offerRepository;
        this.requestRepository = requestRepository;
        this.fleetReservationClient = fleetReservationClient;
    }

    @Transactional
    public OfferDto create(CreateOfferDto dto) {
        ShipmentRequest request = requestRepository.findById(UUID.fromString(dto.getRequestId()))
                .orElseThrow(() -> new ResourceNotFoundException("Shipment request not found: " + dto.getRequestId()));

        if (request.getStatus() != ShipmentRequest.Status.OPEN) {
            throw new ResourceConflictException("Cette demande n’accepte plus de propositions.");
        }
        // Refuse a proposal before it becomes visible to a client if its carrier
        // has not registered exactly one available vehicle in Fleet.
        var vehicle = fleetReservationClient.vehicleDetailsForCarrier(dto.getCarrierUserId());
        if (vehicle == null || vehicle.vehiclePlate() == null || vehicle.vehiclePlate().isBlank()) {
            throw new ResourceConflictException(
                    "Le transporteur doit enregistrer un véhicule Fleet disponible avant de proposer une offre.");
        }
        if (request.getWeightKg() == null || request.getWeightKg() <= 0
                || vehicle.capacityKg() == null || vehicle.capacityKg() < request.getWeightKg()) {
            throw new ResourceConflictException(
                    "La capacité du véhicule est insuffisante pour le poids de la marchandise.");
        }

        Offer offer = new Offer(dto.getCarrierUserId(), request, dto.getPrice(),
                dto.getEstimatedDeliveryDays());
        offer.setStatus(Status.PENDING);
        offer = offerRepository.save(offer);
        events.publish(UUID.randomUUID(), "OfferCreated", 1, java.time.LocalDateTime.now(), request.getId(),
                java.util.Map.of("requestId", request.getId(), "offerId", offer.getId(),
                    "clientUserId", request.getClientUserId(), "carrierUserId", offer.getCarrierUserId()));
        return toDto(offer);
    }

    @Transactional(readOnly = true)
    public List<OfferDto> findByRequestId(UUID requestId) {
        return offerRepository.findByRequestId(requestId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public OfferDto findById(UUID id) {
        Offer offer = offerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + id));
        return toDto(offer);
    }

    /** Retourne l'offre en vérifiant qu'elle appartient bien à la demande du chemin (404 sinon). */
    @Transactional(readOnly = true)
    public OfferDto findOwnedByRequest(UUID requestId, UUID offerId) {
        Offer offer = offerRepository.findOwnedByRequest(requestId, offerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Offer " + offerId + " does not belong to request " + requestId));
        return toDto(offer);
    }

    @Transactional
    public OfferDto reject(UUID offerId, String clientSubject) {
        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + offerId));
        if (clientSubject == null || !offer.getRequest().getClientUserId().equals(clientSubject)) {
            throw new AccessDeniedException("Only the request owner may reject an offer.");
        }
        if (offer.getStatus() != Status.PENDING || offer.getRequest().getStatus() != ShipmentRequest.Status.OPEN) {
            throw new ResourceConflictException("Cette offre ne peut plus être refusée dans l’état actuel.");
        }
        offer.setStatus(Status.REJECTED);
        return toDto(offerRepository.save(offer));
    }
    private OfferDto toDto(Offer offer) {
        OfferDto dto = new OfferDto();
        dto.setId(offer.getId());
        dto.setCarrierUserId(offer.getCarrierUserId());
        dto.setRequestId(offer.getRequest().getId());
        dto.setPrice(offer.getPrice());
        dto.setEstimatedDeliveryDays(offer.getEstimatedDeliveryDays());
        dto.setStatus(offer.getStatus().name());
        dto.setCreatedAt(offer.getCreatedAt());
        dto.setUpdatedAt(offer.getUpdatedAt());
        return dto;
    }
}
