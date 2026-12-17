-- LogiTrack - Identity & Fleet microservice
-- Migration V2 : réservation de ressources flotte (chauffeur + véhicule)
--
-- Objectif : réserver un chauffeur ET un véhicule pour une expédition, en
-- garantissant qu'une ressource ne peut être réservée qu'une seule fois de
-- façon active (prévention du double affectation).
--
-- Portabilité H2 (local/test) et PostgreSQL (Supabase) : les index partiels
-- (WHERE statut = 'ACTIVE') ne sont pas supportés par H2. On utilise donc des
-- colonnes d'appoint nulles :
--   active_chauffeur_uuid = chauffeur_id tant que la réservation est ACTIVE,
--                            NULL dès qu'elle est RELEASED.
-- Un index UNIQUE simple sur ces colonnes (H2 et PostgreSQL considèrent les
-- NULL comme distincts) interdit deux réservations ACTIVE sur la même
-- ressource, tout en conservant l'historique des réservations RELEASED.

SET search_path TO identity_fleet;

CREATE TABLE IF NOT EXISTS reservation (
    id                    UUID PRIMARY KEY,
    shipment_id           UUID         NOT NULL,
    chauffeur_id          UUID         NOT NULL REFERENCES chauffeur(id),
    vehicule_id           UUID         NOT NULL REFERENCES vehicule(id),
    statut                VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',   -- ACTIVE, RELEASED
    active_chauffeur_uuid UUID,
    active_vehicule_uuid  UUID,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    released_at           TIMESTAMP WITH TIME ZONE,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Au plus une réservation ACTIVE par chauffeur et par véhicule.
CREATE UNIQUE INDEX IF NOT EXISTS uq_reservation_active_chauffeur
    ON reservation(active_chauffeur_uuid);
CREATE UNIQUE INDEX IF NOT EXISTS uq_reservation_active_vehicule
    ON reservation(active_vehicule_uuid);

CREATE INDEX IF NOT EXISTS idx_reservation_shipment ON reservation(shipment_id);
CREATE INDEX IF NOT EXISTS idx_reservation_statut ON reservation(statut);
