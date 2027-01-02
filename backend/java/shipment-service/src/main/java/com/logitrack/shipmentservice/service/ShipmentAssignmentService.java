package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.client.FleetReservationClient;
import com.logitrack.shipmentservice.domain.Offer;
import com.logitrack.shipmentservice.domain.Offer.Status;
import com.logitrack.shipmentservice.domain.Shipment;
import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.dto.AcceptOfferDto;
import com.logitrack.shipmentservice.dto.InternalAssignmentDto;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ShipmentAssignmentService {

    private static final Logger log = LoggerFactory.getLogger(ShipmentAssignmentService.class);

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
        // Le sujet du propriétaire de l'offre est aussi celui du chauffeur.
        String carrierUserId = offer.getCarrierUserId();
        if (carrierUserId == null || carrierUserId.isBlank()) {
            throw new ResourceConflictException("Identité du transporteur de l'offre absente");
        }
        String driverUserId = carrierUserId;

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
        String vehiclePlate = fleetReservationClient.vehiclePlateForCarrier(driverUserId);
        Shipment shipment = new Shipment(request, offerId, driverUserId, vehiclePlate);
        shipment.setStatus(Shipment.Status.ASSIGNED);
        shipment = shipmentRepository.save(shipment);

        // Réserver la ressource flotte (chauffeur + véhicule) auprès de Identity & Fleet.
        // Si la réservation échoue (conflit, ressource introuvable, service injoignable),
        // l'exception FleetReservationException propage le rollback de toute la
        // transaction : offre, demande et expédition reviennent à leur état antérieur.
        UUID shipmentId = shipment.getId();
        UUID reservationId = fleetReservationClient.reserve(shipmentId, driverUserId, vehiclePlate,
                carrierUserId, request.getWeightKg());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        fleetReservationClient.release(shipmentId);
                    } catch (RuntimeException ex) {
                        log.error("Fleet reservation release failed after Shipment rollback for {}", shipmentId, ex);
                    }
                } else if (status == STATUS_UNKNOWN) {
                    log.error("Shipment transaction outcome is unknown for reservation of {}; reconcile with Fleet", shipmentId);
                }
            }
        });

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
                        driverUserId,
                        vehiclePlate,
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

    @Transactional(readOnly = true)
    public InternalAssignmentDto findInternalAssignmentById(UUID id) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + id));
        return new InternalAssignmentDto(shipment.getId(), shipment.getDriverUserId(),
                shipment.getStatus().name(), shipment.getRequest().getClientUserId());
    }

    public record Mission(java.util.UUID shipmentId, java.util.UUID requestId,
            String origin, String destination, String vehiclePlate, String status) {}
    public record MissionPage(java.util.List<Mission> items, int page, int size, long totalItems) {}

    @Transactional(readOnly = true)
    public MissionPage missions(String subject, int page, int size) {
        if (subject == null || subject.isBlank()) throw new AccessDeniedException("Connexion requise");
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Pagination invalide");
        var result = shipmentRepository.findByDriverUserId(subject,
                org.springframework.data.domain.PageRequest.of(page, size,
                        org.springframework.data.domain.Sort.by("createdAt", "id").descending()));
        var items = result.map(s -> new Mission(s.getId(), s.getRequest().getId(),
                s.getRequest().getOrigin(), s.getRequest().getDestination(),
                s.getVehiclePlate(), s.getStatus().name())).getContent();
        return new MissionPage(items, page, size, result.getTotalElements());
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
