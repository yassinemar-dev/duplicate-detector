# Database

PostgreSQL 16 + [pgvector](https://github.com/pgvector/pgvector), managed by
**Flyway versioned migrations**.

## Files

| File | Purpose |
| --- | --- |
| `init.sql` | **Bootstrap only.** Creates the `vector` extension. Mounted into the Postgres entrypoint and executed once when the data directory is created. |
| `migrations/` | Single source of truth for tables, columns, constraints, indexes and triggers. |
| `README.md` | This document. |

`init.sql` no longer creates tables. Do not add schema DDL there: every schema
change must be a new migration.

## Migration strategy

- Flyway location: `database/migrations`.
- Naming: `V<number>__<snake_case_description>.sql` (applied once, immutable).
- `FLYWAY_BASELINE_ON_MIGRATE=true` and `FLYWAY_BASELINE_VERSION=0`: a
  database created by the old `init.sql` is baselined at version `0`, then V1
  runs idempotently (`CREATE TABLE IF NOT EXISTS`) and V2+ evolve it.
- A fresh database also starts at V1. There is exactly one set of
  `CREATE TABLE` statements: the migrations.
- The `vector` extension is provisioned in `init.sql` because it requires
  superuser rights before Flyway connects; V1 repeats it with
  `IF NOT EXISTS` so migrations are self-contained for non-Docker databases.

Apply or inspect migrations with Docker Compose:

```bash
docker compose up -d db
docker compose run --rm flyway migrate
docker compose run --rm flyway info
```

Or use the wrapper:

```bash
./scripts/migrate.sh
```

Flyway tracks applied versions in `flyway_schema_history`. Never edit a
migration that has already been applied; add a new version instead.

## Schema diagram

```mermaid
erDiagram
    CUSTOMERS ||--o{ RECORD_EMBEDDINGS : "customer_id"
    PRODUCTS ||--o{ RECORD_EMBEDDINGS : "product_id"
    CUSTOMERS ||--o{ DUPLICATE_PAIRS : "customer_a_id / customer_b_id"
    PRODUCTS ||--o{ DUPLICATE_PAIRS : "product_a_id / product_b_id"
    DUPLICATE_PAIRS ||--o{ DUPLICATE_REVIEWS : "duplicate_pair_id"
    CUSTOMERS ||--o{ CUSTOMERS : "original_id"
```

## Tables

### `customers`

Final shape after V5 (the phase-1 `embedding` column was migrated to
`record_embeddings` and then retired).

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `BIGSERIAL` | Primary key |
| `full_name` | `TEXT` | Not null |
| `email` | `TEXT` | Nullable; at least one of email/phone required |
| `phone` | `TEXT` | Nullable |
| `address` | `TEXT` | Nullable |
| `city` | `TEXT` | Nullable |
| `is_seed_duplicate` | `BOOLEAN` | Ground truth flag, default `false` |
| `original_id` | `BIGINT` | FK to `customers.id`, `ON DELETE SET NULL` |
| `created_at` | `TIMESTAMPTZ` | Default `now()` |
| `updated_at` | `TIMESTAMPTZ` | Maintained by trigger |

Constraints:

- `customers_has_contact`: `email IS NOT NULL OR phone IS NOT NULL`.
- `customers_original_not_self`: `original_id <> id` when set.
- `customers_seed_has_original`: a seed duplicate must have `original_id`.

Indexes: `idx_customers_original_id`, `idx_customers_email_lower`,
`idx_customers_phone`.

### `products` (future extension, currently empty)

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `BIGSERIAL` | Primary key |
| `sku` | `VARCHAR(64)` | Unique when present |
| `name` | `TEXT` | Not null |
| `description` | `TEXT` | Optional |
| `brand` | `VARCHAR(120)` | Optional |
| `category` | `VARCHAR(120)` | Optional |
| `price` | `NUMERIC(12,2)` | Non-negative when present |
| `currency` | `CHAR(3)` | ISO-4217-looking uppercase code, default `EUR` |
| `is_active` | `BOOLEAN` | Default `true` |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `updated_at` maintained by trigger |

### `record_embeddings`

Canonical embedding store for customers and products. One row per
`(record, model, content_hash)`.

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `BIGSERIAL` | Primary key |
| `customer_id` | `BIGINT` | FK `customers.id`, cascade delete |
| `product_id` | `BIGINT` | FK `products.id`, cascade delete |
| `model` | `VARCHAR(100)` | Default `nomic-embed-text` (temporary) |
| `dimensions` | `SMALLINT` | Default `768`, must be positive |
| `content_hash` | `CHAR(64)` | SHA-256 hex of canonical content |
| `entity_version` | `BIGINT` | Source record version, default `1` |
| `is_active` | `BOOLEAN` | Current embedding for this model |
| `embedding` | `vector(768)` | Not null |
| `created_at` | `TIMESTAMPTZ` | Default `now()` |

Constraints and uniqueness:

- `record_embeddings_one_owner`: exactly one of `customer_id` / `product_id`.
- `content_hash` must match `^[0-9a-f]{64}$`.
- Unique `(customer_id, model, content_hash)` and the product equivalent:
  the same content is never embedded twice for the same model.
- Unique `(customer_id, model)` and product equivalent **where `is_active`**:
  at most one active vector per record/model. Older vectors remain for audit.

Indexes:

- `idx_record_embeddings_embedding_hnsw` — HNSW,
  `vector_cosine_ops`, `m = 16`, `ef_construction = 64`.
- Owner, model and version lookup indexes (see V2).

### `duplicate_pairs`

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `BIGSERIAL` | Primary key |
| `customer_a_id` / `customer_b_id` | `BIGINT` | Nullable; FKs to customers |
| `product_a_id` / `product_b_id` | `BIGINT` | Nullable; FKs to products |
| `similarity` | `FLOAT` | Constrained to `[0, 1]` |
| `status` | `VARCHAR(20)` | `PENDING` (default), `CONFIRMED`, `REJECTED`, `SKIPPED` |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `updated_at` maintained by trigger |

Constraints:

- `duplicate_pairs_one_pair_type`: either both customer ids or both product ids
  are set, never a mixture.
- Customer/product ids in a pair must differ.
- `duplicate_pairs_status_check` restricts status values.
- Canonical unique indexes on `(LEAST(a,b), GREATEST(a,b))` for customer pairs
  and product pairs. **A-B and B-A cannot both exist.**
- V3 keeps the earliest row if legacy data already contained reversed pairs.

### `duplicate_reviews`

Append-only human review history. `duplicate_pairs.status` is the current
state; the application should update it and insert a review in one transaction.

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `BIGSERIAL` | Primary key |
| `duplicate_pair_id` | `BIGINT` | FK, cascade delete |
| `reviewer` | `VARCHAR(120)` | Required |
| `decision` | `VARCHAR(20)` | `CONFIRMED`, `REJECTED`, `SKIPPED` |
| `comment` | `TEXT` | Optional |
| `created_at` | `TIMESTAMPTZ` | Default `now()` |

Indexes: `(duplicate_pair_id, created_at DESC)` and `decision`.

### `duplicate_groups`

**Not created.** Pairwise candidate review does not require transitive
clusters, and grouping needs explicit merge semantics (A≈B, B≈C does not imply
A≈C). Adding it now would introduce unused complexity. It can be added later
if the product requires merge/cluster workflows.

## Embedding dimension

The schema currently uses the locally installed Ollama model
**`nomic-embed-text`**, which produces **768-dimensional** dense embeddings.
V6 changes `record_embeddings.embedding` from `vector(1024)` to `vector(768)`
and rebuilds the HNSW index. `record_embeddings` was empty when V6 was
applied, so no vector backfill was needed.

`bge-m3` (BAAI) remains the long-term target: it is multilingual, supports long
context and returns **1024-dimensional** vectors. Switching back requires a new
migration that changes the column to `vector(1024)` and rebuilds the HNSW
index after re-embedding. Never mix dimensions in one column.

## HNSW tuning

The index is created with pgvector defaults:

```sql
USING hnsw (embedding vector_cosine_ops)
WITH (m = 16, ef_construction = 64)
```

`ef_search` is a query-time setting. Start with:

```sql
SET hnsw.ef_search = 100;
```

Then tune it against recall/latency on the labelled 150-pair seed set.

## Loading the dataset (non-destructive)

`scripts/load_data.sh` first applies migrations, then loads
`datasets/customers.csv` into a temporary table and inserts only rows whose
`id` is not already present. It **does not truncate** `customers` or
`duplicate_pairs`; existing rows are preserved.

The `datasets/` directory is mounted read-only at `/datasets` in the `db`
container, which is why `\copy` can read
`/datasets/customers.csv` inside the container.

## Verification

Migration history and schema:

```bash
docker compose run --rm flyway info
docker compose exec db psql -U dup -d dupdb -c "\dt"
docker compose exec db psql -U dup -d dupdb -c "\d customers"
docker compose exec db psql -U dup -d dupdb -c "\d record_embeddings"
docker compose exec db psql -U dup -d dupdb -c "\d duplicate_pairs"
docker compose exec db psql -U dup -d dupdb -c "\d duplicate_reviews"
```

Indexes, including the HNSW index:

```bash
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT tablename, indexname, indexdef
   FROM pg_indexes
   WHERE schemaname = 'public'
   ORDER BY tablename, indexname;"
```

Cosine similarity smoke test without real embeddings (uses a constant vector;
replace with two real nomic-embed-text vectors later):

```bash
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT '[1,0,0]'::vector <=> '[1,0,0]'::vector AS identical_cosine_distance,
          '[1,0,0]'::vector <=> '[0,1,0]'::vector AS orthogonal_cosine_distance;"
```

Expected distances: `0` and `1` for the 3-dimensional smoke test. The
production column is currently `vector(768)`.

## Reset (development only)

`init.sql` and the extension bootstrap run only when the volume is empty. To
destroy and recreate the local database:

```bash
docker compose down -v
docker compose up -d db
./scripts/migrate.sh
./scripts/load_data.sh
```

This is the only sanctioned destructive path, and it is explicit. Never run
`TRUNCATE customers` as part of normal load or migration.
