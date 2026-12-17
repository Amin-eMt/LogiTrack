-- LogiTrack - Identity & Fleet microservice
-- Schéma dédié : identity_fleet
-- Migration V1 : création du schéma

CREATE SCHEMA IF NOT EXISTS identity_fleet;

SET search_path TO identity_fleet;

-- Table des utilisateurs (profils applicatifs, credentials gérés par Keycloak)
CREATE TABLE IF NOT EXISTS utilisateur (
    id              UUID PRIMARY KEY,
    keycloak_sub    VARCHAR(255) NOT NULL UNIQUE,
    email           VARCHAR(255) NOT NULL UNIQUE,
    nom             VARCHAR(100),
    prenom          VARCHAR(100),
    role            VARCHAR(50) NOT NULL,        -- CLIENT, TRANSPORTEUR, CHAUFFEUR, ADMINISTRATEUR
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Table des transporteurs
CREATE TABLE IF NOT EXISTS transporteur (
    id              UUID PRIMARY KEY,
    utilisateur_id  UUID NOT NULL REFERENCES utilisateur(id),
    nom_entreprise  VARCHAR(255) NOT NULL,
    siret           VARCHAR(20),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Table des chauffeurs
CREATE TABLE IF NOT EXISTS chauffeur (
    id              UUID PRIMARY KEY,
    utilisateur_id  UUID NOT NULL REFERENCES utilisateur(id),
    transporteur_id UUID NOT NULL REFERENCES transporteur(id),
    permis          VARCHAR(50),
    disponible      BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Table des véhicules
CREATE TABLE IF NOT EXISTS vehicule (
    id              UUID PRIMARY KEY,
    transporteur_id UUID NOT NULL REFERENCES transporteur(id),
    immatriculation VARCHAR(20) NOT NULL,
    marque          VARCHAR(100),
    modele          VARCHAR(100),
    capacite_kg     INTEGER,
    disponible      BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Index utiles
CREATE INDEX IF NOT EXISTS idx_utilisateur_keycloak_sub ON utilisateur(keycloak_sub);
CREATE INDEX IF NOT EXISTS idx_chauffeur_transporteur ON chauffeur(transporteur_id);
CREATE INDEX IF NOT EXISTS idx_vehicule_transporteur ON vehicule(transporteur_id);
