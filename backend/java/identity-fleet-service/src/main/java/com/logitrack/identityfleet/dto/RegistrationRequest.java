package com.logitrack.identityfleet.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RegistrationRequest(
        @NotBlank @Size(max = 100) String nom,
        @NotBlank @Size(max = 100) String prenom,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 128) String password,
        @NotNull AccountType type,
        @Size(max = 20) String immatriculation,
        @Positive Integer capaciteKg) {
    public enum AccountType { CLIENT, TRANSPORTEUR }

    @Override
    public String toString() { return "RegistrationRequest[redacted]"; }
}
