-- V2: add products, the canonical embedding store and the shared updated_at
-- trigger function.
--
-- customers.embedding is still present at this point. Its non-null values are
-- copied into record_embeddings before V5 removes the legacy column.

CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$;

CREATE TABLE IF NOT EXISTS products (
    id          BIGSERIAL PRIMARY KEY,
    sku         VARCHAR(64),
    name        TEXT         NOT NULL,
    description TEXT,
    brand       VARCHAR(120),
    category    VARCHAR(120),
    price       NUMERIC(12, 2),
    currency    CHAR(3)      NOT NULL DEFAULT 'EUR',
    is_active   BOOLEAN      NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT products_sku_unique UNIQUE (sku),
    CONSTRAINT products_price_non_negative CHECK (price IS NULL OR price >= 0),
    CONSTRAINT products_currency_format CHECK (currency ~ '^[A-Z]{3}$')
);

CREATE INDEX IF NOT EXISTS idx_products_name_lower
    ON products (lower(name));

CREATE INDEX IF NOT EXISTS idx_products_category
    ON products (category);

DROP TRIGGER IF EXISTS trg_products_updated_at ON products;
CREATE TRIGGER trg_products_updated_at
    BEFORE UPDATE ON products
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE IF NOT EXISTS record_embeddings (
    id              BIGSERIAL PRIMARY KEY,
    customer_id     BIGINT       REFERENCES customers (id) ON DELETE CASCADE,
    product_id      BIGINT       REFERENCES products (id) ON DELETE CASCADE,
    model           VARCHAR(100) NOT NULL DEFAULT 'bge-m3',
    dimensions      SMALLINT     NOT NULL DEFAULT 1024 CHECK (dimensions > 0),
    content_hash    CHAR(64)     NOT NULL CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    entity_version  BIGINT       NOT NULL DEFAULT 1 CHECK (entity_version > 0),
    is_active       BOOLEAN      NOT NULL DEFAULT true,
    embedding       vector(1024) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT record_embeddings_one_owner
        CHECK (num_nonnulls(customer_id, product_id) = 1)
);

COMMENT ON TABLE record_embeddings IS
    'Canonical embedding store. One row per record content version and model.';

COMMENT ON COLUMN record_embeddings.content_hash IS
    'SHA-256 of the canonicalised record content; used to avoid re-embedding unchanged content.';

-- One stored vector per (record, model, content version). The partial indexes
-- avoid PostgreSQL treating the unused owner column (NULL) as a duplicate.
CREATE UNIQUE INDEX IF NOT EXISTS uq_record_embeddings_customer_version
    ON record_embeddings (customer_id, model, content_hash)
    WHERE customer_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_record_embeddings_product_version
    ON record_embeddings (product_id, model, content_hash)
    WHERE product_id IS NOT NULL;

-- At most one active vector per record and model. Older versions remain in the
-- table for audit/re-embedding history but must be marked inactive.
CREATE UNIQUE INDEX IF NOT EXISTS uq_record_embeddings_customer_active
    ON record_embeddings (customer_id, model)
    WHERE customer_id IS NOT NULL AND is_active;

CREATE UNIQUE INDEX IF NOT EXISTS uq_record_embeddings_product_active
    ON record_embeddings (product_id, model)
    WHERE product_id IS NOT NULL AND is_active;

CREATE INDEX IF NOT EXISTS idx_record_embeddings_customer_id
    ON record_embeddings (customer_id);

CREATE INDEX IF NOT EXISTS idx_record_embeddings_product_id
    ON record_embeddings (product_id);

CREATE INDEX IF NOT EXISTS idx_record_embeddings_model
    ON record_embeddings (model);

-- Copy pre-Flyway customer embeddings, if any exist. The dimension guard fails
-- loudly instead of silently truncating or coercing an incompatible vector.
DO $do$
DECLARE
    actual_type TEXT;
BEGIN
    SELECT format_type(a.atttypid, a.atttypmod)
      INTO actual_type
      FROM pg_attribute a
     WHERE a.attrelid = 'customers'::regclass
       AND a.attname = 'embedding'
       AND NOT a.attisdropped;

    IF actual_type IS NULL THEN
        RETURN;
    END IF;

    IF actual_type <> 'vector(1024)'
       AND EXISTS (SELECT 1 FROM customers WHERE embedding IS NOT NULL) THEN
        RAISE EXCEPTION
            'customers.embedding is %, expected vector(1024); re-embedding is required before migrating',
            actual_type;
    END IF;

    EXECUTE $sql$
        INSERT INTO record_embeddings
            (customer_id, model, dimensions, content_hash, entity_version,
             is_active, embedding, created_at)
        SELECT
            c.id,
            'bge-m3',
            1024,
            encode(sha256(convert_to(
                concat_ws('|',
                    lower(trim(c.full_name)),
                    lower(trim(c.email)),
                    regexp_replace(c.phone, '\s', '', 'g'),
                    lower(trim(c.address)),
                    lower(trim(c.city))
                ), 'UTF8')), 'hex'),
            1,
            true,
            c.embedding,
            COALESCE(c.created_at::timestamptz, now())
        FROM customers c
        WHERE c.embedding IS NOT NULL
        ON CONFLICT DO NOTHING
    $sql$;
END;
$do$;

-- HNSW parameters: m=16 / ef_construction=64 are pgvector defaults and a good
-- baseline for ~1k-1M records. ef_search is a runtime setting, not an index
-- property (see database/README.md).
CREATE INDEX IF NOT EXISTS idx_record_embeddings_embedding_hnsw
    ON record_embeddings
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);
