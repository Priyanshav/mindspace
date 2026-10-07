-- V1: Database extensions and one shared helper function.
--
-- Why: several later migrations depend on these being present. Keeping them in
-- the first migration means every environment (local, staging, prod) gets them
-- in exactly the same way, and nobody has to remember a manual setup step.

-- gen_random_uuid() for primary keys.
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- btree_gist lets us build the "no overlapping appointments" exclusion
-- constraint in V11. Without it, that constraint cannot be created.
CREATE EXTENSION IF NOT EXISTS btree_gist;


-- Keeps an updated_at column honest.
--
-- Why a trigger instead of letting the Java code set it: a trigger also catches
-- updates made by a migration, a psql session, or an admin script. If we relied
-- only on JPA, any write that bypassed JPA would silently leave a stale
-- timestamp. Five lines here removes a whole class of "why is this date wrong"
-- bugs later.
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;
