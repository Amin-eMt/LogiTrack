-- LogiTrack — Initialisation des schémas PostgreSQL
-- Exécuté automatiquement au premier démarrage du conteneur PostgreSQL
-- (via docker-entrypoint-initdb.d)

-- ============================================================
-- SCHÉMA IDENTITY_FLEET
-- ============================================================
CREATE SCHEMA IF NOT EXISTS identity_fleet;
GRANT ALL ON SCHEMA identity_fleet TO logitrack;

SET search_path TO identity_fleet;

-- Utilisateurs (profils applicatifs, credentials gérés par Keycloak)
CREATE TABLE IF NOT EXISTS utilisateur (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    keycloak_sub    VARCHAR(255) NOT NULL UNIQUE,
    email           VARCHAR(255) NOT NULL UNIQUE,
    nom             VARCHAR(100),
    prenom          VARCHAR(100),
    role            VARCHAR(50) NOT NULL CHECK (role IN ('CLIENT', 'TRANSPORTEUR', 'CHAUFFEUR', 'ADMINISTRATEUR')),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_utilisateur_keycloak_sub ON utilisateur(keycloak_sub);
CREATE INDEX IF NOT EXISTS idx_utilisateur_email ON utilisateur(email);
CREATE INDEX IF NOT EXISTS idx_utilisateur_role ON utilisateur(role);

-- Transporteurs
CREATE TABLE IF NOT EXISTS transporteur (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    utilisateur_id  UUID NOT NULL REFERENCES utilisateur(id),
    nom_entreprise  VARCHAR(255) NOT NULL,
    siret           VARCHAR(20),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_transporteur_utilisateur ON transporteur(utilisateur_id);
CREATE INDEX IF NOT EXISTS idx_transporteur_siret ON transporteur(siret);

-- Chauffeurs
CREATE TABLE IF NOT EXISTS chauffeur (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    utilisateur_id  UUID NOT NULL REFERENCES utilisateur(id),
    transporteur_id UUID NOT NULL REFERENCES transporteur(id),
    permis          VARCHAR(50),
    disponible      BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_chauffeur_utilisateur ON chauffeur(utilisateur_id);
CREATE INDEX IF NOT EXISTS idx_chauffeur_transporteur ON chauffeur(transporteur_id);
CREATE INDEX IF NOT EXISTS idx_chauffeur_disponible ON chauffeur(disponible);

-- Véhicules
CREATE TABLE IF NOT EXISTS vehicule (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transporteur_id UUID NOT NULL REFERENCES transporteur(id),
    immatriculation VARCHAR(20) NOT NULL UNIQUE,
    marque          VARCHAR(100),
    modele          VARCHAR(100),
    capacite_kg     INTEGER,
    disponible      BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_vehicule_transporteur ON vehicule(transporteur_id);
CREATE INDEX IF NOT EXISTS idx_vehicule_immatriculation ON vehicule(immatriculation);
CREATE INDEX IF NOT EXISTS idx_vehicule_disponible ON vehicule(disponible);

-- Réservations flotte (chauffeur + véhicule pour une expédition)
CREATE TABLE IF NOT EXISTS reservation (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shipment_id           UUID NOT NULL,
    chauffeur_id          UUID NOT NULL REFERENCES chauffeur(id),
    vehicule_id           UUID NOT NULL REFERENCES vehicule(id),
    statut                VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (statut IN ('ACTIVE', 'RELEASED')),
    active_chauffeur_uuid UUID,  -- = chauffeur_id si ACTIVE, NULL si RELEASED (unicité portable H2+PG)
    active_vehicule_uuid  UUID,  -- = vehicule_id si ACTIVE, NULL si RELEASED
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    released_at           TIMESTAMP WITH TIME ZONE,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT ck_reservation_active_chauffeur CHECK (active_chauffeur_uuid IS NULL OR statut = 'ACTIVE'),
    CONSTRAINT ck_reservation_active_vehicule CHECK (active_vehicule_uuid IS NULL OR statut = 'ACTIVE')
);

-- Unicité : un chauffeur/vehicule ne peut être dans qu'une seule réservation ACTIVE
CREATE UNIQUE INDEX IF NOT EXISTS uq_reservation_active_chauffeur ON reservation(active_chauffeur_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_reservation_active_vehicule ON reservation(active_vehicule_uuid);

CREATE INDEX IF NOT EXISTS idx_reservation_shipment ON reservation(shipment_id);
CREATE INDEX IF NOT EXISTS idx_reservation_statut ON reservation(statut);
CREATE INDEX IF NOT EXISTS idx_reservation_chauffeur ON reservation(chauffeur_id);
CREATE INDEX IF NOT EXISTS idx_reservation_vehicule ON reservation(vehicule_id);

-- Flyway schema history (géré par Flyway automatiquement)
-- CREATE TABLE IF NOT EXISTS flyway_schema_history (...);


-- ============================================================
-- SCHÉMA SHIPMENT
-- ============================================================
CREATE SCHEMA IF NOT EXISTS shipment;
GRANT ALL ON SCHEMA shipment TO logitrack;

SET search_path TO shipment;

-- Demandes de transport
CREATE TABLE IF NOT EXISTS shipment_request (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    client_user_id      VARCHAR(255) NOT NULL,  -- Keycloak sub du client
    origin              VARCHAR(255) NOT NULL,
    destination         VARCHAR(255) NOT NULL,
    goods_description   VARCHAR(255) NOT NULL,
    weight_kg           INTEGER,
    status              VARCHAR(50) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACCEPTED', 'CANCELLED')),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_shipment_request_client ON shipment_request(client_user_id);
CREATE INDEX IF NOT EXISTS idx_shipment_request_status ON shipment_request(status);

-- Offres des transporteurs
CREATE TABLE IF NOT EXISTS offer (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    carrier_user_id             VARCHAR(255) NOT NULL,  -- Keycloak sub du transporteur
    request_id                  UUID NOT NULL REFERENCES shipment_request(id),
    price                       NUMERIC(12,2) NOT NULL CHECK (price > 0),
    estimated_delivery_days     INTEGER NOT NULL CHECK (estimated_delivery_days > 0),
    status                      VARCHAR(50) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED')),
    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_offer_request ON offer(request_id);
CREATE INDEX IF NOT EXISTS idx_offer_carrier ON offer(carrier_user_id);
CREATE INDEX IF NOT EXISTS idx_offer_status ON offer(status);

-- Expéditions (affectation chauffeur/véhicule)
CREATE TABLE IF NOT EXISTS shipment (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id          UUID NOT NULL UNIQUE REFERENCES shipment_request(id),
    accepted_offer_id   UUID NOT NULL UNIQUE REFERENCES offer(id),
    driver_user_id      VARCHAR(255) NOT NULL,  -- Keycloak sub du chauffeur
    vehicle_plate       VARCHAR(20) NOT NULL,
    status              VARCHAR(50) NOT NULL DEFAULT 'ASSIGNED' CHECK (status IN ('ASSIGNED', 'IN_TRANSIT', 'DELIVERED', 'CANCELLED')),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_shipment_request ON shipment(request_id);
CREATE INDEX IF NOT EXISTS idx_shipment_driver ON shipment(driver_user_id);
CREATE INDEX IF NOT EXISTS idx_shipment_status ON shipment(status);

-- Outbox événementiel (publication fiable RabbitMQ)
CREATE TABLE IF NOT EXISTS event_outbox (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id            UUID NOT NULL UNIQUE,
    event_type          VARCHAR(100) NOT NULL,
    schema_version      INTEGER NOT NULL DEFAULT 1,
    occurred_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    correlation_id      UUID NOT NULL,
    payload             TEXT NOT NULL,  -- JSON payload
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    published_at        TIMESTAMP WITH TIME ZONE,
    published           BOOLEAN NOT NULL DEFAULT false
);

CREATE INDEX IF NOT EXISTS idx_event_outbox_published ON event_outbox(published);
CREATE INDEX IF NOT EXISTS idx_event_outbox_correlation ON event_outbox(correlation_id);
CREATE INDEX IF NOT EXISTS idx_event_outbox_created ON event_outbox(created_at);

-- Flyway schema history (géré par Flyway automatiquement)

-- ============================================================
-- PERMISSIONS FINALES
-- ============================================================
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA identity_fleet TO logitrack;
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA identity_fleet TO logitrack;
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA shipment TO logitrack;
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA shipment TO logitrack;

-- Extensions utiles
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";