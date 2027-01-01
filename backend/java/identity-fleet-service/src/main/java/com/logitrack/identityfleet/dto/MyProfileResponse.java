package com.logitrack.identityfleet.dto;

public record MyProfileResponse(
        String subject,
        String email,
        String prenom,
        String nom,
        String role,
        String carrierId,
        String vehicleId,
        String immatriculation,
        Integer capaciteKg) {
}
