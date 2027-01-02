ALTER TABLE shipment.shipment_request
    ADD COLUMN IF NOT EXISTS origin_latitude DOUBLE PRECISION;

ALTER TABLE shipment.shipment_request
    ADD COLUMN IF NOT EXISTS origin_longitude DOUBLE PRECISION;

ALTER TABLE shipment.shipment_request
    ADD COLUMN IF NOT EXISTS destination_latitude DOUBLE PRECISION;

ALTER TABLE shipment.shipment_request
    ADD COLUMN IF NOT EXISTS destination_longitude DOUBLE PRECISION;
