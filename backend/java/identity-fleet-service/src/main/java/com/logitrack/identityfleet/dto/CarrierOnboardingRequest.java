package com.logitrack.identityfleet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CarrierOnboardingRequest(
        @NotBlank @Size(max = 20) String immatriculation,
        @NotNull @Positive Integer capaciteKg) {
}
