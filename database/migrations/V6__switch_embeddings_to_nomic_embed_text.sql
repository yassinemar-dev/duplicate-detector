-- V6: temporarily switch the canonical embedding model to nomic-embed-text.
--
-- The locally installed Ollama model is nomic-embed-text, which returns
-- 768-dimensional vectors. record_embeddings is empty at the time this
-- migration is introduced, so no vector backfill is required.
--
-- V1-V5 are immutable. The HNSW index is dimension-specific, so it is dropped
-- and rebuilt around the column type change.
--
-- bge-m3 (1024 dimensions) remains the long-term target. Switching back
-- requires a future migration that changes the column to vector(1024) and
-- rebuilds the index, after re-embedding.

DO $do$
DECLARE
    current_type TEXT;
BEGIN
    SELECT format_type(a.atttypid, a.atttypmod)
      INTO current_type
      FROM pg_attribute a
     WHERE a.attrelid = 'record_embeddings'::regclass
       AND a.attname = 'embedding'
       AND NOT a.attisdropped;

    -- Idempotent adoption: nothing to do if the column is already 768-d.
    IF current_type = 'vector(768)' THEN
        RETURN;
    END IF;

    IF current_type IS DISTINCT FROM 'vector(1024)' THEN
        RAISE EXCEPTION
            'record_embeddings.embedding is %, expected vector(1024) before V6',
            current_type;
    END IF;

    -- Refuse to change dimensions under existing vectors: mixing dimensions
    -- would silently corrupt semantic search. Re-embed explicitly instead.
    IF EXISTS (SELECT 1 FROM record_embeddings) THEN
        RAISE EXCEPTION
            'record_embeddings contains % row(s); refusing to change vector dimensions before re-embedding',
            (SELECT COUNT(*) FROM record_embeddings);
    END IF;

    DROP INDEX IF EXISTS idx_record_embeddings_embedding_hnsw;

    ALTER TABLE record_embeddings
        ALTER COLUMN embedding TYPE vector(768) USING embedding::vector(768);
END;
$do$;

-- Keep schema defaults aligned with the active model. These defaults only
-- apply to future inserts; the application writes model/dimensions explicitly.
ALTER TABLE record_embeddings
    ALTER COLUMN model SET DEFAULT 'nomic-embed-text';

ALTER TABLE record_embeddings
    ALTER COLUMN dimensions SET DEFAULT 768;

CREATE INDEX IF NOT EXISTS idx_record_embeddings_embedding_hnsw
    ON record_embeddings
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);
