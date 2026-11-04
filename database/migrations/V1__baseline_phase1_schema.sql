-- V1: phase-1 baseline.
--
-- This migration intentionally reproduces the schema that existed before
-- Flyway was introduced. It is idempotent so it can safely run against a
-- database created by the old database/init.sql as well as a fresh database.
--
-- Later migrations evolve this baseline. Do not add new columns here.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS customers (
    id                 BIGSERIAL PRIMARY KEY,
    full_name          TEXT        NOT NULL,
    email              TEXT        NOT NULL,
    phone              TEXT        NOT NULL,
    address            TEXT        NOT NULL,
    city               TEXT        NOT NULL,
    embedding          vector(1024) NULL,
    is_seed_duplicate  BOOLEAN     NOT NULL DEFAULT false,
    original_id        BIGINT      NULL,
    created_at         TIMESTAMP   NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_customers_embedding_hnsw
    ON customers
    USING hnsw (embedding vector_cosine_ops);

CREATE INDEX IF NOT EXISTS idx_customers_original_id
    ON customers (original_id);

CREATE TABLE IF NOT EXISTS duplicate_pairs (
    id              BIGSERIAL PRIMARY KEY,
    customer_a_id   BIGINT      NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    customer_b_id   BIGINT      NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    similarity      FLOAT       NOT NULL CHECK (similarity >= 0.0 AND similarity <= 1.0),
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMP   NOT NULL DEFAULT now(),
    CONSTRAINT duplicate_pairs_different_customers CHECK (customer_a_id <> customer_b_id)
);

CREATE INDEX IF NOT EXISTS idx_duplicate_pairs_status
    ON duplicate_pairs (status);
