package com.logitrack.shipmentservice.client;

/**
 * Échec de la réservation flotte (conflit de ressource, chauffeur/véhicule introuvable,
 * service indisponible). L'acceptation d'offre doit échouer et sa transaction se dérouler.
 */
public class FleetReservationException extends RuntimeException {

    public FleetReservationException(String message) {
        super(message);
    }

    public FleetReservationException(String message, Throwable cause) {
        super(message, cause);
    }
}
