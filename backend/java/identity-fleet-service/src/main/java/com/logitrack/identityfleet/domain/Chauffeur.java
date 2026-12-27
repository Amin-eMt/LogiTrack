package com.logitrack.identityfleet.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "chauffeur", schema = "identity_fleet")
public class Chauffeur {

    @Id
    @GeneratedValue
    private UUID id;

    @NotBlank
    @Convert(converter = UuidStringConverter.class)
    @Column(name = "utilisateur_id", nullable = false, unique = true)
    private String utilisateurId;

    @NotBlank
    @Convert(converter = UuidStringConverter.class)
    @Column(name = "transporteur_id", nullable = false)
    private String transporteurId;

    @Column(name = "permis")
    private String permis;

    @Column(name = "disponible", nullable = false)
    private Boolean disponible = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Chauffeur() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Chauffeur(String utilisateurId, String transporteurId, String permis) {
        this.utilisateurId = utilisateurId;
        this.transporteurId = transporteurId;
        this.permis = permis;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getUtilisateurId() { return utilisateurId; }
    public void setUtilisateurId(String utilisateurId) { this.utilisateurId = utilisateurId; }

    public String getTransporteurId() { return transporteurId; }
    public void setTransporteurId(String transporteurId) { this.transporteurId = transporteurId; }

    public String getPermis() { return permis; }
    public void setPermis(String permis) { this.permis = permis; }

    public Boolean getDisponible() { return disponible; }
    public void setDisponible(Boolean disponible) { this.disponible = disponible; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
