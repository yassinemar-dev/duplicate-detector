# QA measurements (mzn, 2026-12-15)

All values below were measured on this machine against the local `dupdb`
container (PostgreSQL 16 + pgvector) holding the synthetic dataset
(950 customers, 950 active `nomic-embed-text` embeddings). No value is estimated.

Measurement environment: macOS/arm64, Java 27 runtime running the Spring Boot jar,
local backend on port 8092 (`local` profile, no API key, PERSIST enabled for the
persist timing), DB reached through a local TCP proxy to the `dupdb` container.
Single-run wall-clock values, not statistical benchmarks.

## Timings

| Measurement | Value |
| --- | ---: |
| Candidate retrieval for one customer (`GET /api/duplicates/candidates/1`), average of 20 calls | **0.0347 s** (20 calls total 0.694 s) |
| Full DRY_RUN over all 950 customers (5 paged calls, `size=200`) | **16.363 s** total (3.470 / 3.570 / 3.647 / 3.303 / 2.372 s per page) |
| Full PERSIST over all 950 customers (5 paged calls, `size=200`) | **17.932 s** total (3.916 / 3.609 / 3.867 / 4.008 / 2.532 s per page) |
| Embedding generation per customer | **UNVERIFIED** — Ollama was not running during QA; generation is skipped/reused for existing vectors |

Notes:
- The detect endpoint is paged (`size` max 200), so a full scan is 5 calls.
  Per-page `qualifying` counts are local to each page and are **not** globally
  deduplicated across pages (dry-run pages: 27/17/23/28/95 = 190; the global
  canonical evaluation by the dry-run runner yields **95** pairs).
- PERSIST inserted 92 new pairs and found 98 already existing across the pages
  (3 pairs already existed from the e2e run; page 4 re-discovers pairs created by
  earlier pages because the endpoint deduplicates only within a run).

## Counts after the review phase

| Item | Count |
| --- | ---: |
| Customers | 950 |
| Seeded duplicates (`is_seed_duplicate`) | 150 |
| Active `nomic-embed-text` embeddings | 950 |
| Duplicate pairs persisted (during QA) | 95 |
| Pairs by status: PENDING | 92 |
| Pairs by status: REJECTED | 2 |
| Pairs by status: SKIPPED | 1 |
| Pairs by status: CONFIRMED | 0 (the confirmed pair was re-reviewed to REJECTED) |
| Review rows | 8 |

## Precision / recall / F1 from the existing dry-run reports

| Threshold | TP | FP | FN | Qualifying | Precision | Recall | F1 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0.76 | 95 | 0 | 55 | 95 | 1.0000 | 0.6333 | 0.7755 |
| 0.70 | 136 | 59 | 14 | 195 | 0.6974 | 0.9067 | 0.7884 |

Sources (values copied, not recomputed): `backend/target/duplicate-persistence-dry-run-076.md`
for 0.76 and `docs/duplicate-persistence-report.md` for 0.70. These are
synthetic-only, pair-level labelled-set metrics; not production evidence.

## Repository statistics

Measured at this QA point (before the final QA documentation commits):
`git rev-list --count HEAD` = **29** commits.

| Metric | Value |
| --- | ---: |
| Commits (`git rev-list --count HEAD`) | 29 |
| Java main files (classes/records/enums, top-level) | 153 |
| Java main lines | 10,537 |
| Java test files | 53 |
| Java test lines | 6,464 |
| TS/TSX files (frontend/src) | 9 |
| TS/TSX lines | 744 |
| Flyway migrations | 6 (V1–V6) |
| API endpoint mappings | 15 |
| Controllers | 8 |
| Test classes (backend) | 53 |
| `@Test` methods | 226 |
| `@ParameterizedTest` methods | 3 |
| DB-independent tests executed (Maven) | 209 passed, 0 failed, 0 skipped |

## Database tables (5 application tables)

Captured with `\d+` from the running `dupdb` database.

```text
================ customers
                                                                     Table "public.customers"
      Column       |           Type           | Collation | Nullable |                Default                | Storage  | Compression | Stats target | Description 
-------------------+--------------------------+-----------+----------+---------------------------------------+----------+-------------+--------------+-------------
 id                | bigint                   |           | not null | nextval('customers_id_seq'::regclass) | plain    |             |              | 
 full_name         | text                     |           | not null |                                       | extended |             |              | 
 email             | text                     |           |          |                                       | extended |             |              | 
 phone             | text                     |           |          |                                       | extended |             |              | 
 address           | text                     |           |          |                                       | extended |             |              | 
 city              | text                     |           |          |                                       | extended |             |              | 
 is_seed_duplicate | boolean                  |           | not null | false                                 | plain    |             |              | 
 original_id       | bigint                   |           |          |                                       | plain    |             |              | 
 created_at        | timestamp with time zone |           | not null | now()                                 | plain    |             |              | 
 updated_at        | timestamp with time zone |           | not null | now()                                 | plain    |             |              | 
Indexes:
    "customers_pkey" PRIMARY KEY, btree (id)
    "idx_customers_email_lower" btree (lower(email))
    "idx_customers_original_id" btree (original_id)
    "idx_customers_phone" btree (phone)
Check constraints:
    "customers_has_contact" CHECK (email IS NOT NULL OR phone IS NOT NULL)
    "customers_original_not_self" CHECK (original_id IS NULL OR original_id <> id)
    "customers_seed_has_original" CHECK (NOT is_seed_duplicate OR original_id IS NOT NULL)
Foreign-key constraints:
    "fk_customers_original" FOREIGN KEY (original_id) REFERENCES customers(id) ON DELETE SET NULL
Referenced by:
    TABLE "duplicate_pairs" CONSTRAINT "duplicate_pairs_customer_a_id_fkey" FOREIGN KEY (customer_a_id) REFERENCES customers(id) ON DELETE CASCADE
    TABLE "duplicate_pairs" CONSTRAINT "duplicate_pairs_customer_b_id_fkey" FOREIGN KEY (customer_b_id) REFERENCES customers(id) ON DELETE CASCADE
    TABLE "customers" CONSTRAINT "fk_customers_original" FOREIGN KEY (original_id) REFERENCES customers(id) ON DELETE SET NULL
    TABLE "record_embeddings" CONSTRAINT "record_embeddings_customer_id_fkey" FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
Triggers:
    trg_customers_updated_at BEFORE UPDATE ON customers FOR EACH ROW EXECUTE FUNCTION set_updated_at()
Access method: heap

================ products
                                                                  Table "public.products"
   Column    |           Type           | Collation | Nullable |               Default                | Storage  | Compression | Stats target | Description 
-------------+--------------------------+-----------+----------+--------------------------------------+----------+-------------+--------------+-------------
 id          | bigint                   |           | not null | nextval('products_id_seq'::regclass) | plain    |             |              | 
 sku         | character varying(64)    |           |          |                                      | extended |             |              | 
 name        | text                     |           | not null |                                      | extended |             |              | 
 description | text                     |           |          |                                      | extended |             |              | 
 brand       | character varying(120)   |           |          |                                      | extended |             |              | 
 category    | character varying(120)   |           |          |                                      | extended |             |              | 
 price       | numeric(12,2)            |           |          |                                      | main     |             |              | 
 currency    | character(3)             |           | not null | 'EUR'::bpchar                        | extended |             |              | 
 is_active   | boolean                  |           | not null | true                                 | plain    |             |              | 
 created_at  | timestamp with time zone |           | not null | now()                                | plain    |             |              | 
 updated_at  | timestamp with time zone |           | not null | now()                                | plain    |             |              | 
Indexes:
    "products_pkey" PRIMARY KEY, btree (id)
    "idx_products_category" btree (category)
    "idx_products_name_lower" btree (lower(name))
    "products_sku_unique" UNIQUE CONSTRAINT, btree (sku)
Check constraints:
    "products_currency_format" CHECK (currency ~ '^[A-Z]{3}$'::text)
    "products_price_non_negative" CHECK (price IS NULL OR price >= 0::numeric)
Referenced by:
    TABLE "duplicate_pairs" CONSTRAINT "fk_duplicate_pairs_product_a" FOREIGN KEY (product_a_id) REFERENCES products(id) ON DELETE CASCADE
    TABLE "duplicate_pairs" CONSTRAINT "fk_duplicate_pairs_product_b" FOREIGN KEY (product_b_id) REFERENCES products(id) ON DELETE CASCADE
    TABLE "record_embeddings" CONSTRAINT "record_embeddings_product_id_fkey" FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
Triggers:
    trg_products_updated_at BEFORE UPDATE ON products FOR EACH ROW EXECUTE FUNCTION set_updated_at()
Access method: heap

================ record_embeddings
                                                                                                           Table "public.record_embeddings"
     Column     |           Type           | Collation | Nullable |                    Default                    | Storage  | Compression | Stats target |                                        Description                                         
----------------+--------------------------+-----------+----------+-----------------------------------------------+----------+-------------+--------------+--------------------------------------------------------------------------------------------
 id             | bigint                   |           | not null | nextval('record_embeddings_id_seq'::regclass) | plain    |             |              | 
 customer_id    | bigint                   |           |          |                                               | plain    |             |              | 
 product_id     | bigint                   |           |          |                                               | plain    |             |              | 
 model          | character varying(100)   |           | not null | 'nomic-embed-text'::character varying         | extended |             |              | 
 dimensions     | smallint                 |           | not null | 768                                           | plain    |             |              | 
 content_hash   | character(64)            |           | not null |                                               | extended |             |              | SHA-256 of the canonicalised record content; used to avoid re-embedding unchanged content.
 entity_version | bigint                   |           | not null | 1                                             | plain    |             |              | 
 is_active      | boolean                  |           | not null | true                                          | plain    |             |              | 
 embedding      | vector(768)              |           | not null |                                               | external |             |              | 
 created_at     | timestamp with time zone |           | not null | now()                                         | plain    |             |              | 
Indexes:
    "record_embeddings_pkey" PRIMARY KEY, btree (id)
    "idx_record_embeddings_customer_id" btree (customer_id)
    "idx_record_embeddings_embedding_hnsw" hnsw (embedding vector_cosine_ops) WITH (m='16', ef_construction='64')
    "idx_record_embeddings_model" btree (model)
    "idx_record_embeddings_product_id" btree (product_id)
    "uq_record_embeddings_customer_active" UNIQUE, btree (customer_id, model) WHERE customer_id IS NOT NULL AND is_active
    "uq_record_embeddings_customer_version" UNIQUE, btree (customer_id, model, content_hash) WHERE customer_id IS NOT NULL
    "uq_record_embeddings_product_active" UNIQUE, btree (product_id, model) WHERE product_id IS NOT NULL AND is_active
    "uq_record_embeddings_product_version" UNIQUE, btree (product_id, model, content_hash) WHERE product_id IS NOT NULL
Check constraints:
    "record_embeddings_content_hash_check" CHECK (content_hash ~ '^[0-9a-f]{64}$'::text)
    "record_embeddings_dimensions_check" CHECK (dimensions > 0)
    "record_embeddings_entity_version_check" CHECK (entity_version > 0)
    "record_embeddings_one_owner" CHECK (num_nonnulls(customer_id, product_id) = 1)
Foreign-key constraints:
    "record_embeddings_customer_id_fkey" FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
    "record_embeddings_product_id_fkey" FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
Access method: heap

================ duplicate_pairs
                                                                   Table "public.duplicate_pairs"
    Column     |           Type           | Collation | Nullable |                   Default                   | Storage  | Compression | Stats target | Description 
---------------+--------------------------+-----------+----------+---------------------------------------------+----------+-------------+--------------+-------------
 id            | bigint                   |           | not null | nextval('duplicate_pairs_id_seq'::regclass) | plain    |             |              | 
 customer_a_id | bigint                   |           |          |                                             | plain    |             |              | 
 customer_b_id | bigint                   |           |          |                                             | plain    |             |              | 
 similarity    | double precision         |           | not null |                                             | plain    |             |              | 
 status        | character varying(20)    |           | not null | 'PENDING'::character varying                | extended |             |              | 
 created_at    | timestamp with time zone |           | not null | now()                                       | plain    |             |              | 
 product_a_id  | bigint                   |           |          |                                             | plain    |             |              | 
 product_b_id  | bigint                   |           |          |                                             | plain    |             |              | 
 updated_at    | timestamp with time zone |           | not null | now()                                       | plain    |             |              | 
Indexes:
    "duplicate_pairs_pkey" PRIMARY KEY, btree (id)
    "idx_duplicate_pairs_customer_a" btree (customer_a_id)
    "idx_duplicate_pairs_customer_b" btree (customer_b_id)
    "idx_duplicate_pairs_product_a" btree (product_a_id)
    "idx_duplicate_pairs_product_b" btree (product_b_id)
    "idx_duplicate_pairs_status" btree (status)
    "idx_duplicate_pairs_status_created_at" btree (status, created_at)
    "uq_duplicate_pairs_customer_pair" UNIQUE, btree (LEAST(customer_a_id, customer_b_id), GREATEST(customer_a_id, customer_b_id)) WHERE customer_a_id IS NOT NULL AND customer_b_id IS NOT NULL
    "uq_duplicate_pairs_product_pair" UNIQUE, btree (LEAST(product_a_id, product_b_id), GREATEST(product_a_id, product_b_id)) WHERE product_a_id IS NOT NULL AND product_b_id IS NOT NULL
Check constraints:
    "duplicate_pairs_different_customers" CHECK (customer_a_id <> customer_b_id)
    "duplicate_pairs_different_products" CHECK (product_a_id IS NULL OR product_b_id IS NULL OR product_a_id <> product_b_id)
    "duplicate_pairs_one_pair_type" CHECK (customer_a_id IS NOT NULL AND customer_b_id IS NOT NULL AND product_a_id IS NULL AND product_b_id IS NULL OR customer_a_id IS NULL AND customer_b_id IS NULL AND product_a_id IS NOT NULL AND product_b_id IS NOT NULL)
    "duplicate_pairs_similarity_check" CHECK (similarity >= 0.0::double precision AND similarity <= 1.0::double precision)
    "duplicate_pairs_status_check" CHECK (status::text = ANY (ARRAY['PENDING'::character varying, 'CONFIRMED'::character varying, 'REJECTED'::character varying, 'SKIPPED'::character varying]::text[]))
Foreign-key constraints:
    "duplicate_pairs_customer_a_id_fkey" FOREIGN KEY (customer_a_id) REFERENCES customers(id) ON DELETE CASCADE
    "duplicate_pairs_customer_b_id_fkey" FOREIGN KEY (customer_b_id) REFERENCES customers(id) ON DELETE CASCADE
    "fk_duplicate_pairs_product_a" FOREIGN KEY (product_a_id) REFERENCES products(id) ON DELETE CASCADE
    "fk_duplicate_pairs_product_b" FOREIGN KEY (product_b_id) REFERENCES products(id) ON DELETE CASCADE
Referenced by:
    TABLE "duplicate_reviews" CONSTRAINT "duplicate_reviews_duplicate_pair_id_fkey" FOREIGN KEY (duplicate_pair_id) REFERENCES duplicate_pairs(id) ON DELETE CASCADE
Triggers:
    trg_duplicate_pairs_updated_at BEFORE UPDATE ON duplicate_pairs FOR EACH ROW EXECUTE FUNCTION set_updated_at()
Access method: heap

================ duplicate_reviews
                                                                     Table "public.duplicate_reviews"
      Column       |           Type           | Collation | Nullable |                    Default                    | Storage  | Compression | Stats target | Description 
-------------------+--------------------------+-----------+----------+-----------------------------------------------+----------+-------------+--------------+-------------
 id                | bigint                   |           | not null | nextval('duplicate_reviews_id_seq'::regclass) | plain    |             |              | 
 duplicate_pair_id | bigint                   |           | not null |                                               | plain    |             |              | 
 reviewer          | character varying(120)   |           | not null |                                               | extended |             |              | 
 decision          | character varying(20)    |           | not null |                                               | extended |             |              | 
 comment           | text                     |           |          |                                               | extended |             |              | 
 created_at        | timestamp with time zone |           | not null | now()                                         | plain    |             |              | 
Indexes:
    "duplicate_reviews_pkey" PRIMARY KEY, btree (id)
    "idx_duplicate_reviews_decision" btree (decision)
    "idx_duplicate_reviews_pair_created" btree (duplicate_pair_id, created_at DESC)
Check constraints:
    "duplicate_reviews_decision_check" CHECK (decision::text = ANY (ARRAY['CONFIRMED'::character varying, 'REJECTED'::character varying, 'SKIPPED'::character varying]::text[]))
Foreign-key constraints:
    "duplicate_reviews_duplicate_pair_id_fkey" FOREIGN KEY (duplicate_pair_id) REFERENCES duplicate_pairs(id) ON DELETE CASCADE
Access method: heap

```

## Indexes (including HNSW)

```text
               indexname               |                                                                                                                   indexdef                                                                                                                   
---------------------------------------+----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
 customers_pkey                        | CREATE UNIQUE INDEX customers_pkey ON public.customers USING btree (id)
 idx_customers_email_lower             | CREATE INDEX idx_customers_email_lower ON public.customers USING btree (lower(email))
 idx_customers_original_id             | CREATE INDEX idx_customers_original_id ON public.customers USING btree (original_id)
 idx_customers_phone                   | CREATE INDEX idx_customers_phone ON public.customers USING btree (phone)
 duplicate_pairs_pkey                  | CREATE UNIQUE INDEX duplicate_pairs_pkey ON public.duplicate_pairs USING btree (id)
 idx_duplicate_pairs_customer_a        | CREATE INDEX idx_duplicate_pairs_customer_a ON public.duplicate_pairs USING btree (customer_a_id)
 idx_duplicate_pairs_customer_b        | CREATE INDEX idx_duplicate_pairs_customer_b ON public.duplicate_pairs USING btree (customer_b_id)
 idx_duplicate_pairs_product_a         | CREATE INDEX idx_duplicate_pairs_product_a ON public.duplicate_pairs USING btree (product_a_id)
 idx_duplicate_pairs_product_b         | CREATE INDEX idx_duplicate_pairs_product_b ON public.duplicate_pairs USING btree (product_b_id)
 idx_duplicate_pairs_status            | CREATE INDEX idx_duplicate_pairs_status ON public.duplicate_pairs USING btree (status)
 idx_duplicate_pairs_status_created_at | CREATE INDEX idx_duplicate_pairs_status_created_at ON public.duplicate_pairs USING btree (status, created_at)
 uq_duplicate_pairs_customer_pair      | CREATE UNIQUE INDEX uq_duplicate_pairs_customer_pair ON public.duplicate_pairs USING btree (LEAST(customer_a_id, customer_b_id), GREATEST(customer_a_id, customer_b_id)) WHERE ((customer_a_id IS NOT NULL) AND (customer_b_id IS NOT NULL))
 uq_duplicate_pairs_product_pair       | CREATE UNIQUE INDEX uq_duplicate_pairs_product_pair ON public.duplicate_pairs USING btree (LEAST(product_a_id, product_b_id), GREATEST(product_a_id, product_b_id)) WHERE ((product_a_id IS NOT NULL) AND (product_b_id IS NOT NULL))
 duplicate_reviews_pkey                | CREATE UNIQUE INDEX duplicate_reviews_pkey ON public.duplicate_reviews USING btree (id)
 idx_duplicate_reviews_decision        | CREATE INDEX idx_duplicate_reviews_decision ON public.duplicate_reviews USING btree (decision)
 idx_duplicate_reviews_pair_created    | CREATE INDEX idx_duplicate_reviews_pair_created ON public.duplicate_reviews USING btree (duplicate_pair_id, created_at DESC)
 idx_products_category                 | CREATE INDEX idx_products_category ON public.products USING btree (category)
 idx_products_name_lower               | CREATE INDEX idx_products_name_lower ON public.products USING btree (lower(name))
 products_pkey                         | CREATE UNIQUE INDEX products_pkey ON public.products USING btree (id)
 products_sku_unique                   | CREATE UNIQUE INDEX products_sku_unique ON public.products USING btree (sku)
 idx_record_embeddings_customer_id     | CREATE INDEX idx_record_embeddings_customer_id ON public.record_embeddings USING btree (customer_id)
 idx_record_embeddings_embedding_hnsw  | CREATE INDEX idx_record_embeddings_embedding_hnsw ON public.record_embeddings USING hnsw (embedding vector_cosine_ops) WITH (m='16', ef_construction='64')
 idx_record_embeddings_model           | CREATE INDEX idx_record_embeddings_model ON public.record_embeddings USING btree (model)
 idx_record_embeddings_product_id      | CREATE INDEX idx_record_embeddings_product_id ON public.record_embeddings USING btree (product_id)
 record_embeddings_pkey                | CREATE UNIQUE INDEX record_embeddings_pkey ON public.record_embeddings USING btree (id)
 uq_record_embeddings_customer_active  | CREATE UNIQUE INDEX uq_record_embeddings_customer_active ON public.record_embeddings USING btree (customer_id, model) WHERE ((customer_id IS NOT NULL) AND is_active)
 uq_record_embeddings_customer_version | CREATE UNIQUE INDEX uq_record_embeddings_customer_version ON public.record_embeddings USING btree (customer_id, model, content_hash) WHERE (customer_id IS NOT NULL)
 uq_record_embeddings_product_active   | CREATE UNIQUE INDEX uq_record_embeddings_product_active ON public.record_embeddings USING btree (product_id, model) WHERE ((product_id IS NOT NULL) AND is_active)
 uq_record_embeddings_product_version  | CREATE UNIQUE INDEX uq_record_embeddings_product_version ON public.record_embeddings USING btree (product_id, model, content_hash) WHERE (product_id IS NOT NULL)
(29 rows)

```

HNSW index: `idx_record_embeddings_embedding_hnsw` on
`record_embeddings.embedding` using `hnsw (embedding vector_cosine_ops)`
with `m=16`, `ef_construction=64`.

## Key constraints (from the schema output above)

- `duplicate_pairs_status_check`: status in `PENDING`, `CONFIRMED`, `REJECTED`, `SKIPPED`.
- `duplicate_pairs_one_pair_type`: exactly one pair type (customer or product).
- `uq_duplicate_pairs_customer_pair`: unique on
  `(LEAST(customer_a_id, customer_b_id), GREATEST(customer_a_id, customer_b_id))`
  for customer pairs (A-B and B-A cannot coexist).
- `duplicate_pairs_different_customers` / `duplicate_pairs_different_products`: no self-pairs.
- `duplicate_pairs_similarity_check`: similarity in `[0, 1]`.
- `duplicate_reviews_decision_check`: decision in `CONFIRMED`, `REJECTED`, `SKIPPED`.
- FK `duplicate_reviews.duplicate_pair_id` -> `duplicate_pairs.id` ON DELETE CASCADE.
- `uq_record_embeddings_customer_active`: one active embedding per customer/model.
