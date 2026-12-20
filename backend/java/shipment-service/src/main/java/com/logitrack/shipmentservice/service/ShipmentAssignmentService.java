package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.domain.Offer;
import com.logitrack.shipmentservice.domain.Offer.Status;
import com.logitrack.shipmentservice.domain.Shipment;
import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.ShipmentDto;
import com.logitrack.shipmentservice.event.EventPublisher;
import com.logitrack.shipmentservice.event.OfferAcceptedPayload;
import com.logitrack.shipmentservice.event.ShipmentAssignedPayload;
import com.logitrack.shipmentservice.exception.ResourceConflictException;
import com.logitrack.shipmentservice.exception.ResourceNotFoundException;
import com.logitrack.shipmentservice.repository.OfferRepository;
import com.logitrack.shipmentservice.repository.ShipmentRequestRepository;
import com.logitrack.shipmentservice.repository.ShipmentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentAssignmentService {

    private final OfferRepository offerRepository;
    private final ShipmentRequestRepository requestRepository;
    private final ShipmentRepository shipmentRepository;
    private final FleetReservationClient fleetReservationClient;
    private final EventPublisher eventPublisher;

    public ShipmentAssignmentService(OfferRepository offerRepository,
            ShipmentRequestRepository requestRepository,
            ShipmentRepository shipmentRepository,
            FleetReservationClient fleetReservationClient,
            EventPublisher eventPublisher) {
        this.offerRepository = offerRepository;
        this.requestRepository = requestRepository;
        this.shipmentRepository = shipmentRepository;
        this.fleetReservationClient = fleetReservationClient;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ShipmentDto acceptOffer(AcceptOfferDto dto) {
        return acceptOffer(dto, null);
    }

    @Transactional
    public ShipmentDto acceptOffer(AcceptOfferDto dto, String clientSubject) {
        UUID offerId = UUID.fromString(dto.getOfferId());

        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + offerId));

        if (offer.getStatus() != Status.PENDING) {
            throw new ResourceConflictException("Offer is no longer pending: " + offerId);
        }

        ShipmentRequest request = requestRepository.findByIdForUpdate(offer.getRequest().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Shipment request not found"));
        if (clientSubject != null && !clientSubject.equals(request.getClientUserId())) {
            throw new AccessDeniedException("Only the request owner may accept an offer.");
        }
        if (request.getStatus() != ShipmentRequest.Status.OPEN) {
            throw new ResourceConflictException("Request is no longer open: " + request.getId());
        }

        // Garde d'application contre la double expédition ; la contrainte d'unicité
        // en base (uq_shipment_request) est le garant final contre la concurrence.
        if (shipmentRepository.findByRequestId(request.getId()) != null) {
            throw new ResourceConflictException(
                    "A shipment already exists for request " + request.getId());
        }

        // Accept the offer and mark the request as accepted
        offer.setStatus(Status.ACCEPTED);
        offer.setUpdatedAt(LocalDateTime.now());
        offerRepository.save(offer);

        request.setStatus(ShipmentRequest.Status.ACCEPTED);
        request.setUpdatedAt(LocalDateTime.now());
        requestRepository.save(request);

        // Event: OfferAccepted
        eventPublisher.publish(
                UUID.randomUUID(),
                "OfferAccepted",
                1,
                LocalDateTime.now(),
                request.getId(),
                new OfferAcceptedPayload(
                        request.getId(),
                        offerId,
                        offer.getCarrierUserId(),
                        offer.getPrice(),
                        offer.getEstimatedDeliveryDays(),
                        LocalDateTime.now()
                )
        );

        // Create the shipment, referencing the accepted offer.
        Shipment shipment = new Shipment(request, offerId, dto.getDriverUserId(), dto.getVehiclePlate());
        shipment.setStatus(Shipment.Status.ASSIGNED);
        shipment = shipmentRepository.save(shipment);

        // Réserver la ressource flotte (chauffeur + véhicule) auprès de Identity & Fleet.
        // Si la réservation échoue (conflit, ressource introuvable, service injoignable),
        // l'exception FleetReservationException propage le rollback de toute la
        // transaction : offre, demande et expédition reviennent à leur état antérieur.
        UUID reservationId = fleetReservationClient.reserve(shipment.getId(), dto.getDriverUserId(), dto.getVehiclePlate());

        // Event: ShipmentAssigned (with reservationId from Fleet response)
        eventPublisher.publish(
                UUID.randomUUID(),
                "ShipmentAssigned",
                1,
                LocalDateTime.now(),
                shipment.getId(),
                new ShipmentAssignedPayload(
                        shipment.getId(),
                        request.getId(),
                        offerId,
                        dto.getDriverUserId(),
                        dto.getVehiclePlate(),
                        shipment.getStatus().name(),
                        reservationId,
                        LocalDateTime.now()
                )
        );

        return toDto(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentDto findByRequestId(UUID requestId) {
        Shipment shipment = shipmentRepository.findByRequestId(requestId);
        if (shipment == null) {
            throw new ResourceNotFoundException("Shipment not found for request: " + requestId);
        }
        return toDto(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentDto findById(UUID id) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + id));
        return toDto(shipment);
    }

    private ShipmentDto toDto(Shipment shipment) {
        ShipmentDto dto = new ShipmentDto();
        dto.setId(shipment.getId());
        dto.setRequestId(shipment.getRequest().getId());
        dto.setAcceptedOfferId(shipment.getAcceptedOfferId());
        dto.setDriverUserId(shipment.getDriverUserId());
        dto.setVehiclePlate(shipment.getVehiclePlate());
        dto.setStatus(shipment.getStatus().name());
        dto.setCreatedAt(shipment.getCreatedAt());
        dto.setUpdatedAt(shipment.getUpdatedAt());
        return dto;
    }
}
