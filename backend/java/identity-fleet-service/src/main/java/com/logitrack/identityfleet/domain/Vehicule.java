package com.logitrack.identityfleet.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "vehicule", schema = "identity_fleet")
public class Vehicule {

    @Id
    @GeneratedValue
    private UUID id;

    @NotBlank
    @Convert(converter = UuidStringConverter.class)
    @Column(name = "transporteur_id", nullable = false)
    private String transporteurId;

    @NotBlank
    @Column(name = "immatriculation", nullable = false, unique = true)
    private String immatriculation;

    @Column(name = "marque")
    private String marque;

    @Column(name = "modele")
    private String modele;

    @Column(name = "capacite_kg")
    private Integer capaciteKg;

    @Column(name = "disponible", nullable = false)
    private Boolean disponible = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Vehicule() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Vehicule(String transporteurId, String immatriculation, String marque, String modele, Integer capaciteKg) {
        this.transporteurId = transporteurId;
        this.immatriculation = immatriculation;
        this.marque = marque;
        this.modele = modele;
        this.capaciteKg = capaciteKg;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getTransporteurId() { return transporteurId; }
    public void setTransporteurId(String transporteurId) { this.transporteurId = transporteurId; }

    public String getImmatriculation() { return immatriculation; }
    public void setImmatriculation(String immatriculation) { this.immatriculation = immatriculation; }

    public String getMarque() { return marque; }
    public void setMarque(String marque) { this.marque = marque; }

    public String getModele() { return modele; }
    public void setModele(String modele) { this.modele = modele; }

    public Integer getCapaciteKg() { return capaciteKg; }
    public void setCapaciteKg(Integer capaciteKg) { this.capaciteKg = capaciteKg; }

    public Boolean getDisponible() { return disponible; }
    public void setDisponible(Boolean disponible) { this.disponible = disponible; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
