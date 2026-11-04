# Architecture

> Status: **database preparation complete; application code not started.**
> This document describes the target architecture and the boundaries of the
> repository. The versioned database schema, the synthetic dataset tooling and
> the repository scaffolding exist today. No backend, frontend, embedding
> pipeline or matching logic has been implemented yet.

## 1. Goals

Smart Duplicate Detection System detects duplicate or strongly similar
customer, product and business records. The target approach is:

1. Normalise each record into a canonical text representation.
2. Produce multilingual semantic embeddings with **bge-m3** (1024 dimensions).
3. Store embeddings in PostgreSQL with **pgvector**.
4. Retrieve nearest neighbours with an **HNSW cosine** index.
5. Combine semantic similarity with deterministic signals (email, phone,
   identifiers) in a **hybrid scoring** step.
6. Present candidates to a human reviewer and record a decision.

Exact matching alone is not enough: the dataset deliberately contains typos,
missing accents, swapped names, reformatted phone numbers, abbreviated
addresses and small email variations.

## 2. Monorepo layout

```text
.
├── backend/                  # Spring Boot application (planned)
├── frontend/                 # React + TypeScript + Vite app (planned)
├── database/
│   ├── init.sql              # extension bootstrap only
│   ├── migrations/           # Flyway V1..V5 (single schema source)
│   └── README.md
├── datasets/
│   ├── customers.csv         # synthetic seed dataset (950 rows)
│   └── README.md
├── docs/
│   └── architecture.md       # this file
├── scripts/
│   ├── generate_data.py      # reproducible dataset generator
│   ├── migrate.sh            # Flyway wrapper
│   ├── load_data.sh          # non-destructive psql \copy loader
│   └── requirements.txt
├── .env.example
├── .gitignore
├── docker-compose.yml
└── README.md
```

Why a monorepo?

- One clone gives the reviewer the database, dataset, API and UI together.
- The dataset and schema version move with the code that depends on them.
- Docker Compose can orchestrate the whole stack with one command later.
- Backend and frontend remain independently buildable and deployable; there is
  no shared runtime coupling.

## 3. Components

### 3.1 Database (implemented, migration-managed)

- PostgreSQL 16 with the `pgvector` extension.
- **Flyway** is the single source of truth for tables, indexes, constraints
  and triggers. `database/init.sql` only provisions the extension.
- `customers` holds identity fields and seed ground truth.
- `products` is present as a future extension and is currently empty.
- `record_embeddings` is the canonical embedding store for customers and
  products, with `vector(1024)`, SHA-256 content hashes, model/version
  metadata and one active vector per record/model.
- HNSW index with `vector_cosine_ops` on `record_embeddings.embedding`.
- `duplicate_pairs` supports customer and product pairs, canonical A-B/B-A
  uniqueness, status checks and timestamps.
- `duplicate_reviews` is an append-only review history.
- `duplicate_groups` is intentionally deferred until clustering/merge
  semantics are required.
- Seed columns (`is_seed_duplicate`, `original_id`) preserve ground truth for
  evaluating the matching pipeline.

See [`database/README.md`](database/README.md) for the full schema and
migration strategy.

### 3.2 Dataset tooling (implemented)

- `scripts/generate_data.py` uses Faker (`fr_FR`, with Moroccan names) and a
  fixed seed for reproducibility.
- It writes 800 distinct customers and 150 noisy duplicates.
- `scripts/load_data.sh` applies migrations, loads the CSV into a temporary
  table and inserts only missing ids. It **does not truncate** existing data.

### 3.3 Backend (planned)

Java 21 + Spring Boot 3, packaged as a single REST service. Suggested package
boundaries under `com.smartdup`:

```text
com.smartdup
├── config/          # Spring, OpenAPI, CORS, JSON configuration
├── common/          # shared errors, pagination, API envelopes
├── customer/        # customer CRUD + persistence
├── product/         # product CRUD + persistence (future)
├── record/          # generic business-record ingestion (future)
├── embedding/       # Spring AI + Ollama bge-m3 adapter
├── similarity/      # vector search, normalisation, hybrid scoring
├── review/          # duplicate candidates and human decisions
└── api/             # versioned REST controllers and DTOs
```

Planned flow:

```text
REST request
    -> validation / DTO mapping
    -> application service
    -> normalisation
    -> embedding client (Ollama, bge-m3)
    -> pgvector candidate retrieval (HNSW cosine)
    -> hybrid score
    -> duplicate_pairs / review response
```

Boundaries:

- Controllers never talk to repositories directly.
- Embedding access sits behind an interface so the model can be replaced.
- Similarity scoring is pure domain logic and unit-testable without a database.
- Spring AI is an infrastructure detail, not part of the API contract.

### 3.4 Frontend (planned)

React + TypeScript + Vite, Tailwind CSS and shadcn/ui. Suggested structure:

```text
frontend/src/
├── app/             # routing, providers, layout
├── pages/           # dashboard, records, review queue, pair details
├── features/        # customers, products, duplicate review
├── components/      # shared UI, including shadcn primitives
├── lib/             # API client, formatting, query helpers
└── types/           # API DTO types
```

The UI will consume a versioned REST API and will never access PostgreSQL
directly.

### 3.5 Ollama (planned)

Ollama is not part of the current Compose file. When the embedding phase
starts, it will run as a separate service (or local installation) and expose
`bge-m3` on port `11434`. `EMBEDDING_DIMENSIONS=1024` is already declared in
`.env.example` to keep the schema and the model aligned.

## 4. Data flow (target)

```text
CSV / API import
      |
      v
raw record ---> normalisation ---> canonical text + SHA-256 content hash
                                      |
                                      v
                              bge-m3 embedding (Ollama)
                                      |
                                      v
                    record_embeddings (PostgreSQL + pgvector)
                                      |
                                      v
                         nearest-neighbour candidates (HNSW cosine)
                                      |
                                      v
                 hybrid score (semantic + exact signals)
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

## 5. API conventions (planned)

- Base path: `/api/v1`.
- JSON only.
- OpenAPI/Swagger UI generated with Springdoc.
- Errors use a consistent problem-detail shape.
- Pagination is explicit (`page`, `size`, `sort`).
- Status values in `duplicate_pairs` are uppercase (`PENDING`, `CONFIRMED`,
  `REJECTED`, `SKIPPED`).

No endpoint is implemented in this phase.

## 6. Configuration

| Variable | Purpose | Current default |
| --- | --- | --- |
| `POSTGRES_DB` | Database name | `dupdb` |
| `POSTGRES_USER` | Database user | `dup` |
| `POSTGRES_PASSWORD` | Database password | `dup` |
| `POSTGRES_PORT` | Host port for Postgres | `5432` |
| `FLYWAY_BASELINE_VERSION` | Baseline for pre-Flyway databases | `0` |
| `DB_URL` | JDBC URL for the future backend | `jdbc:postgresql://localhost:5432/dupdb` |
| `OLLAMA_BASE_URL` | Ollama endpoint | `http://localhost:11434` |
| `OLLAMA_EMBEDDING_MODEL` | Embedding model | `bge-m3` |
| `EMBEDDING_DIMENSIONS` | Vector size | `1024` |
| `BACKEND_PORT` | Future API port | `8080` |
| `CORS_ALLOWED_ORIGINS` | Future UI origin | `http://localhost:5173` |
| `VITE_API_BASE_URL` | Future frontend API base | `http://localhost:8080/api/v1` |

Copy `.env.example` to `.env` for local overrides. Never commit `.env`.

## 7. Quality strategy (target)

- JUnit 5 for unit and integration tests.
- Mockito for isolating embedding and persistence boundaries.
- Testcontainers for PostgreSQL/pgvector integration tests when the backend
  exists.
- A labelled seed dataset enables precision/recall evaluation of the matcher.
- OpenAPI examples double as contract documentation for the frontend.

## 8. Explicit non-goals for this phase

- No Spring Boot source code, Maven/Gradle build or REST endpoint.
- No React application, routes or components.
- No Ollama integration or generated embeddings.
- No business logic, matching algorithm or review workflow.
- No invented screenshots, metrics or "completed" features.

## 9. Delivery phases

1. **Initialisation** — repository structure, dataset and documentation.
2. **Database preparation** (current, complete): Flyway migrations, generic
   embedding store, product extension point, pair/review integrity.
3. **Backend foundation**: Spring Boot skeleton, health endpoint, OpenAPI,
   database connectivity.
4. **Embedding pipeline**: Ollama/bge-m3 adapter, embedding persistence,
   HNSW search.
5. **Hybrid matching**: normalisation, candidate retrieval, scoring,
   `duplicate_pairs` persistence.
6. **Review API + UI**: queue, pair details, confirm/reject actions.
7. **Evaluation and hardening**: tests, metrics, reproducibility, documentation.
