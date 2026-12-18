package com.logitrack.shipmentservice.exception;

/**
 * Conflit d'état métier (HTTP 409) : l'opération demandée viole une
 * règle de business (demande non ouverte, offre non en attente, double
 * affectation, etc.).
 */
public class ResourceConflictException extends RuntimeException {

    public ResourceConflictException(String message) {
        super(message);
    }

    public ResourceConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
