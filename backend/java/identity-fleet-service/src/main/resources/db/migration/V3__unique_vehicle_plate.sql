-- Prevent two carrier profiles from claiming the same registered plate.
-- Existing duplicate plates must be resolved before applying this migration.
CREATE UNIQUE INDEX IF NOT EXISTS uq_vehicule_immatriculation ON vehicule(immatriculation);
