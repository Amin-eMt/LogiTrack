package com.logitrack.shipmentservice.client;

import java.util.UUID;

/**
 * Contrat d'appel inter-services vers Identity & Fleet : réservation d'une
 * ressource flotte (chauffeur + véhicule) pour une expédition.
 *
 * <p>Le service Shipment appelle ce client lors de l'acceptation d'une offre.
 * Une exception {@link FleetReservationException} est levée si la réservation
 * échoue (conflit, ressource introuvable, service indisponible) : l'acceptation
 * doit alors être annulée (rollback transactionnel) pour rester cohérente.
 */
public interface FleetReservationClient {

    record VehicleDetails(String vehiclePlate, Integer capacityKg) { }

    /** Retourne le véhicule unique du transporteur de l'offre. */
    String vehiclePlateForCarrier(String carrierUserId);

    /** Retourne le véhicule et sa capacité pour contrôler une offre avant publication. */
    VehicleDetails vehicleDetailsForCarrier(String carrierUserId);

    /**
     * Réserve le chauffeur et le véhicule pour l'expédition donnée.
     *
     * @return l'identifiant de la réservation créée côté Fleet
     * @throws FleetReservationException si la réservation n'est pas possible
     */
    UUID reserve(UUID shipmentId, String driverUserId, String vehiclePlate, String carrierUserId, int weightKg);

    /** Libère la réservation de l'expédition (annulation de l'affectation). */
    void release(UUID shipmentId);
}
