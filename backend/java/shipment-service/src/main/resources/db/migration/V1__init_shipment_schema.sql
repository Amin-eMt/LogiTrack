-- LogiTrack - Shipment microservice
-- Schéma dédié : shipment
-- Migration V1 : création du schéma et des tables

CREATE SCHEMA IF NOT EXISTS shipment;

SET search_path TO shipment;

-- Table des demandes d'expédition
CREATE TABLE IF NOT EXISTS shipment_request (
    id              UUID PRIMARY KEY,
    client_user_id  VARCHAR(255) NOT NULL,
    origin          VARCHAR(255) NOT NULL,
    destination     VARCHAR(255) NOT NULL,
    goods_description VARCHAR(255) NOT NULL,
    weight_kg       INTEGER,
    status          VARCHAR(50) NOT NULL DEFAULT 'OPEN',  -- OPEN, ACCEPTED, CANCELLED
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Table des offres des transporteurs
CREATE TABLE IF NOT EXISTS offer (
    id                 UUID PRIMARY KEY,
    carrier_user_id    VARCHAR(255) NOT NULL,
    request_id         UUID NOT NULL REFERENCES shipment_request(id),
    price              NUMERIC(12,2) NOT NULL,
    estimated_delivery_days INTEGER NOT NULL,
    status             VARCHAR(50) NOT NULL DEFAULT 'PENDING',  -- PENDING, ACCEPTED, REJECTED
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Table des expéditions (affectation chauffeur / véhicule)
CREATE TABLE IF NOT EXISTS shipment (
    id              UUID PRIMARY KEY,
    request_id      UUID NOT NULL REFERENCES shipment_request(id),
    driver_user_id  VARCHAR(255) NOT NULL,
    vehicle_plate   VARCHAR(20) NOT NULL,
    status          VARCHAR(50) NOT NULL DEFAULT 'ASSIGNED',  -- ASSIGNED, IN_TRANSIT, DELIVERED, CANCELLED
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Index utiles
CREATE INDEX IF NOT EXISTS idx_shipment_request_client ON shipment_request(client_user_id);
CREATE INDEX IF NOT EXISTS idx_shipment_request_status ON shipment_request(status);
CREATE INDEX IF NOT EXISTS idx_offer_request ON offer(request_id);
CREATE INDEX IF NOT EXISTS idx_offer_carrier ON offer(carrier_user_id);
CREATE INDEX IF NOT EXISTS idx_shipment_request_id ON shipment(request_id);
CREATE INDEX IF NOT EXISTS idx_shipment_driver ON shipment(driver_user_id);
