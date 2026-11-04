-- V5: retire the phase-1 per-customer embedding column.
--
-- V2 copied every non-null customers.embedding value into record_embeddings,
-- so no embedding data is lost here. Keeping both columns would create two
-- sources of truth and allow duplicate vectors for the same record version.

DROP INDEX IF EXISTS idx_customers_embedding_hnsw;

ALTER TABLE customers
    DROP COLUMN IF EXISTS embedding;
