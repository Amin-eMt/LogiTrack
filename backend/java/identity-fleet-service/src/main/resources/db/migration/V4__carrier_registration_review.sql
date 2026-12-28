CREATE TABLE IF NOT EXISTS identity_fleet.carrier_registration_review (
    id UUID PRIMARY KEY,
    keycloak_sub VARCHAR(255) NOT NULL UNIQUE REFERENCES identity_fleet.utilisateur(keycloak_sub),
    email VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL,
    document_type VARCHAR(64),
    document_ciphertext BYTEA,
    document_nonce BYTEA,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    reviewed_by VARCHAR(255)
);
CREATE INDEX IF NOT EXISTS idx_carrier_review_status ON identity_fleet.carrier_registration_review(status, created_at);
