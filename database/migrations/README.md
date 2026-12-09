# Flyway migrations

This directory is the **single source of truth** for the database schema.

## Applied migrations

| Version | File | Purpose |
| --- | --- | --- |
| V1 | `V1__baseline_phase1_schema.sql` | Reproduces the phase-1 `customers` / `duplicate_pairs` schema idempotently. |
| V2 | `V2__add_products_and_record_embeddings.sql` | Adds `products`, `record_embeddings`, HNSW cosine index, content-hash deduplication and `updated_at` trigger function. Copies legacy embeddings. |
| V3 | `V3__harden_customers_and_duplicate_pairs.sql` | Relaxes optional contact fields, adds customer integrity constraints/indexes, adds product pairs, status checks, canonical A-B/B-A uniqueness and timestamps. |
| V4 | `V4__add_duplicate_reviews.sql` | Adds append-only `duplicate_reviews` history. |
| V5 | `V5__retire_legacy_customer_embedding.sql` | Drops the legacy `customers.embedding` column after V2 copies its data. |
| V6 | `V6__switch_embeddings_to_nomic_embed_text.sql` | Temporarily switches `record_embeddings.embedding` from `vector(1024)` to `vector(768)` for `nomic-embed-text`, updates model/dimension defaults and rebuilds the HNSW index. Refuses to run if embeddings already exist. |

## Rules

1. **Never edit an applied migration.** Add a new `V<n>__...sql` file.
2. Keep each migration transactional unless a PostgreSQL command cannot run in
   a transaction (none are used here).
3. Use `IF NOT EXISTS` / `IF EXISTS` for adoption-safe DDL where practical.
4. Never drop a table or truncate customer data in a migration.
5. Destructive column changes require an explicit copy step and a follow-up
   migration, as done for `customers.embedding` in V2 → V5.
6. Do not add table DDL to `database/init.sql`.

## Naming

```text
V6__add_business_records.sql
V7__add_duplicate_group_table.sql
```

Use zero-padded numbers only if the project exceeds nine migrations; Flyway
sorts numerically.

## Baseline behaviour

`docker-compose.yml` sets:

```text
FLYWAY_BASELINE_ON_MIGRATE=true
FLYWAY_BASELINE_VERSION=0
```

- Existing pre-Flyway database: gets a baseline at version `0`, then V1 runs
  with idempotent DDL, followed by V2+.
- Fresh database: starts from V1 normally.
- Flyway history is stored in `public.flyway_schema_history`.

## Commands

```bash
# Apply pending migrations
docker compose run --rm flyway migrate

# Inspect status / checksums
docker compose run --rm flyway info

# Validate applied migrations against files
docker compose run --rm flyway validate

# Wrapper used by the data loader
./scripts/migrate.sh
```

If `flyway info` reports a failed migration, inspect the error and use
`flyway repair` only after understanding the cause. Never delete the Flyway
history table to "fix" a checksum mismatch.
