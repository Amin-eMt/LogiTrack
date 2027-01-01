package com.logitrack.identityfleet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MyProfileUpdateRequest(
        @NotBlank @Size(max = 100) String prenom,
        @NotBlank @Size(max = 100) String nom,
        @Size(max = 20) String immatriculation,
        Integer capaciteKg) {
}
