-- LogiTrack - Shipment microservice
-- Migration V2 : référence l'offre acceptée + au plus une expédition par demande
--
-- 1) La table shipment référence l'offre acceptée (accepted_offer_id) :
--    une expédition est toujours issue d'une offre précise.
-- 2) Une demande ne peut engendrer qu'une seule expédition (contrainte
--    d'unicité sur request_id) : dernier garant contre la double affectation.

SET search_path TO shipment;

ALTER TABLE shipment
    ADD COLUMN IF NOT EXISTS accepted_offer_id UUID;

ALTER TABLE shipment
    ADD CONSTRAINT uq_shipment_accepted_offer
    UNIQUE (accepted_offer_id);

ALTER TABLE shipment
    ADD CONSTRAINT uq_shipment_request
    UNIQUE (request_id);
