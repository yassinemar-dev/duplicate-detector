# Smart Duplicate Detection System

Academic project for detecting duplicate or highly similar customer, product
and business records using multilingual embeddings and hybrid similarity
algorithms.

> **Current status: database audit and preparation complete.**
> The PostgreSQL/pgvector schema is managed by versioned Flyway migrations and
> the 950-row synthetic customer dataset is loaded and verified. The Spring
> Boot backend, React frontend, Ollama embedding pipeline, matching logic and
> review workflow are **not implemented yet**.

## What exists today

| Area | Status |
| --- | --- |
| Monorepo structure | Initialised |
| PostgreSQL 16 + pgvector | Running via Docker Compose |
| Flyway migrations V1–V5 | Implemented and applied |
| `customers` | Implemented, 950 seed rows |
| `products` | Schema ready, empty (future extension) |
| `record_embeddings` | Implemented with `vector(1024)` + content hashes |
| `duplicate_pairs` | Implemented with A-B/B-A uniqueness |
| `duplicate_reviews` | Implemented (append-only history) |
| `duplicate_groups` | Deliberately deferred — see `database/README.md` |
| HNSW cosine index | Implemented on `record_embeddings.embedding` |
| Synthetic dataset | 800 originals + 150 noisy duplicates |
| Non-destructive loader | Implemented |
| Spring Boot backend | Empty placeholder (`backend/README.md`) |
| React frontend | Empty placeholder (`frontend/README.md`) |
| Ollama / bge-m3 embeddings | Planned |
| Matching / hybrid scoring | Planned |
| REST API / Swagger | Planned |
| Review UI | Planned |

## Target stack

- **Backend:** Java 21, Spring Boot 3, Spring AI, JUnit 5, Mockito
- **Frontend:** React + TypeScript + Vite, Tailwind CSS, shadcn/ui
- **Database:** PostgreSQL + pgvector, Flyway migrations
- **Embeddings:** Ollama with `bge-m3` (1024 dimensions, multilingual)
- **API docs:** Swagger / OpenAPI
- **Infrastructure:** Docker Compose

## Architecture at a glance

```text
CSV / API import
      |
      v
record normalisation -> canonical text + SHA-256 content hash
      |
      v
bge-m3 embedding via Ollama (1024 dims)
      |
      v
record_embeddings (PostgreSQL + pgvector, HNSW cosine)
      |
      v
candidate pairs
      |
      v
hybrid score (semantic + deterministic signals)
      |
      v
duplicate_pairs (PENDING -> review)
      |
      v
duplicate_reviews (append-only history)
      |
      v
React review UI
```

More detail, package boundaries and planned API conventions are in
[`docs/architecture.md`](docs/architecture.md).

## Repository layout

```text
.
├── backend/                 # Spring Boot service (placeholder only)
├── frontend/                # React + Vite app (placeholder only)
├── database/
│   ├── init.sql             # extension bootstrap only
│   ├── migrations/          # Flyway V1..V5 + migration README
│   └── README.md            # schema, constraints, verification
├── datasets/
│   ├── customers.csv        # 950 synthetic customers
│   └── README.md            # columns, noise model, checksum
├── docs/
│   └── architecture.md      # target architecture and phases
├── scripts/
│   ├── generate_data.py     # deterministic Faker dataset generator
│   ├── migrate.sh           # Flyway wrapper
│   ├── load_data.sh         # non-destructive psql \copy loader
│   └── requirements.txt
├── .env.example             # documented local configuration
├── .gitignore
├── docker-compose.yml       # PostgreSQL + Flyway
└── README.md
```

## Prerequisites

- Docker with Compose v2 (`docker compose version`)
- Python 3.9+ and `pip`
- Java 21 and Node.js are only required in later phases

## Quick start (database + data)

```bash
# 1. Optional: create a local environment file.
#    The stack works without it because defaults are built in.
cp .env.example .env

# 2. Create the Python environment for the dataset tooling.
python3 -m venv .venv
source .venv/bin/activate
pip install -r scripts/requirements.txt

# 3. Generate the synthetic dataset.
python3 scripts/generate_data.py

# 4. Start PostgreSQL.
docker compose up -d db

# 5. Apply versioned Flyway migrations.
./scripts/migrate.sh

# 6. Load the CSV without truncating existing customer rows.
./scripts/load_data.sh
```

`scripts/load_data.sh` also applies migrations, loads the CSV into a temporary
table and inserts only missing ids. It does **not** truncate `customers` or
`duplicate_pairs`, and it is safe to run repeatedly.

## Verify

Flyway history:

```bash
docker compose run --rm flyway info
```

Expected: V1–V5 all `Success`, schema version `5`.

Row count — expected **950**:

```bash
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT COUNT(*) AS total FROM customers;"
```

Breakdown — expected **800 originals**, **150 duplicates**:

```bash
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT COUNT(*) AS total,
          COUNT(*) FILTER (WHERE NOT is_seed_duplicate) AS originals,
          COUNT(*) FILTER (WHERE is_seed_duplicate) AS duplicates
   FROM customers;"
```

Duplicate ground truth linkage — expected **150**:

```bash
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT COUNT(*) AS duplicates_with_valid_original
   FROM customers d
   JOIN customers o ON o.id = d.original_id
   WHERE d.is_seed_duplicate;"
```

Tables and indexes:

```bash
docker compose exec db psql -U dup -d dupdb -c "\dt"
docker compose exec db psql -U dup -d dupdb -c "\d record_embeddings"
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT tablename, indexname, indexdef
   FROM pg_indexes
   WHERE schemaname = 'public'
   ORDER BY tablename, indexname;"
```

Cosine distance smoke test (3-dimensional vectors; the real column is
`vector(1024)`):

```bash
docker compose exec db psql -U dup -d dupdb -c \
  "SELECT '[1,0,0]'::vector <=> '[1,0,0]'::vector AS identical,
          '[1,0,0]'::vector <=> '[0,1,0]'::vector AS orthogonal;"
```

Expected: `0` and `1`.

A-B / B-A protection smoke test (rolled back, leaves no data):

```bash
docker compose exec db psql -U dup -d dupdb <<'SQL'
BEGIN;
INSERT INTO duplicate_pairs (customer_a_id, customer_b_id, similarity)
VALUES (1, 2, 0.91);
SAVEPOINT reversed;
INSERT INTO duplicate_pairs (customer_a_id, customer_b_id, similarity)
VALUES (2, 1, 0.91);
ROLLBACK TO SAVEPOINT reversed;
ROLLBACK;
SQL
```

The second insert is rejected by `uq_duplicate_pairs_customer_pair`.

## Environment variables

Copy `.env.example` to `.env` for local overrides. `.env` is ignored by git.

| Variable | Purpose | Default |
| --- | --- | --- |
| `POSTGRES_DB` | Database name | `dupdb` |
| `POSTGRES_USER` | Database user | `dup` |
| `POSTGRES_PASSWORD` | Database password | `dup` |
| `POSTGRES_PORT` | Host port for PostgreSQL | `5432` |
| `FLYWAY_BASELINE_VERSION` | Baseline for pre-Flyway databases | `0` |
| `DB_URL` | Future backend JDBC URL | `jdbc:postgresql://localhost:5432/dupdb` |
| `OLLAMA_BASE_URL` | Future Ollama endpoint | `http://localhost:11434` |
| `OLLAMA_EMBEDDING_MODEL` | Embedding model | `bge-m3` |
| `EMBEDDING_DIMENSIONS` | Vector size | `1024` |
| `BACKEND_PORT` | Future API port | `8080` |
| `CORS_ALLOWED_ORIGINS` | Future UI origin | `http://localhost:5173` |
| `VITE_API_BASE_URL` | Future frontend API base | `http://localhost:8080/api/v1` |

## Data model

- `customers` — identity fields, seed ground truth (`is_seed_duplicate`,
  `original_id`), `created_at` / `updated_at`. The phase-1 `embedding` column
  was moved to `record_embeddings` and retired.
- `products` — future extension point; currently empty.
- `record_embeddings` — canonical embedding store for customers and products.
  `vector(1024)`, `content_hash`, `model`, `entity_version`, `is_active`,
  HNSW cosine index.
- `duplicate_pairs` — customer or product pairs, similarity, status,
  timestamps, canonical A-B/B-A uniqueness.
- `duplicate_reviews` — append-only human decisions.
- `duplicate_groups` — not created yet; pairwise review does not require
  transitive clusters and merge semantics are unspecified.

Full schema, constraints, indexes and the Mermaid diagram:
[`database/README.md`](database/README.md).

## Migrations

Flyway is the single source of truth for schema changes:

```text
database/migrations/V1__baseline_phase1_schema.sql
database/migrations/V2__add_products_and_record_embeddings.sql
database/migrations/V3__harden_customers_and_duplicate_pairs.sql
database/migrations/V4__add_duplicate_reviews.sql
database/migrations/V5__retire_legacy_customer_embedding.sql
```

`database/init.sql` only creates the `vector` extension. Do not add table DDL
there. To add a schema change, create `V6__...sql` and run:

```bash
docker compose run --rm flyway migrate
```

Migration conventions and adoption behaviour are documented in
[`database/migrations/README.md`](database/migrations/README.md).

## Dataset

`datasets/customers.csv` is synthetic and reproducible:

- 800 distinct customers
- 150 duplicates of randomly selected customers
- noise: typos, swapped first/last names, missing accents, `+212`/`06` phone
  reformatting, abbreviated addresses, small email variations
- fixed seed (`42`) and a documented SHA-256 checksum

Details: [`datasets/README.md`](datasets/README.md).

## Roadmap

- [x] **Phase 1 — Initialisation:** monorepo structure, schema, synthetic data,
  documentation, environment template.
- [x] **Phase 2 — Database preparation:** Flyway migrations, embedding store,
  products extension point, pair/review integrity, runtime verification.
- [ ] **Phase 3 — Backend foundation:** Spring Boot skeleton, health endpoint,
  PostgreSQL connectivity, OpenAPI.
- [ ] **Phase 4 — Embeddings:** Ollama + `bge-m3`, embedding persistence, HNSW
  retrieval.
- [ ] **Phase 5 — Hybrid matching:** normalisation, candidate retrieval,
  scoring, `duplicate_pairs`.
- [ ] **Phase 6 — Review API + UI:** queue, pair comparison, confirm/reject.
- [ ] **Phase 7 — Evaluation:** JUnit/Mockito/Testcontainers, precision/recall
  on the labelled seed set, final documentation.

## Reset (development only)

`database/init.sql` runs only when the Postgres data directory is empty.
To destroy and recreate the local database:

```bash
docker compose down -v
docker compose up -d db
./scripts/migrate.sh
./scripts/load_data.sh
```

`down -v` permanently deletes the local database volume. Never run
`TRUNCATE customers` as part of normal loading or migration.

## Troubleshooting

**Port 5432 is already in use**

Set another host port in `.env`:

```dotenv
POSTGRES_PORT=5433
```

The loader and Flyway use the Compose network, not the host port. External
clients must use the new port.

**Flyway reports a checksum mismatch**

An already-applied migration was edited. Restore its original content and add
a new migration instead. Do not delete `flyway_schema_history`.

**Existing pre-Flyway database**

The Compose configuration baselines it at version `0`, then runs the idempotent
V1 and V2–V5. This path was tested with 950 pre-existing rows; row count was
preserved.

**Docker image platform warning on Apple Silicon**

`flyway/flyway:10-alpine` is published for `linux/amd64`; Docker Desktop runs
it through emulation. It works, with a platform warning. A native arm64 Flyway
image can be pinned later if desired.

**Docker daemon is not running**

Start Docker Desktop (macOS/Windows) or the Docker service (Linux), then check:

```bash
docker info
```

## Academic integrity notes

- All customer records are synthetically generated; no real personal data is
  included.
- Metrics, screenshots and feature-completion claims must only be added after
  they are actually produced by the implemented system.
