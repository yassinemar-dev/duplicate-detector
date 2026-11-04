-- V3: harden customers and evolve duplicate_pairs for products, reviews and
-- canonical (A,B) ordering.
--
-- No customer rows are deleted. Existing duplicate_pairs rows are preserved
-- except for exact A-B / B-A duplicates, where the earliest row is kept.

-- ---------------------------------------------------------------------------
-- customers
-- ---------------------------------------------------------------------------

-- Contact fields are optional in real imports; at least one contact channel is
-- required. The generated dataset still provides every field.
ALTER TABLE customers
    ALTER COLUMN email DROP NOT NULL,
    ALTER COLUMN phone DROP NOT NULL,
    ALTER COLUMN address DROP NOT NULL,
    ALTER COLUMN city DROP NOT NULL;

ALTER TABLE customers
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ;

-- The phase-1 table used TIMESTAMP without time zone. Docker Postgres runs in
-- UTC, so interpreting existing values as UTC is safe for this project.
DO $do$
BEGIN
    IF EXISTS (
        SELECT 1
          FROM information_schema.columns
         WHERE table_schema = 'public'
           AND table_name = 'customers'
           AND column_name = 'created_at'
           AND data_type = 'timestamp without time zone'
    ) THEN
        ALTER TABLE customers
            ALTER COLUMN created_at TYPE TIMESTAMPTZ
            USING created_at AT TIME ZONE 'UTC';
    END IF;
END;
$do$;

UPDATE customers
   SET updated_at = created_at
 WHERE updated_at IS NULL;

ALTER TABLE customers
    ALTER COLUMN updated_at SET DEFAULT now(),
    ALTER COLUMN updated_at SET NOT NULL;

DO $do$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_customers_original'
    ) THEN
        ALTER TABLE customers
            ADD CONSTRAINT fk_customers_original
            FOREIGN KEY (original_id) REFERENCES customers (id)
            ON DELETE SET NULL;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'customers_original_not_self'
    ) THEN
        ALTER TABLE customers
            ADD CONSTRAINT customers_original_not_self
            CHECK (original_id IS NULL OR original_id <> id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'customers_seed_has_original'
    ) THEN
        ALTER TABLE customers
            ADD CONSTRAINT customers_seed_has_original
            CHECK (NOT is_seed_duplicate OR original_id IS NOT NULL);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'customers_has_contact'
    ) THEN
        ALTER TABLE customers
            ADD CONSTRAINT customers_has_contact
            CHECK (email IS NOT NULL OR phone IS NOT NULL);
    END IF;
END;
$do$;

CREATE INDEX IF NOT EXISTS idx_customers_email_lower
    ON customers (lower(email));

CREATE INDEX IF NOT EXISTS idx_customers_phone
    ON customers (phone);

DROP TRIGGER IF EXISTS trg_customers_updated_at ON customers;
CREATE TRIGGER trg_customers_updated_at
    BEFORE UPDATE ON customers
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- duplicate_pairs
-- ---------------------------------------------------------------------------

ALTER TABLE duplicate_pairs
    ALTER COLUMN customer_a_id DROP NOT NULL,
    ALTER COLUMN customer_b_id DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS product_a_id BIGINT,
    ADD COLUMN IF NOT EXISTS product_b_id BIGINT,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ;

DO $do$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_duplicate_pairs_product_a'
    ) THEN
        ALTER TABLE duplicate_pairs
            ADD CONSTRAINT fk_duplicate_pairs_product_a
            FOREIGN KEY (product_a_id) REFERENCES products (id)
            ON DELETE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_duplicate_pairs_product_b'
    ) THEN
        ALTER TABLE duplicate_pairs
            ADD CONSTRAINT fk_duplicate_pairs_product_b
            FOREIGN KEY (product_b_id) REFERENCES products (id)
            ON DELETE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'duplicate_pairs_one_pair_type'
    ) THEN
        ALTER TABLE duplicate_pairs
            ADD CONSTRAINT duplicate_pairs_one_pair_type
            CHECK (
                (
                    customer_a_id IS NOT NULL
                    AND customer_b_id IS NOT NULL
                    AND product_a_id IS NULL
                    AND product_b_id IS NULL
                )
                OR
                (
                    customer_a_id IS NULL
                    AND customer_b_id IS NULL
                    AND product_a_id IS NOT NULL
                    AND product_b_id IS NOT NULL
                )
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'duplicate_pairs_different_products'
    ) THEN
        ALTER TABLE duplicate_pairs
            ADD CONSTRAINT duplicate_pairs_different_products
            CHECK (
                product_a_id IS NULL
                OR product_b_id IS NULL
                OR product_a_id <> product_b_id
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'duplicate_pairs_status_check'
    ) THEN
        ALTER TABLE duplicate_pairs
            ADD CONSTRAINT duplicate_pairs_status_check
            CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED', 'SKIPPED'));
    END IF;
END;
$do$;

DO $do$
BEGIN
    IF EXISTS (
        SELECT 1
          FROM information_schema.columns
         WHERE table_schema = 'public'
           AND table_name = 'duplicate_pairs'
           AND column_name = 'created_at'
           AND data_type = 'timestamp without time zone'
    ) THEN
        ALTER TABLE duplicate_pairs
            ALTER COLUMN created_at TYPE TIMESTAMPTZ
            USING created_at AT TIME ZONE 'UTC';
    END IF;
END;
$do$;

UPDATE duplicate_pairs
   SET updated_at = created_at
 WHERE updated_at IS NULL;

ALTER TABLE duplicate_pairs
    ALTER COLUMN updated_at SET DEFAULT now(),
    ALTER COLUMN updated_at SET NOT NULL;

-- Keep the earliest row when the same logical pair was inserted as A-B and
-- B-A. Existing customer data is untouched.
WITH ranked AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY
                   LEAST(customer_a_id, customer_b_id),
                   GREATEST(customer_a_id, customer_b_id)
               ORDER BY id
           ) AS rn
      FROM duplicate_pairs
     WHERE customer_a_id IS NOT NULL
       AND customer_b_id IS NOT NULL
)
DELETE FROM duplicate_pairs dp
USING ranked r
WHERE dp.id = r.id
  AND r.rn > 1;

WITH ranked AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY
                   LEAST(product_a_id, product_b_id),
                   GREATEST(product_a_id, product_b_id)
               ORDER BY id
           ) AS rn
      FROM duplicate_pairs
     WHERE product_a_id IS NOT NULL
       AND product_b_id IS NOT NULL
)
DELETE FROM duplicate_pairs dp
USING ranked r
WHERE dp.id = r.id
  AND r.rn > 1;

-- Enforce canonical pair uniqueness. LEAST/GREATEST make (A,B) and (B,A) the
-- same logical key.
CREATE UNIQUE INDEX IF NOT EXISTS uq_duplicate_pairs_customer_pair
    ON duplicate_pairs (
        LEAST(customer_a_id, customer_b_id),
        GREATEST(customer_a_id, customer_b_id)
    )
    WHERE customer_a_id IS NOT NULL
      AND customer_b_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_duplicate_pairs_product_pair
    ON duplicate_pairs (
        LEAST(product_a_id, product_b_id),
        GREATEST(product_a_id, product_b_id)
    )
    WHERE product_a_id IS NOT NULL
      AND product_b_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_duplicate_pairs_customer_a
    ON duplicate_pairs (customer_a_id);

CREATE INDEX IF NOT EXISTS idx_duplicate_pairs_customer_b
    ON duplicate_pairs (customer_b_id);

CREATE INDEX IF NOT EXISTS idx_duplicate_pairs_product_a
    ON duplicate_pairs (product_a_id);

CREATE INDEX IF NOT EXISTS idx_duplicate_pairs_product_b
    ON duplicate_pairs (product_b_id);

CREATE INDEX IF NOT EXISTS idx_duplicate_pairs_status_created_at
    ON duplicate_pairs (status, created_at);

DROP TRIGGER IF EXISTS trg_duplicate_pairs_updated_at ON duplicate_pairs;
CREATE TRIGGER trg_duplicate_pairs_updated_at
    BEFORE UPDATE ON duplicate_pairs
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();
