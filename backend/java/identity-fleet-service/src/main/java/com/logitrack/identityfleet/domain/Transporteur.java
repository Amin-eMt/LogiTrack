package com.logitrack.identityfleet.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "transporteur", schema = "identity_fleet")
public class Transporteur {

    @Id
    @GeneratedValue
    private UUID id;

    @NotBlank
    @Convert(converter = UuidStringConverter.class)
    @Column(name = "utilisateur_id", nullable = false, unique = true)
    private String utilisateurId;

    @NotBlank
    @Column(name = "nom_entreprise", nullable = false)
    private String nomEntreprise;

    @Column(name = "siret")
    private String siret;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Transporteur() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Transporteur(String utilisateurId, String nomEntreprise, String siret) {
        this.utilisateurId = utilisateurId;
        this.nomEntreprise = nomEntreprise;
        this.siret = siret;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getUtilisateurId() { return utilisateurId; }
    public void setUtilisateurId(String utilisateurId) { this.utilisateurId = utilisateurId; }

    public String getNomEntreprise() { return nomEntreprise; }
    public void setNomEntreprise(String nomEntreprise) { this.nomEntreprise = nomEntreprise; }

    public String getSiret() { return siret; }
    public void setSiret(String siret) { this.siret = siret; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
