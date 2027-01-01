-- LogiTrack - Shipment microservice
-- Migration V3 : outbox événementiel pour publication fiable (transactionnelle).
--
-- Principe : l'événement métier et sa ligne d'outbox sont écrits DANS LA MÊME
-- TRANSACTION que l'opération métier (création demande, acceptation offre, etc.).
-- Un publieur planifié lit les lignes non publiées, les envoie à RabbitMQ, et les
-- marque publiées. Aucune perte d'événement même en cas de crash entre les deux.
--
-- Portabilité H2 (local/test) et PostgreSQL (Supabase) :
--   - JSONB n'est pas supporté par H2 ; on utilise TEXT / CLOB.
--   - L'unicité sur event_id est maintenue via une contrainte UNIQUE simple.
--   - Les index partiels (WHERE ...) ne sont pas supportés par H2 ;
--     on utilise un index classique sur la colonne published.

SET search_path TO shipment;

CREATE TABLE IF NOT EXISTS event_outbox (
    id              UUID PRIMARY KEY,
    event_id        UUID         NOT NULL UNIQUE,     -- idempotence côté consommateur
    event_type      VARCHAR(100) NOT NULL,            -- ex: ShipmentRequestCreated
    schema_version  INT          NOT NULL,            -- version du payload
    occurred_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    correlation_id  UUID         NOT NULL,            -- id de la demande ou expédition
    payload         TEXT         NOT NULL,            -- payload JSON (TEXT portable H2+PostgreSQL)
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    published_at    TIMESTAMP WITH TIME ZONE,
    published       BOOLEAN      NOT NULL DEFAULT false
);

CREATE INDEX IF NOT EXISTS idx_event_outbox_published
    ON event_outbox(published);
CREATE INDEX IF NOT EXISTS idx_event_outbox_correlation
    ON event_outbox(correlation_id);
