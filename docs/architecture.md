# Architecture

> Status: **database, backend foundation, customer embedding generation,
> pgvector candidate retrieval, read-only hybrid duplicate scoring and
> read-only Phase 5.3 calibration complete; all-pairs matching, pair
> persistence and UI not started.**
> This document describes the target architecture and the boundaries of the
> repository. The versioned database schema, the synthetic dataset tooling, the
> Spring Boot read API, the customer embedding generation pipeline,
> single-customer candidate retrieval, read-only hybrid scoring and the
> calibration/evaluation runner exist today. Calibration currently uses
> deterministic **proxy embeddings**, because only customer 1 has a real
> `nomic-embed-text` vector; it does not validate production-model behaviour.
> All-pairs bulk persistence is not productized. Controlled detection
> (DRY_RUN / guarded PERSIST), review actions, a minimal API-key guard, and a
> React MVP are implemented. External validation remains required before any
> production authorization.

## 1. Goals

Smart Duplicate Detection System detects duplicate or strongly similar
customer, product and business records. The target approach is:

1. Normalise each record into a canonical text representation.
2. Produce semantic embeddings with Ollama. The temporary local model is
   **nomic-embed-text** (768 dimensions); the long-term multilingual target is
   **bge-m3** (1024 dimensions).
3. Store embeddings in PostgreSQL with **pgvector**.
4. Retrieve nearest neighbours with an **HNSW cosine** index.
5. Combine semantic similarity with deterministic signals (email, phone,
   name, address) in a **hybrid scoring** step.
6. Present candidates to a human reviewer and record a decision.

Exact matching alone is not enough: the dataset deliberately contains typos,
missing accents, swapped names, reformatted phone numbers, abbreviated
addresses and small email variations.

## 2. Monorepo layout

```text
.
├── backend/                  # Spring Boot 3 / Java 21 REST API
│   ├── pom.xml
│   ├── mvnw
│   └── src/
├── frontend/                 # React + TypeScript + Vite app (planned)
├── database/
│   ├── init.sql              # extension bootstrap only
│   ├── migrations/           # Flyway V1..V6 (single schema source)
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
  products, with `vector(768)`, SHA-256 content hashes, model/version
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

### 3.3 Backend (read API + embedding generation + candidate retrieval + hybrid scoring + calibration implemented)

Java 21 + Spring Boot 3.5, packaged as a single REST service. The implemented
package boundaries under `com.smartdup` are:

```text
com.smartdup
├── config/       # OpenAPI, CORS and duplicate-scoring properties
├── controller/   # thin HTTP layer
├── service/      # read APIs, embedding pipeline, transaction boundaries
├── calibration/  # read-only offline evaluation, proxy vectors and report writer
├── repository/   # Spring Data JPA repositories
├── entity/       # mappings for the existing Flyway-managed tables
├── dto/          # API responses and pagination envelope
├── mapper/       # entity -> DTO conversion
├── exception/    # domain exceptions + RFC 9457 handler
└── util/         # safe pagination/sort construction
```

Implemented read flow:

```text
REST request
    -> bean validation / allow-listed pagination
    -> service (transactional read)
    -> repository (JPA)
    -> mapper
    -> DTO response
```

Implemented embedding flow:

```text
POST /api/embeddings/customers/{id}
    -> canonical customer text (deterministic normalisation)
    -> SHA-256 content hash
    -> active embedding lookup
         same hash -> SKIPPED (no model call)
         older hash -> Ollama nomic-embed-text
                         -> dimension + finite-value validation
                         -> deactivate previous row
                         -> insert new active version
         previously stored hash -> REUSED (re-activate, no model call)
    -> embedding DTO
```

The batch endpoint pages customers and delegates each one to the
per-customer transactional service. A failure rolls back only that customer,
is returned in the `failures` array, and does not stop the batch.

Implemented candidate retrieval flow:

```text
GET /api/duplicates/candidates/{customerId}?topK=10&minSimilarity=0.50
    -> validate topK (1..50) and minSimilarity (0..1)
    -> customer exists?
    -> active embedding exists for customer + configured model?
    -> CandidateEmbeddingRepository (JdbcTemplate, parameterized SQL)
         WITH source AS (
             SELECT embedding FROM record_embeddings
             WHERE customer_id = ? AND model = ? AND is_active = TRUE
         )
         SELECT DISTINCT ON (customer_id) ...
           candidate.embedding <=> source.embedding AS cosine_distance
         WHERE candidate.customer_id <> ?
           AND candidate.is_active = TRUE
           AND candidate.model = ?
           AND LEAST(1.0, GREATEST(0.0, 1.0 - distance)) >= ?
         ORDER BY distance
         LIMIT ?
    -> embeddingSimilarity = 1 - cosine_distance (clamped to [0, 1])
    -> load source + candidate customer rows
    -> HybridDuplicateScoringService
         -> FieldSimilarityService: name, email, phone, address
         -> weighted hybrid score + confidence band
    -> sort by hybridScore DESC, embeddingSimilarity DESC, customerId ASC
    -> CandidateSearchResponse
```

`topK` and `minSimilarity` are applied at the embedding stage, before hybrid
scoring. The surviving candidates are then re-ordered by hybrid score, so a
candidate cannot enter the result set only because of a strong field match if
its embedding similarity is below the requested threshold.

The source vector is read inside the database; request text is never embedded.
`CandidateRetrievalService` is read-only and never calls Ollama. The repository
fragment is implemented with `JdbcTemplate` so the native pgvector operator
`<=>` stays parameterized without client-side vector formatting.

Candidate retrieval filters:

- same `model` as the configured `app.embedding.model`
- `is_active = TRUE` only
- `customer_id IS NOT NULL` (products are ignored)
- source customer excluded
- `DISTINCT ON (customer_id)` defends against duplicate customer rows
- minimum similarity applied to the clamped value
- `topK` cap applied after ordering by ascending cosine distance

Implemented hybrid scoring:

```text
hybridScore =
    0.60 * embeddingSimilarity
  + 0.15 * nameSimilarity
  + 0.10 * emailSimilarity
  + 0.10 * phoneSimilarity
  + 0.05 * addressSimilarity
```

| Signal | Normalization | Comparison |
| --- | --- | --- |
| Name | Unicode NFKC, lower-case, punctuation to space, whitespace collapse | Normalized Levenshtein over code points, `1 - distance / maxLength` |
| Email | Unicode NFKC, trim, lower-case | Exact equality (`1.0`/`0.0`) |
| Phone | Strip formatting; normalize `+212`, `00212` and Moroccan `0XXXXXXXXX` | Exact equality (`1.0`/`0.0`) |
| Address | Same text normalization as name | Normalized Levenshtein |

Missing or blank input on either side contributes `0.0`; the corresponding
weight remains in the formula and is not redistributed. Absent data is
therefore never treated as a match.

Weights and confidence bands live in `app.duplicate.scoring`
(`DuplicateScoringProperties`). Weights must be finite, non-negative and sum
to `1.0` within `1e-6`, otherwise startup fails. Default bands are
`HIGH >= 0.85`, `MEDIUM >= 0.70`, otherwise `LOW`. Both the weights and the
thresholds are **initial engineering defaults**. Phase 5.3 evaluated them with
deterministic proxy embeddings, but they are **not calibrated** against real
`nomic-embed-text` vectors.

The scoring components are deliberately separate from
`TextRepresentationBuilder`: changing scoring normalization must never change
embedding content hashes or stored vectors.

#### Calibration architecture (Phase 5.3)

Calibration is an offline, read-only workflow in `com.smartdup.calibration`,
not a production endpoint. It is disabled by default and triggered by
`CalibrationRunner` only when `app.calibration.enabled=true`.

```text
CustomerRepository.findAll()
        |
        v
CalibrationDatasetBuilder
  positives: duplicate -> original_id (150 labelled links)
  negatives: seeded uniform sample, rejection rules (300, seed 42)
        |
        v
ProxyEmbeddingService + FieldSimilarityService
  deterministic 768-dim lexical proxy vectors (NOT nomic-embed-text)
  + name/email/phone/address similarity
        |
        v
CalibrationEvaluator
  threshold sweep: 0.50 ... 0.95
  weight configs: A 60/15/10/10/5, B 70/10/5/10/5,
                  C 50/20/10/15/5, D 40/20/15/20/5
  metrics, distributions, overlap, best points
        |
        v
CalibrationReportWriter -> Markdown report
```

The workflow performs no INSERT/UPDATE/DELETE, reads no production embedding,
writes no embedding and makes no Ollama call. `CalibrationService` is
transactional and read-only. All report output is marked `CALIBRATION_PROXY`;
the result explicitly distinguishes calibration vectors from real
`nomic-embed-text` vectors.

Positive labels are the existing dataset `customers.original_id` links. No
ground truth is invented. Negatives are **assumed** negatives sampled from
different known identities; they are not manually adjudicated non-duplicates.
The evaluation is pair-level and assumes a candidate pair has already been
retrieved, so it does not measure all-pairs candidate-generation recall.

Measured proxy result for the current `60/15/10/10/5` weights:

| Threshold | Precision | Recall | F1 | TP | FP | TN | FN |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0.50 | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| 0.55 | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| 0.60 | 1.0000 | 0.9200 | 0.9583 | 138 | 0 | 300 | 12 |
| 0.65 | 1.0000 | 0.8733 | 0.9324 | 131 | 0 | 300 | 19 |
| 0.70 | 1.0000 | 0.5467 | 0.7069 | 82 | 0 | 300 | 68 |
| 0.75 | 1.0000 | 0.4600 | 0.6301 | 69 | 0 | 300 | 81 |
| 0.80 | 1.0000 | 0.0267 | 0.0519 | 4 | 0 | 300 | 146 |
| 0.85–0.95 | 0.0000 | 0.0000 | 0.0000 | 0 | 0 | 300 | 150 |

Positive scores: min `0.5548`, max `0.8159`, mean `0.7176`, median `0.7146`,
P25 `0.6691`, P75 `0.7809`. Negative scores: min `0.1853`, max `0.4170`,
mean `0.2625`, median `0.2609`, P25 `0.2393`, P75 `0.2839`. Proxy overlap:
**none**. This clean gap is a property of the lexical proxy and synthetic
dataset, not evidence that real embeddings behave the same way.

Weight comparison at each configuration's best-F1 point: A and B both reach
precision/recall/F1 `1.0000` (at `0.55` and `0.60` respectively); C reaches
F1 `0.9796` with 6 false negatives; D reaches F1 `0.9474` with 15 false
negatives. There is no measured F1 advantage that justifies changing the
current weights. At the reference `0.70` threshold B has higher recall because
the higher embedding weight shifts proxy scores upward, not because it is
proven to generalise.

Provisional recommendation, **not applied**: keep `60/15/10/10/5`; if these
results survive real-embedding recalibration, use `HIGH >= 0.60`,
`REVIEW 0.55 - < 0.60`, `LOW < 0.55`. The current `0.85` HIGH threshold
recovers zero known positives under proxy scoring, so it must not be described
as validated. Production configuration remains unchanged until the remaining
real embeddings are generated and the evaluation is repeated.

Database boundaries:

- Hibernate runs with `ddl-auto=validate`; it never creates or alters schema.
- Flyway validates the existing V1–V6 history at startup. Migrations are
  copied from `database/migrations` into the build output; the source of truth
  remains unchanged.
- The backend maps `customers`, `products`, `record_embeddings`,
  `duplicate_pairs` and `duplicate_reviews`. `record_embeddings.embedding` is
  mapped as `float[]` through Hibernate's pgvector support.
- Controllers never talk to repositories directly and never expose entities.
- Embedding writes only change `record_embeddings`; customer rows are never
  modified. Superseded versions are deactivated, never deleted.

Spring AI's Ollama embedding model is configured for `nomic-embed-text`
(temporary, 768 dimensions). `EmbeddingService` pins the model on every call,
validates the returned dimension and finite values, and translates connection,
timeout and HTTP failures into explicit `503`/`502` responses. The model call
happens before the previous active embedding is deactivated, so a provider
outage leaves the last usable vector in place.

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

### 3.5 Ollama (implemented locally)

Ollama is not part of the current Compose file. It runs as a local installation
and exposes `nomic-embed-text` on port `11434`. The backend reaches it through
`OLLAMA_BASE_URL`; when the backend itself runs in Docker Desktop, use
`http://host.docker.internal:11434` instead of `localhost`. Batch size and HTTP
timeouts are configurable through `EMBEDDING_BATCH_SIZE`,
`OLLAMA_CONNECT_TIMEOUT` and `OLLAMA_READ_TIMEOUT`.

`nomic-embed-text` is temporary. The long-term target is `bge-m3` (1024
dimensions), which requires a future Flyway migration and re-embedding before
switching. `EMBEDDING_DIMENSIONS=768` keeps the schema, validator and active
model aligned.

## 4. Data flow (implemented through candidate retrieval; matching target)

```text
CSV import [implemented]; API import [target]
      |
      v
raw record ---> normalisation ---> canonical text + SHA-256 content hash
                                      |
                                      v
                    nomic-embed-text embedding (Ollama, temporary)
                                      |
                                      v
                    record_embeddings (PostgreSQL + pgvector)
                                      |
                                      v
                         nearest-neighbour candidates (HNSW cosine)
                                      |
                                      v
                 hybrid score (semantic + name/email/phone/address)
                                      |
                                      v
                         confidence band (HIGH/MEDIUM/LOW)
                                      |
                                      v
                     duplicate_pairs (PENDING -> review, target)
                                      |
                                      v
                     duplicate_reviews (append-only history, target)
                                      |
                                      v
                              React review UI (target)

Implemented today:  canonical text -> hash -> Ollama -> record_embeddings,
then read-only single-customer candidate retrieval with pgvector cosine
distance and hybrid scoring. Target from all-pairs extraction onward:
duplicate-pair persistence and review.
```

## 5. API conventions (implemented)

- Base path: `/api`.
- JSON only.
- OpenAPI/Swagger UI generated with Springdoc at `/v3/api-docs` and
  `/swagger-ui.html`.
- Errors use RFC 9457 `application/problem+json` with `title`, `detail`,
  `instance`, `timestamp` and `errors` (for validation failures).
- Pagination is explicit (`page`, `size`, `sort`); `size` is capped at 100 and
  sort fields are allow-listed per endpoint.
- Status values in `duplicate_pairs` are uppercase (`PENDING`, `CONFIRMED`,
  `REJECTED`, `SKIPPED`).

Implemented endpoints:

```text
GET  /api/health
GET  /api/customers
GET  /api/customers/{id}
GET  /api/products
GET  /api/products/{id}
GET  /api/duplicates?status=PENDING
GET  /api/duplicates/candidates/{customerId}?topK=10&minSimilarity=0.50
GET  /api/dashboard/stats
POST /api/embeddings/customers/{id}
POST /api/embeddings/customers/generate-all?batchSize=25&maxCustomers=10
GET  /api/embeddings/stats
```

The embedding `POST` endpoints are the only write endpoints. They insert or
update `record_embeddings` only and never change customer rows. A repeated call
for unchanged content returns `SKIPPED`; a superseded vector is marked
inactive rather than deleted. Candidate retrieval and hybrid scoring are a
read-only `GET` that never generates embeddings or persists duplicate pairs.
All-pairs extraction and review-write endpoints belong to later phases.

## 6. Configuration

| Variable | Purpose | Current default |
| --- | --- | --- |
| `POSTGRES_DB` | Database name | `dupdb` |
| `POSTGRES_USER` | Database user | `dup` |
| `POSTGRES_PASSWORD` | Database password | `dup` |
| `POSTGRES_PORT` | Host port for Postgres | `5432` |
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
| `DUPLICATE_EMBEDDING_WEIGHT` | Embedding similarity weight | `0.60` |
| `DUPLICATE_NAME_WEIGHT` | Name similarity weight | `0.15` |
| `DUPLICATE_EMAIL_WEIGHT` | Email similarity weight | `0.10` |
| `DUPLICATE_PHONE_WEIGHT` | Phone similarity weight | `0.10` |
| `DUPLICATE_ADDRESS_WEIGHT` | Address similarity weight | `0.05` |
| `DUPLICATE_HIGH_THRESHOLD` | HIGH confidence threshold (unchanged by Phase 5.3) | `0.85` |
| `DUPLICATE_MEDIUM_THRESHOLD` | MEDIUM confidence threshold (unchanged by Phase 5.3) | `0.70` |
| `CALIBRATION_ENABLED` | Enable the opt-in read-only calibration runner | `false` |
| `CALIBRATION_NEGATIVE_COUNT` | Deterministic negative-pair sample size | `300` |
| `CALIBRATION_SEED` | Fixed negative-sampling seed | `42` |
| `CALIBRATION_OUTPUT` | Calibration report output path | `target/calibration-report.md` |
| `OLLAMA_CONNECT_TIMEOUT` | Ollama connection timeout | `5s` |
| `OLLAMA_READ_TIMEOUT` | One embedding request timeout | `120s` |
| `BACKEND_PORT` | Backend API port | `8080` |
| `CORS_ALLOWED_ORIGINS` | Frontend origin | `http://localhost:5173` |
| `VITE_API_BASE_URL` | Future frontend API base | `http://localhost:8080/api` |

Copy `.env.example` to `.env` for local overrides. Never commit `.env`.

## 7. Quality strategy (implemented)

- JUnit 5 for unit, MVC slice and Spring integration tests.
- Mockito isolates the Ollama model in ordinary tests; provider failures are
  covered without requiring a live model.
- Repository and integration tests run against the real PostgreSQL/pgvector
  schema (`replace = NONE`) and roll back all writes. They require a live,
  pre-seeded database (950 customers plus real `nomic-embed-text` embeddings
  for the dataset-dependent evaluations); the live Ollama test is opt-in via
  `OLLAMA_INTEGRATION_TEST=true`.
- The database-independent suite contains 194 tests. The repository and
  integration tests additionally require a live, pre-seeded database, and 1
  opt-in live Ollama test verifies a real 768-dimensional vector.
- Generation tests cover skip, regenerate, reused versions, active-version
  uniqueness, duplicate hashes, persistence, repeated runs, provider failure
  and batch failure tracking.
- Candidate retrieval tests cover validation, missing customer/embedding,
  empty results, DTO mapping and, against real PostgreSQL/pgvector, cosine
  conversion, identical and orthogonal vectors, thresholds, ordering, `topK`,
  source exclusion, inactive/model exclusion and duplicate-row handling.
- Field similarity tests cover case/Unicode/whitespace/punctuation
  normalization, fuzzy name and address similarity, exact email and phone
  equality, Moroccan phone formats and every null/blank case.
- Hybrid scoring tests cover the weighted formula, all-zero/all-one signals,
  embedding clamping, confidence boundaries and invalid configuration. The
  integration test asserts a real calculated hybrid score and hybrid ordering
  using rolled-back PostgreSQL/pgvector data.
- Phase 5.3 tests cover metric calculations and zero denominators, `original_id`
  positive construction, deterministic negative sampling, self-pair and
  same-identity exclusion, weight validation, score distributions, the full
  threshold/weight sweep, report rendering and a read-only integration test
  against the real 950-customer dataset. The integration test asserts that no
  customer, embedding or duplicate-pair row count changes.
- The labelled seed dataset drives a read-only proxy calibration; real
  `nomic-embed-text` evaluation remains future work because only one production
  embedding exists.
- OpenAPI examples double as contract documentation for the frontend.

## 8. Explicit non-goals for this phase

- No all-pairs duplicate extraction, automatic matching or `duplicate_pairs`
  persistence.
- No production-model calibration: Phase 5.3 evaluates the architecture with
  deterministic proxy embeddings only. No threshold or weight is changed
  automatically.
- No review-write endpoints.
- No automatic or batch generation of embeddings for the remaining customers.
- No product embedding generation; the pipeline currently handles customers.
- No React application, routes or components.
- No authentication/authorization.
- No invented screenshots, metrics or "completed" features.

The backend currently exposes read endpoints over the existing seed data,
customer embedding generation, single-customer candidate retrieval, read-only
hybrid scoring, an opt-in read-only proxy calibration runner and the duplicate
review API (pair detail, confirm/reject/skip and append-only history).
All-pairs detection and pair persistence remain future work.

## 9. Delivery phases

1. **Initialisation** (complete) — repository structure, dataset and
   documentation.
2. **Database preparation** (complete) — Flyway migrations, generic embedding
   store, product extension point, pair/review integrity.
3. **Backend foundation** (complete) — Spring Boot skeleton, layered read API,
   PostgreSQL connectivity, Flyway/Hibernate validation, Swagger,
   unit/repository/controller tests.
4. **Embedding generation** (complete) — canonical text, SHA-256 hashing,
   Ollama `nomic-embed-text`, single/batch generation, persistence and
   versioning.
5. **Candidate retrieval** (complete, Phase 5.1) — read-only pgvector cosine
   similarity per customer, threshold/`topK` controls and integration tests.
6. **Hybrid duplicate scoring** (complete, Phase 5.2) — deterministic
   name/email/phone/address similarity, configurable weighted score,
   confidence bands, hybrid ordering and integration tests.
7. **Calibration and evaluation** (complete, Phase 5.3) — read-only evaluation
   against the 150 `original_id` positives and 300 deterministic assumed
   negatives, threshold/weight sweeps, metrics, distributions and a generated
   report. Uses proxy embeddings only; production-model calibration is not
   complete.
8. **Controlled batch embedding and all-pairs matching** (planned) — generate
   the remaining real embeddings, rerun calibration with `nomic-embed-text`,
   then implement controlled all-pairs extraction and `duplicate_pairs`
   persistence.
9. **Review API + UI** (implemented MVP) — pair details, confirm/reject/skip
   with append-only history and transactional status updates. React MVP provides
   dashboard, list, detail/review and detection pages.
10. **Controlled detection** (implemented) — `POST /api/duplicates/detect`
    supports DRY_RUN and guarded PERSIST (default disabled). PERSIST is
    synthetic-only/not production-authorized.
11. **Evaluation and hardening** (partial) — synthetic dry-run validated at 0.76
    (TP 95 / FP 0 / FN 55). External adjudicated validation still required.

