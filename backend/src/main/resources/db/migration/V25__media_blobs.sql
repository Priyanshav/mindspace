-- V25: Persistent media blob storage in PostgreSQL for zero-cost deployments
-- without an external S3/R2 bucket (used in staging/showcase mode when no
-- S3 credentials are supplied so uploads survive container restarts).

CREATE TABLE media_blobs (
  storage_key varchar(500) PRIMARY KEY,
  mime_type   varchar(120) NOT NULL,
  data        bytea NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now()
);
