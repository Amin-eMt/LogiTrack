package com.logitrack.identityfleet.exception;

public class RegistrationUnavailableException extends RuntimeException {
    public RegistrationUnavailableException() { super("Service d’inscription indisponible"); }
}
