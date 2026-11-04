-- V4: human review history for duplicate candidates.
--
-- Reviews are append-only. duplicate_pairs.status stores the current outcome;
-- the application updates it and inserts a review in the same transaction.
-- This migration intentionally does not add a trigger that mutates pair status.

CREATE TABLE IF NOT EXISTS duplicate_reviews (
    id                 BIGSERIAL PRIMARY KEY,
    duplicate_pair_id  BIGINT       NOT NULL
        REFERENCES duplicate_pairs (id) ON DELETE CASCADE,
    reviewer           VARCHAR(120) NOT NULL,
    decision           VARCHAR(20)  NOT NULL,
    comment            TEXT,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT duplicate_reviews_decision_check
        CHECK (decision IN ('CONFIRMED', 'REJECTED', 'SKIPPED'))
);

CREATE INDEX IF NOT EXISTS idx_duplicate_reviews_pair_created
    ON duplicate_reviews (duplicate_pair_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_duplicate_reviews_decision
    ON duplicate_reviews (decision);
