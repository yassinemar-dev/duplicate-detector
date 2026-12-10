# Smart Duplicate Detection System

Academic project for detecting duplicate or highly similar customer, product
and business records using multilingual embeddings and hybrid similarity
algorithms.

> **Current status: database, backend foundation, customer embedding
> generation, pgvector candidate retrieval, read-only hybrid duplicate
> scoring and read-only Phase 5.3 calibration complete.**
> The PostgreSQL/pgvector schema is managed by versioned Flyway migrations and
> the 950-row synthetic customer dataset is loaded and verified. The Spring
> Boot REST API serves the read endpoints, generates customer embeddings with
> Ollama `nomic-embed-text` (768 dimensions), including batch runs,
> content-hash skipping and versioned persistence, retrieves similar
> customers from stored vectors with `pgvector` cosine distance, and combines
> that semantic signal with deterministic name, email, phone and address
> similarity into a hybrid duplicate score and confidence band. Phase 5.3
> evaluates that scoring pipeline against the 150 labelled `original_id`
> relationships, but because only **one real embedding** (customer 1) exists
> today it uses clearly labelled deterministic **proxy embeddings**, not
> `nomic-embed-text`. Production-model calibration therefore remains blocked
> until the remaining embeddings are generated in a later, controlled phase.
> Candidate retrieval still returns an empty list until more customers are
> embedded. Review actions are available through the API; all-pairs
> duplicate-pair persistence and the React frontend are **not implemented yet**.

## What exists today

| Area | Status |
| --- | --- |
| Monorepo structure | Initialised |
| PostgreSQL 16 + pgvector | Running via Docker Compose |
| Flyway migrations V1–V6 | Implemented and applied |
| `customers` | Implemented, 950 seed rows |
| `products` | Schema ready, empty (future extension) |
| `record_embeddings` | Implemented with `vector(768)` + content hashes; populated by the embedding pipeline |
| `duplicate_pairs` | Implemented with A-B/B-A uniqueness |
| `duplicate_reviews` | Implemented (append-only history) |
| `duplicate_groups` | Deliberately deferred — see `database/README.md` |
| HNSW cosine index | Implemented on `record_embeddings.embedding` |
| Synthetic dataset | 800 originals + 150 noisy duplicates |
| Non-destructive loader | Implemented |
| Spring Boot backend | Implemented (`backend/`) |
| Layered architecture + DTOs | Implemented |
| REST read API | Implemented (`/api/*`) |
| Customer embedding generation | Implemented (single + batch, Ollama `nomic-embed-text`) |
| Candidate retrieval (pgvector cosine) | Implemented (`GET /api/duplicates/candidates/{customerId}`) |
| Hybrid duplicate scoring | Implemented (read-only; embedding + name/email/phone/address) |
| Calibration / evaluation (Phase 5.3) | Implemented read-only; proxy embeddings only, **not** production-model calibration |
| Swagger / OpenAPI | Implemented |
| Backend tests | 194 database-independent tests + DB integration tests (1 opt-in live test) |
| React frontend | Empty placeholder (`frontend/README.md`) |
| Ollama / nomic-embed-text | Implemented for customer embeddings (temporary 768-dim model) |
| Duplicate-pair persistence / matching | Planned |
| Review actions | Implemented over stored pairs (pair detail, confirm/reject/skip, append-only history) |

## Target stack

- **Backend:** Java 21, Spring Boot 3, Spring AI, JUnit 5, Mockito
- **Frontend:** React + TypeScript + Vite, Tailwind CSS, shadcn/ui
- **Database:** PostgreSQL + pgvector, Flyway migrations
- **Embeddings:** Ollama with `nomic-embed-text` (768 dimensions, temporary);
  `bge-m3` (1024 dimensions, multilingual) is the long-term target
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
nomic-embed-text embedding via Ollama (768 dims, temporary)
      |
      v
record_embeddings (PostgreSQL + pgvector, HNSW cosine)
      |
      v
candidate retrieval (cosine similarity, implemented)
      |
      v
candidate pairs
      |
      v
hybrid score (semantic + deterministic signals, implemented)
      |
      v
confidence band (HIGH / MEDIUM / LOW)
      |
      v
duplicate_pairs (stored pairs, PENDING -> reviewed)
      |
      v
duplicate_reviews (append-only history, review API implemented)
      |
      v
React review UI (planned)
```

More detail, package boundaries and API conventions are in
[`docs/architecture.md`](docs/architecture.md).

Customer embedding generation through `record_embeddings`, read-only
candidate retrieval with pgvector cosine similarity and read-only hybrid
duplicate scoring are implemented. Duplicate-pair persistence and the review
UI are target phases.

### Hybrid duplicate scoring

Retrieved candidates are scored with configurable weights (engineering
defaults; Phase 5.3 evaluated them with proxy embeddings but did **not**
validate them against real `nomic-embed-text` vectors):

```text
hybridScore =
    0.60 * embeddingSimilarity
  + 0.15 * nameSimilarity
  + 0.10 * emailSimilarity
  + 0.10 * phoneSimilarity
  + 0.05 * addressSimilarity
```

Names and addresses use normalized Levenshtein similarity; email and phone
use exact equality after normalization (phone handles spaces, hyphens,
parentheses, `+212`, `00212` and Moroccan `0XXXXXXXXX` forms). Missing or blank
fields contribute `0.0` and their weight is not redistributed. Confidence is
`HIGH >= 0.85`, `MEDIUM >= 0.70`, otherwise `LOW`. Weights and thresholds are
configurable under `app.duplicate.scoring`; the backend only reads stored
embeddings and customer data in this phase.

### Phase 5.3 calibration — proxy embeddings only

Phase 5.3 adds a read-only calibration/evaluation workflow. The full generated
tables are in [`docs/calibration-report.md`](docs/calibration-report.md).

**Ground truth and negatives**

- The 150 positives are the existing `customers.original_id` links
  (`duplicate_customer.id -> original_customer.id`). No labels were invented
  or modified.
- 300 negatives were sampled uniformly from all 950 customers with seed `42`,
  rejecting self-pairs, pairs in the same known identity group, all known
  positive pairs and duplicate sampled pairs. They are **assumed negatives**,
  not manually adjudicated non-duplicates.
- Evaluation is pair-level: it assumes the candidate pair has already been
  retrieved and does not measure all-pairs candidate-generation recall.

**Why proxy embeddings**

Only customer 1 has a real `nomic-embed-text` embedding. Generating the other
949 would violate the Phase 5.3 stop condition. The calibration therefore uses
deterministic 768-dimensional hashed lexical vectors derived from the canonical
customer text. They never read `is_seed_duplicate`, `original_id` or any label.
They are explicitly labelled `CALIBRATION_PROXY` and are **not**
`nomic-embed-text`. The run makes no Ollama call, writes no embeddings and
does not modify customer or duplicate tables.

**Threshold evaluation at current weights (`60/15/10/10/5`)**

| Threshold | Precision | Recall | F1 | TP | FP | TN | FN |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0.50 | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| 0.55 | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| 0.60 | 1.0000 | 0.9200 | 0.9583 | 138 | 0 | 300 | 12 |
| 0.65 | 1.0000 | 0.8733 | 0.9324 | 131 | 0 | 300 | 19 |
| 0.70 | 1.0000 | 0.5467 | 0.7069 | 82 | 0 | 300 | 68 |
| 0.75 | 1.0000 | 0.4600 | 0.6301 | 69 | 0 | 300 | 81 |
| 0.80 | 1.0000 | 0.0267 | 0.0519 | 4 | 0 | 300 | 146 |
| 0.85 | 0.0000 | 0.0000 | 0.0000 | 0 | 0 | 300 | 150 |
| 0.90 | 0.0000 | 0.0000 | 0.0000 | 0 | 0 | 300 | 150 |
| 0.95 | 0.0000 | 0.0000 | 0.0000 | 0 | 0 | 300 | 150 |

Accuracy, specificity, FPR and FNR are included in the generated report.
Under proxy scoring the current `0.85` HIGH threshold recovers **none** of the
150 known duplicates. The highest-F1 point is `0.55`.

**Weight evaluation**

Each configuration is evaluated over the full threshold grid; the table shows
its best-F1 point.

| Configuration | Weights | Best-F1 threshold | Precision | Recall | F1 | FP | FN |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A — Current | 60/15/10/10/5 | 0.55 | 1.0000 | 1.0000 | 1.0000 | 0 | 0 |
| B — Embedding-heavy | 70/10/5/10/5 | 0.60 | 1.0000 | 1.0000 | 1.0000 | 0 | 0 |
| C — Field-balanced | 50/20/10/15/5 | 0.50 | 1.0000 | 0.9600 | 0.9796 | 0 | 6 |
| D — Identity-heavy | 40/20/15/20/5 | 0.50 | 1.0000 | 0.9000 | 0.9474 | 0 | 15 |

A and B tie on best F1; C and D lose recall. B looks stronger at the reference
`0.70` threshold only because the proxy embedding signal is strong and receives
more weight, which shifts scores upward. That is not evidence that B will
generalise to real `nomic-embed-text` vectors.

**Score distributions (current weights)**

| Group | Count | Min | Max | Mean | Median | P25 | P75 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Known positives | 150 | 0.5548 | 0.8159 | 0.7176 | 0.7146 | 0.6691 | 0.7809 |
| Sampled negatives | 300 | 0.1853 | 0.4170 | 0.2625 | 0.2609 | 0.2393 | 0.2839 |

The proxy positive/negative overlap region is **none**. That clean separation
is a property of the lexical proxy and the synthetic dataset, not proof that
real embeddings will separate as cleanly.

**Field signals**

- Proxy embedding similarity is the strongest separator (positive mean
  `0.8444`, negative mean `0.3657`), but it is lexical rather than semantic.
- Phone is a strong exact signal: mean `0.7600`, median `1.0000` for positives
  and `0.0000` for every sampled negative.
- Address (positive mean `0.7927`) and name (positive mean `0.6355`, median
  `0.8708`) are useful but variable.
- Email similarity is `0.0000` for every positive and negative in this
  dataset, because the generated duplicates change the email address. The
  email weight is therefore not exercised by this calibration and must not be
  removed based on this result alone.

**Provisional recommendation (not applied)**

Production configuration was **not changed**. If the proxy conclusions survive
real-embedding recalibration, the recommended operating points are:

```text
HIGH:   >= 0.60
REVIEW: 0.55 - < 0.60
LOW:    < 0.55
```

At `0.60`, precision is `1.0000`, recall `0.9200` and F1 `0.9583`; the 12
remaining positives fall inside the review band. `0.55` is the highest
threshold that still recovers all 150 positives. Keep weights
`60/15/10/10/5`: there is no measured F1 advantage over B, and C/D lose recall.
Do **not** treat `0.85` or `0.70` as validated by this calibration. The next
phase should generate the remaining real embeddings and rerun this evaluation
before any production threshold or weight change.

## Repository layout

```text
.
├── backend/                 # Spring Boot 3 / Java 21 REST API
│   ├── pom.xml
│   ├── mvnw
│   └── src/
├── frontend/                # React + Vite app (placeholder only)
├── database/
│   ├── init.sql             # extension bootstrap only
│   ├── migrations/          # Flyway V1..V6 + migration README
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
- Java 21 and Maven (or the included `./mvnw`) for the backend
- Ollama with `nomic-embed-text` pulled for the embedding endpoints
- Node.js is only required in the frontend phase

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

# 7. For embedding endpoints, ensure Ollama is running and pull the
#    temporary model. Skip this if you only need the read APIs.
ollama pull nomic-embed-text

# 8. Start the backend (Java 21 + Maven wrapper).
cd backend
./mvnw spring-boot:run
```

The API listens on `http://localhost:8080`. Swagger UI is at
`http://localhost:8080/swagger-ui.html`. Read APIs work without Ollama; the
embedding endpoints return `503` when it is unreachable.

`scripts/load_data.sh` also applies migrations, loads the CSV into a temporary
table and inserts only missing ids. It does **not** truncate `customers` or
`duplicate_pairs`, and it is safe to run repeatedly.

## Verify

Backend health — expected `status: UP`, `database: UP`, `flywayVersion: 6`:

```bash
curl -s http://localhost:8080/api/health
```

Embedding generation — requires Ollama and `nomic-embed-text`:

```bash
# First call generates; an immediate repeat should return "SKIPPED".
curl -s -X POST http://localhost:8080/api/embeddings/customers/1
curl -s http://localhost:8080/api/embeddings/stats
```

A generated vector is 768-dimensional, stored with its SHA-256 content hash and
marked active. Re-running generation for unchanged content does not create a
new row.

Candidate retrieval and hybrid scoring — read-only, requires an existing
active embedding:

```bash
curl -s 'http://localhost:8080/api/duplicates/candidates/1?topK=10&minSimilarity=0.50'
```

Expected today: `{"sourceCustomerId":1,"model":"nomic-embed-text","results":[],"totalCandidates":0}`
because customer 1 is the only embedded customer. The endpoint compares
`pgvector` cosine distance (`<=>`) against other active embeddings of the same
model, keeps `embeddingSimilarity = 1 - cosineDistance` clamped to `[0, 1]`,
then adds name, email, phone and address similarity. `minSimilarity` filters the
embedding stage; the surviving candidates are re-ordered by `hybridScore`
descending. The full formula, normalization rules and response shape are in
[`backend/README.md`](backend/README.md#candidate-retrieval-and-hybrid-scoring).

Dashboard counters — expected 950 customers, 150 duplicates, 800 originals:

```bash
curl -s http://localhost:8080/api/dashboard/stats
```

Customer page:

```bash
curl -s 'http://localhost:8080/api/customers?page=0&size=2&sort=fullName,asc'
```

Swagger UI and OpenAPI:

```bash
curl -I http://localhost:8080/swagger-ui/index.html
curl -s http://localhost:8080/v3/api-docs
```

Flyway history:

```bash
docker compose run --rm flyway info
```

Expected: V1–V6 all `Success`, schema version `6`.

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
`vector(768)`):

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
| `DB_URL` | Backend JDBC URL | `jdbc:postgresql://localhost:5432/dupdb` |
| `DB_USERNAME` | Backend database user | `dup` |
| `DB_PASSWORD` | Backend database password | `dup` |
| `DB_POOL_MAX_SIZE` | Hikari maximum pool size | `10` |
| `DB_POOL_MIN_IDLE` | Hikari minimum idle connections | `2` |
| `OLLAMA_BASE_URL` | Ollama endpoint | `http://localhost:11434` |
| `OLLAMA_EMBEDDING_MODEL` | Embedding model (temporary) | `nomic-embed-text` |
| `EMBEDDING_DIMENSIONS` | Expected/validated vector size | `768` |
| `EMBEDDING_BATCH_SIZE` | Default batch/page size | `25` |
| `DUPLICATE_EMBEDDING_WEIGHT` | Hybrid score weight for embedding similarity | `0.60` |
| `DUPLICATE_NAME_WEIGHT` | Hybrid score weight for name similarity | `0.15` |
| `DUPLICATE_EMAIL_WEIGHT` | Hybrid score weight for email similarity | `0.10` |
| `DUPLICATE_PHONE_WEIGHT` | Hybrid score weight for phone similarity | `0.10` |
| `DUPLICATE_ADDRESS_WEIGHT` | Hybrid score weight for address similarity | `0.05` |
| `DUPLICATE_HIGH_THRESHOLD` | High-confidence hybrid score threshold | `0.85` |
| `DUPLICATE_MEDIUM_THRESHOLD` | Medium-confidence hybrid score threshold | `0.70` |
| `CALIBRATION_ENABLED` | Enable the opt-in read-only calibration runner | `false` |
| `CALIBRATION_NEGATIVE_COUNT` | Deterministic negative-pair sample size | `300` |
| `CALIBRATION_SEED` | Fixed negative-sampling seed | `42` |
| `CALIBRATION_OUTPUT` | Calibration report output path | `target/calibration-report.md` |
| `OLLAMA_CONNECT_TIMEOUT` | Ollama connection timeout | `5s` |
| `OLLAMA_READ_TIMEOUT` | One embedding request timeout | `120s` |
| `BACKEND_PORT` | Backend API port | `8080` |
| `CORS_ALLOWED_ORIGINS` | Frontend origin | `http://localhost:5173` |
| `VITE_API_BASE_URL` | Future frontend API base | `http://localhost:8080/api` |

## Backend API

The Spring Boot service lives in [`backend/`](backend/README.md) and connects
to the existing `dupdb` schema.

```text
GET /api/health
GET /api/customers?page=0&size=20&sort=id,asc
GET /api/customers/{id}
GET /api/products?page=0&size=20&sort=id,asc
GET /api/products/{id}
GET /api/duplicates?status=PENDING&page=0&size=20
GET /api/duplicates/candidates/{customerId}?topK=10&minSimilarity=0.50
GET /api/dashboard/stats
POST /api/embeddings/customers/{id}
POST /api/embeddings/customers/generate-all?batchSize=25&maxCustomers=10
GET /api/embeddings/stats
```

- DTO responses only; entities never leave the service layer.
- Pagination is capped at 100 items per page and sort fields are allow-listed.
- Errors use RFC 9457 `application/problem+json`.
- `ddl-auto=validate` and Flyway history validation run at startup; the
  backend never creates or modifies tables.
- The embedding `POST` endpoints write only to `record_embeddings`; customer
  rows are never modified. Unchanged content is skipped, and superseded
  embeddings are retained as inactive versions.
- Candidate retrieval is read-only and never calls Ollama. It compares only
  active customer embeddings of the configured model, excludes the source
  customer and returns `embeddingSimilarity = 1 - cosine_distance` clamped to
  `[0, 1]`, then scores and orders candidates by hybrid score. It never
  persists duplicate pairs.
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Run the backend tests (the database must be running; repository tests use the
real schema and roll back):

```bash
docker compose up -d db
cd backend
./mvnw test
```

## Data model

- `customers` — identity fields, seed ground truth (`is_seed_duplicate`,
  `original_id`), `created_at` / `updated_at`. The phase-1 `embedding` column
  was moved to `record_embeddings` and retired.
- `products` — future extension point; currently empty.
- `record_embeddings` — canonical embedding store for customers and products.
  `vector(768)`, `content_hash`, `model`, `entity_version`, `is_active`,
  HNSW cosine index. Customer vectors are written by the API on demand; a
  partial unique index allows only one active row per customer/model.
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
database/migrations/V6__switch_embeddings_to_nomic_embed_text.sql
```

`database/init.sql` only creates the `vector` extension. Do not add table DDL
there. To add a schema change, create `V7__...sql` and run:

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
- [x] **Phase 3 — Backend foundation:** Spring Boot skeleton, layered API,
  PostgreSQL connectivity, Flyway/Hibernate validation, Swagger, tests.
- [x] **Phase 4a — Embedding generation:** Ollama + `nomic-embed-text`
  (temporary 768-dim model; `bge-m3` remains the long-term target), canonical
  text, content hashing, single/batch generation and versioned persistence.
- [x] **Phase 4b — Vector retrieval (Phase 5.1 candidate retrieval):**
  parameterized `pgvector` cosine candidate retrieval over active embeddings,
  same-model filtering, source exclusion, similarity threshold and `topK`, plus
  unit and real-PostgreSQL integration tests.
- [x] **Phase 5.2 — Hybrid duplicate scoring:** deterministic name, email,
  phone and address similarity combined with embedding similarity using
  configurable weights, confidence bands, hybrid ordering and read-only API
  output.
- [x] **Phase 5.3 — Calibration and evaluation:** read-only workflow using
  the 150 real `original_id` positives and 300 deterministic assumed
  negatives, threshold and weight sweeps, score distributions, metrics and a
  generated report. Uses **proxy embeddings only** because only one real
  production embedding exists; it is not production-model calibration.
- [ ] **Next phase — Controlled batch embedding and production-scale
  candidate detection:** generate the remaining real embeddings, rerun
  calibration with `nomic-embed-text`, then implement all-pairs extraction and
  `duplicate_pairs` persistence.
- [ ] **Phase 6 — Review API + UI:** queue, pair comparison, confirm/reject.
- [ ] **Phase 7 — Evaluation and hardening:** real-embedding precision/recall
  against the labelled seed set, final documentation.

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
V1 and V2–V6. This path was tested with 950 pre-existing rows; row count was
preserved.

**Embedding endpoints return HTTP 503**

Check that Ollama is running and the model is installed:

```bash
curl -s http://localhost:11434/api/tags
ollama pull nomic-embed-text
```

If the backend itself runs in Docker, `OLLAMA_BASE_URL` must not be
`localhost`: use `http://host.docker.internal:11434` on Docker Desktop, or the
host gateway address on Linux.

**Embedding endpoint returns HTTP 502**

The provider returned a vector that failed validation. Check that
`EMBEDDING_DIMENSIONS` matches the pulled model (768 for `nomic-embed-text`).
The previous active embedding is left untouched.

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
