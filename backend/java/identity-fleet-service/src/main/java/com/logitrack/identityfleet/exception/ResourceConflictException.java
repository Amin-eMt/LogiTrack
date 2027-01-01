package com.logitrack.identityfleet.exception;

/** Conflit de ressource : état invalide pour l'opération demandée (HTTP 409). */
public class ResourceConflictException extends RuntimeException {

    public ResourceConflictException(String message) {
        super(message);
    }

    public ResourceConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
