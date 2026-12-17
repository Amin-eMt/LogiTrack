package com.logitrack.shipmentservice.service;

import com.logitrack.shipmentservice.domain.Offer;
import com.logitrack.shipmentservice.domain.Offer.Status;
import com.logitrack.shipmentservice.domain.ShipmentRequest;
import com.logitrack.shipmentservice.dto.CreateOfferDto;
import com.logitrack.shipmentservice.dto.OfferDto;
import com.logitrack.shipmentservice.repository.OfferRepository;
import com.logitrack.shipmentservice.repository.ShipmentRequestRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfferService {

    private final OfferRepository offerRepository;
    private final ShipmentRequestRepository requestRepository;

    public OfferService(OfferRepository offerRepository,
            ShipmentRequestRepository requestRepository) {
        this.offerRepository = offerRepository;
        this.requestRepository = requestRepository;
    }

    @Transactional
    public OfferDto create(CreateOfferDto dto) {
        ShipmentRequest request = requestRepository.findById(UUID.fromString(dto.getRequestId()))
                .orElseThrow(() -> new IllegalArgumentException("Shipment request not found: " + dto.getRequestId()));

        Offer offer = new Offer(dto.getCarrierUserId(), request, dto.getPrice(),
                dto.getEstimatedDeliveryDays());
        offer.setStatus(Status.PENDING);
        offer = offerRepository.save(offer);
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
                .orElseThrow(() -> new IllegalArgumentException("Offer not found: " + id));
        return toDto(offer);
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
