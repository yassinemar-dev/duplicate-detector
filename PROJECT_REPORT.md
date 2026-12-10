# PROJECT_REPORT — mzn (Smart Duplicate Detection System)

> **Scope / audit mode:** Read-only technical audit based on repository contents, git metadata, and source/config files present in this workspace. No project files were modified except creating this report.
> **Project name note:** The user requested an audit for “mzn”. The workspace folder is `duplicate-detector` and the README title is “Smart Duplicate Detection System”; this report covers the codebase found at this repository root.
> **Audit date:** 2026-12-09 (workspace local date).

## 1. Project Overview

- **What it is:** An academic backend/system for detecting duplicate or highly similar customer (and future product/business) records using embeddings + pgvector candidate retrieval + deterministic/hybrid similarity scoring.
- **Current implemented state (evidence-based):** PostgreSQL/pgvector schema managed by Flyway migrations (V1–V6), synthetic customer dataset (950 rows) + loader scripts, Spring Boot REST read API, customer embedding generation (Ollama `nomic-embed-text`, 768 dims), pgvector candidate retrieval, read-only hybrid duplicate scoring, and read-only calibration/analysis tooling (Phase 5.3 / decision analysis / guardrail validation / external-validation prep artifacts present in working tree).
- **Not implemented / not productized:** Frontend UI (placeholder only), automatic all-pairs matching/persistence workflow as a normal API flow, duplicate review actions API, authentication/authorization, production deployment manifests/CI, real external validation dataset adjudication.
- **Domain model (implemented/planned):** customers, products (schema present, empty), record embeddings, duplicate pairs, duplicate reviews; duplicate groups intentionally deferred.

## 2. Tech Stack (versions from package/config files)

| Area | Technology | Version / evidence | Notes |
|---|---|---|---|
| Language (backend) | Java | `21` (`backend/pom.xml` `<java.version>21`) | Spring Boot app under `backend/` |
| Backend framework | Spring Boot | `3.5.16` (`spring-boot-starter-parent`) | Maven project |
| AI/embeddings integration | Spring AI (Ollama starter + BOM) | `1.1.8` (`spring-ai.version`) | `spring-ai-starter-model-ollama` |
| API docs | springdoc-openapi (Swagger UI) | `2.8.17` (`springdoc.version`) | OpenAPI config present |
| Build tool | Maven | Maven Wrapper present (`backend/mvnw`, `.mvn/wrapper/*`) | Wrapper scripts committed in working tree; Maven distribution version not pinned in a checked-in wrapper properties file visible except wrapper scripts (UNKNOWN exact wrapper distribution version) |
| DB | PostgreSQL + pgvector | Docker image `pgvector/pgvector:pg16` (`docker-compose.yml`) | Local default DB name/user/password `dupdb/dup/dup` in compose/.env.example |
| Migrations | Flyway | Docker image `flyway/flyway:10-alpine` for CLI; Spring Flyway enabled; Flyway core/postgres deps in pom | Schema source: `database/migrations/V1..V6` |
| ORM / DB access | Spring Data JPA + Hibernate + JDBC | Hibernate via Spring Boot 3.5; `hibernate-vector` `6.6.48.Final`; PostgreSQL driver managed by Boot | `ddl-auto=validate` |
| Connection pool | HikariCP | Spring Boot managed (default) | Configured via `application.yml` |
| Testing | JUnit 5, Mockito, Spring Boot Test | Spring Boot managed | Unit and MVC slice tests run without a database; integration tests need a live, pre-seeded PostgreSQL/pgvector DB (950 customers + real `nomic-embed-text` embeddings); live Ollama test is opt-in via `OLLAMA_INTEGRATION_TEST=true` |
| Python tooling | Python script + Faker | `Faker>=33.0.0` (`scripts/requirements.txt`) | Dataset generation only |
| Frontend (planned) | React + TypeScript + Vite + Tailwind + shadcn/ui + React Router + TanStack Query | **No package.json / no implementation** (only `frontend/README.md`) | Placeholder |
| Container/orchestration | Docker Compose | Compose file present (no `version:` key; modern Compose format) | Services: `db`, `flyway` |
| CI/CD | UNKNOWN | No `.github/workflows`, no Jenkinsfile, no CI config found | Manual/local commands only |

## 3. Folder Structure (2-3 levels) + role

```text
.
├── README.md                         # Project overview, status, run/verification instructions
├── PROJECT_REPORT.md                 # This audit report (generated)
├── docker-compose.yml                # Local Postgres+pgvector and Flyway runner services
├── .env.example                      # Safe local env var template (no secrets)
├── .gitignore                        # Ignore rules (env, venv, build outputs, IDE, logs)
├── backend/                          # Spring Boot API (main implemented application)
│   ├── pom.xml                       # Maven build, Java 21, Spring Boot/AI deps
│   ├── mvnw / mvnw.cmd / .mvn/       # Maven wrapper
│   ├── README.md                     # Backend-specific run/API/config notes
│   └── src/
│       ├── main/java/com/smartdup/   # Application code (layered packages)
│       ├── main/resources/           # `application.yml`, local profile config
│       └── test/java/com/smartdup/   # Unit/integration/analysis tests
├── database/                         # DB bootstrap + migration docs
│   ├── init.sql                      # Extension bootstrap only (`pgvector`)
│   ├── migrations/                   # Flyway SQL migrations V1..V6 (schema source of truth)
│   └── README.md                     # Schema/migration/verification docs
├── datasets/                         # Synthetic data + dataset docs
│   ├── customers.csv                 # 950-row synthetic customer dataset (ground truth)
│   └── README.md                     # Dataset schema/checksum/loading notes
├── docs/                             # Architecture + phase reports/evidence
│   ├── architecture.md               # Target/actual architecture and flows
│   ├── *-report.md / *analysis*.md   # Calibration/recall/decision/persistence/guardrail reports
│   ├── duplicate-decision-analysis-evidence/ # JSON/CSV evidence artifacts
│   └── external-validation/          # Phase 6.4.x protocol/templates/reports (working-tree docs)
├── frontend/                         # Placeholder only (not implemented)
│   └── README.md                     # Planned React/Vite structure
└── scripts/                          # Data generation and DB load/migrate helpers
    ├── generate_data.py              # Reproducible synthetic dataset generator
    ├── load_data.sh                  # Non-destructive CSV loader (applies migrations first)
    ├── migrate.sh                    # Flyway migrate wrapper
    └── requirements.txt              # Python dependency (Faker)
```

## 4. Architecture / Data Flow / Entry Points / Routes / Models

### 4.1 Architecture style

- **Monorepo** with separate concerns: `backend/`, `database/`, `datasets/`, `scripts/`, `docs/`, `frontend/` placeholder.
- **Backend layering (Spring Boot):** `controller -> service -> repository -> entity/mapper/dto`; controllers do not return JPA entities. Global RFC 9457 error handling via `@RestControllerAdvice`.
- **Schema management:** Flyway owns DDL (`database/migrations` copied into backend build via Maven resource config). Hibernate `ddl-auto=validate` (no runtime schema mutation).
- **Embedding/search design:** canonical text built from customer fields -> SHA-256 content hash -> Ollama embedding (`nomic-embed-text`, 768 dims) stored in `record_embeddings` (pgvector). Candidate retrieval uses SQL/pgvector cosine distance (`<=>`) in DB; hybrid score combines semantic + deterministic field similarities.

### 4.2 Runtime/data flow (implemented)

1. **DB bootstrap/migration:** `docker compose up -d db` + `./scripts/migrate.sh` (Flyway) creates/validates schema.
2. **Dataset load:** `./scripts/load_data.sh` copies `datasets/customers.csv` into temp table and inserts missing IDs only (non-destructive).
3. **Read API flow:** HTTP request -> validation/pagination allow-list -> service (`@Transactional(readOnly=true)` where used) -> JPA/JDBC repository -> mapper -> DTO response.
4. **Embedding generation flow (single customer):** `POST /api/embeddings/customers/{id}` -> load customer -> canonical text/hash -> check active/stored hash -> `SKIPPED` or `REUSED` or call Ollama -> validate dimensions/finite values -> deactivate previous active row -> persist new active `record_embeddings` row.
5. **Batch embedding flow:** `POST /api/embeddings/customers/generate-all` pages customers and delegates per-customer generation; failures are captured per record (no whole-batch rollback).
6. **Candidate retrieval + hybrid scoring flow:** `GET /api/duplicates/candidates/{customerId}` -> validate params -> ensure source embedding exists -> pgvector SQL finds top active same-model neighbors (distance/similarity filter) -> load customer records -> compute field similarities + weighted hybrid score/confidence -> return ranked candidates.
7. **Offline/controlled analysis flows (code present):** calibration runner (opt-in), candidate recall evaluation, duplicate decision analysis, guardrail validation, persistence evaluation/persist workflow services and related tests/artifacts. These are not exposed as normal public “run everything” product endpoints.

### 4.3 Entry points

- **Backend app entry point:** `backend/src/main/java/com/smartdup/SmartDupApplication.java` (`@SpringBootApplication`, enables `DuplicateScoringProperties`, `DuplicatePersistenceProperties`).
- **DB migration entry point (local):** `scripts/migrate.sh` (`docker compose run --rm flyway migrate`).
- **Data load entry point (local):** `scripts/load_data.sh` (runs migrations then `psql \copy` + insert-missing).
- **Dataset generation entry point:** `scripts/generate_data.py`.
- **API runtime:** Spring Boot on port `8080` by default (`BACKEND_PORT`).

### 4.4 HTTP routes (implemented controllers)

Base path: `/api`

| Method | Path | Controller | Purpose / key params |
|---|---|---|---|
| GET | `/api/health` | `HealthController` | App + DB connectivity + latest Flyway version (`UP`/`DOWN` semantics) |
| GET | `/api/customers` | `CustomerController` | Paginated customers (`page,size,sort`) |
| GET | `/api/customers/{id}` | `CustomerController` | Customer by ID |
| GET | `/api/products` | `ProductController` | Paginated products (`page,size,sort`) |
| GET | `/api/products/{id}` | `ProductController` | Product by ID |
| GET | `/api/duplicates` | `DuplicateController` | Paginated duplicate pairs (`status` optional) |
| GET | `/api/duplicates/candidates/{customerId}` | `DuplicateController` | Read-only candidate retrieval + hybrid scoring (`topK`, `minSimilarity`) |
| GET | `/api/dashboard/stats` | `DashboardController` | Aggregate counters |
| POST | `/api/embeddings/customers/{id}` | `EmbeddingController` | Generate/reuse/skip one customer embedding |
| POST | `/api/embeddings/customers/generate-all` | `EmbeddingController` | Batch embedding generation (`batchSize`, `maxCustomers`) |
| GET | `/api/embeddings/stats` | `EmbeddingController` | Embedding coverage/model stats |

**No API routes found for:** duplicate review decisions, auth, product embedding generation endpoint, all-pairs matching trigger endpoint.

### 4.5 Data models (DB/entities)

| Table / Entity | Key fields (summary) | Notes |
|---|---|---|
| `customers` / `Customer` | `id`, `full_name`, `email`, `phone`, `address`, `city`, `is_seed_duplicate`, `original_id`, timestamps | Seed duplicate ground-truth fields retained; contact/consistency constraints added by migrations |
| `products` / `Product` | `id`, `sku`, `name`, `description`, `brand`, `category`, `price`, `currency`, `is_active`, timestamps | Future extension; currently empty |
| `record_embeddings` / `RecordEmbedding` | owner (`customer_id` or `product_id`), `model`, `dimensions`, `content_hash`, `entity_version`, `is_active`, `embedding vector(768)`, `created_at` | Canonical embedding store; HNSW cosine index; one active vector per record/model |
| `duplicate_pairs` / `DuplicatePair` | customer or product pair IDs, `similarity`, `status`, timestamps | Canonical A-B/B-A uniqueness; status check (`PENDING/CONFIRMED/REJECTED/SKIPPED`) |
| `duplicate_reviews` / `DuplicateReview` | `duplicate_pair_id`, `reviewer`, `decision`, `comment`, `created_at` | Append-only review history table/model; no controller/service write API found |

**Migration history (schema):** V1 baseline customers/duplicate_pairs; V2 products + record_embeddings + HNSW; V3 hardening/constraints/canonical pair uniqueness; V4 duplicate_reviews; V5 retire legacy `customers.embedding`; V6 switch vector to 768 dims for `nomic-embed-text`.

## 5. Features (status table)

| Feature | Status | Evidence (files) | Notes |
|---|---|---|---|
| Dockerized local Postgres+pgvector + Flyway runner | Done | `docker-compose.yml`, `database/init.sql`, `scripts/migrate.sh` | Local dev oriented; no app container |
| Versioned schema migrations (V1-V6) | Done | `database/migrations/*.sql`, `database/README.md` | V6 sets `vector(768)` for `nomic-embed-text` |
| Reproducible synthetic dataset generation | Done | `scripts/generate_data.py`, `datasets/customers.csv`, `datasets/README.md` | Fixed seed/checksum documented |
| Non-destructive dataset loading | Done | `scripts/load_data.sh` | Inserts missing IDs only; preserves existing rows |
| Health endpoint (DB + Flyway version) | Done | `HealthController.java`, `HealthService.java` | Returns `UP`/`DOWN` |
| Customer read API (list/get) | Done | `CustomerController.java`, `CustomerService.java`, `CustomerRepository.java` | Pagination/sort allow-list |
| Product read API (list/get) | Done | `ProductController.java`, `ProductService.java` | Table exists; dataset currently empty |
| Duplicate pair read API (list/filter by status) | Done | `DuplicateController.java`, `DuplicateService.java`, `DuplicatePairRepository.java` | Read-only listing |
| Dashboard aggregate stats API | Done | `DashboardController.java`, `DashboardService.java` | Live aggregate counts |
| Customer embedding generation (single) | Done | `EmbeddingController.java`, `EmbeddingGenerationService.java`, `TextRepresentationBuilder.java`, `ContentHashService.java`, `OllamaEmbeddingClient.java` | `GENERATED/SKIPPED/REUSED` behavior |
| Batch embedding generation | Done | `EmbeddingBatchService.java`, `EmbeddingController.java` | Per-record failure isolation |
| Embedding stats API | Done | `EmbeddingStatsService.java`, `EmbeddingController.java` | Coverage/model counts |
| pgvector candidate retrieval (read-only) | Done | `CandidateEmbeddingRepository*.java`, `CandidateRetrievalService.java` | Parameterized SQL, same-model/active filters, topK/minSimilarity |
| Hybrid duplicate scoring (read-only) | Done | `HybridDuplicateScoringService.java`, `FieldSimilarityService.java`, `DuplicateScoringProperties.java` | Configurable weights/thresholds validated at startup |
| Calibration/evaluation tooling (proxy embeddings) | Partial / internal tool | `backend/src/main/java/com/smartdup/calibration/*`, `docs/calibration-report.md` | Opt-in runner (`app.calibration.enabled`); proxy embeddings, not production-model calibration |
| Candidate recall / decision analysis / guardrail validation tooling | Partial / internal analysis | `candidaterecall/*`, `duplicatepersistence/*`, `guardrailvalidation/*`, `docs/*report*.md` | Evidence/docs present; not a user-facing product workflow |
| Duplicate pair persistence workflow (controlled) | Partial / internal | `duplicatepersistence/DuplicatePersistenceService.java`, config, docs | Code exists; no REST endpoint; operational use constrained by phase rules |
| Duplicate review workflow (API) | Missing | `DuplicateReview` entity/repo exists; no controller/service endpoints | Table/model exists only |
| Product embedding / product duplicate detection | Missing | `Product`/`RecordEmbedding` support product_id in schema; no product embedding endpoints/flow | Schema-ready only |
| Frontend app | Missing (placeholder) | `frontend/README.md` only | No build/package/app code |
| Auth/security (real) | Missing | No Spring Security config/controllers found | CORS config only |
| CI/CD & deployment manifests | Missing | No `.github/`, no Dockerfile, no k8s/terraform | Local scripts + compose only |

## 6. Config / Env Vars (names only) + Install/Run/Build/Test/Deploy commands

### 6.1 Environment variables (names only; values not reproduced)

**From `.env.example` / compose / application config:**
- Database: `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_POOL_MAX_SIZE`, `DB_POOL_MIN_IDLE`, `DB_CONNECTION_TIMEOUT_MS`, `DB_IDLE_TIMEOUT_MS`, `DB_MAX_LIFETIME_MS`
- Flyway: `FLYWAY_BASELINE_VERSION`
- Ollama/embeddings: `OLLAMA_BASE_URL`, `OLLAMA_EMBEDDING_MODEL`, `EMBEDDING_DIMENSIONS`, `EMBEDDING_BATCH_SIZE`, `OLLAMA_CONNECT_TIMEOUT`, `OLLAMA_READ_TIMEOUT`
- Backend/runtime: `BACKEND_PORT`, `CORS_ALLOWED_ORIGINS`
- Duplicate scoring: `DUPLICATE_EMBEDDING_WEIGHT`, `DUPLICATE_NAME_WEIGHT`, `DUPLICATE_EMAIL_WEIGHT`, `DUPLICATE_PHONE_WEIGHT`, `DUPLICATE_ADDRESS_WEIGHT`, `DUPLICATE_HIGH_THRESHOLD`, `DUPLICATE_MEDIUM_THRESHOLD`
- Duplicate persistence decision: `DUPLICATE_DECISION_THRESHOLD`, `DUPLICATE_PERSISTENCE_TOP_K`, `DUPLICATE_PERSISTENCE_MIN_SIMILARITY`
- Calibration runner: `CALIBRATION_ENABLED`, `CALIBRATION_NEGATIVE_COUNT`, `CALIBRATION_SEED`, `CALIBRATION_OUTPUT`

**Secrets handling note:** `.env.example` contains local-safe defaults only; `.env`/`.env.*` are gitignored. No secret values are reported here.

### 6.2 Install / run / build / test / deploy commands (from repo docs/config)

**Prereqs (local):** Docker (Compose), Java 21 for local Maven runs (or Docker Maven image), Python 3 for dataset generation (optional), Ollama for embedding generation endpoints.

```bash
# 1) Start DB
docker compose up -d db

# 2) Apply migrations
./scripts/migrate.sh
# (equivalent) docker compose run --rm flyway migrate

# 3) Generate dataset (optional; CSV already present)
python3 -m pip install -r scripts/requirements.txt
python3 scripts/generate_data.py

# 4) Load dataset (non-destructive; runs migrations first)
./scripts/load_data.sh

# 5) Run backend (from backend/)
cd backend
./mvnw spring-boot:run
# optional local profile
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# 6) Run backend without local JDK 21 (from repo root; see backend/README)
docker run --rm --network duplicate-detector_default \
  -e DB_URL=jdbc:postgresql://db:5432/dupdb \
  -e DB_USERNAME=dup -e DB_PASSWORD=dup \
  -e OLLAMA_BASE_URL=http://host.docker.internal:11434 \
  -p 8080:8080 \
  -v "$PWD":/workspace -w /workspace/backend \
  maven:3.9-eclipse-temurin-21 \
  mvn spring-boot:run

# 7) Build jar
cd backend
./mvnw clean package

# 8) Run jar
java -jar backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar

# 9) Tests (backend)
cd backend
./mvnw clean test

# 10) Package without tests
cd backend
./mvnw -B -DskipTests package
```

**Deploy commands:** UNKNOWN (no deployment scripts/manifests/CI pipeline found).

## 7. Git History (complete) + branch/status/remote

### 7.1 Remote / branch / working tree status

- **Remotes:** none configured (`git remote -v` returned empty).
- **Current branch:** `master`
- **Working tree:** dirty (22 changed/untracked entries at audit time). This includes modified docs/env example and untracked backend code/migrations/docs/analysis artifacts (notably Phase 6.4.x external-validation docs and backend implementation/test files).

### 7.2 Full commit history (all commits on all refs)

Only **1 commit** exists in the repository (`git log --all`).

| Hash | Date | Author | Message | 1-2 sentence explanation |
|---|---|---|---|---|
| `3accbe5a4f7e0998615a624267f7c6561de51593` | 2026-11-04 | yassineyassinne27@gmail.com | chore: complete database architecture and migrations | Initial monorepo bootstrap commit: adds Docker Compose + Postgres/pgvector init, Flyway baseline migrations V1-V5, synthetic customer dataset (950 rows), Python generator/loader/migrate scripts, and initial README/docs scaffolding (backend/frontend/database/datasets/architecture). This established the schema/data foundation before the currently-uncommitted backend/API/embedding/scoring work present in the working tree. |

### 7.3 History grouped into phases (inferred)

| Phase | Commits | What happened |
|---|---|---|
| Phase 0 — Initial foundation (committed) | `3accbe5` | Repo scaffold, DB schema/migrations V1-V5, dataset + scripts, architecture/docs baseline. |
| Phase 1+ — Backend/embedding/scoring/validation work (uncommitted working tree) | *none committed* | Large untracked/modified set: Spring Boot backend (`backend/src`, `pom.xml`, Maven wrapper), V6 migration, calibration/decision/persistence/guardrail/external-validation code and docs. These changes are not captured in git history yet, so provenance/order is UNKNOWN from git alone. |

## 8. Code Quality / Risks

### 8.1 Strengths observed

- Clear layered backend structure and DTO mapping (controllers not exposing entities directly).
- Schema discipline: Flyway migrations + `ddl-auto=validate`; migration docs emphasize immutability.
- Defensive config validation (`DuplicateScoringProperties`, `DuplicatePersistenceProperties`) fails fast on invalid weights/thresholds.
- Read-only retrieval/scoring path uses parameterized SQL for pgvector lookup.
- Embedding generation handles `SKIPPED/REUSED/GENERATED` and validates embedding dimensions/finite values.
- Non-destructive data loader preserves existing rows (`ON CONFLICT DO NOTHING`).
- Tests exist across controller/service/repository/calibration/analysis areas. Database-independent unit and MVC slice tests pass without a database (166 tests verified for the CI exclusion set); integration tests require a live, pre-seeded PostgreSQL/pgvector database (950 customers plus real `nomic-embed-text` embeddings). The live Ollama integration test is opt-in via `OLLAMA_INTEGRATION_TEST=true`.

### 8.2 Risks / issues

| Risk | Severity | Evidence | Impact |
|---|---|---|---|
| Dirty working tree with substantial uncommitted work | P0 | `git status` shows 22 modified/untracked items incl. backend code and docs | Hard to reproduce/audit exact release state; risk of losing work or mixing phases |
| No remote / no CI / no tagged releases | P1 | `git remote -v` empty; no `.github/` or CI files | No automated verification, review gate, or deployment traceability |
| Frontend not implemented despite roadmap in README | P1 | `frontend/README.md` placeholder only; no package/app files | Product is API-only; no reviewer workflow UI |
| No auth/authz on API | P1 | No security config/controllers; CORS only (`WebConfig`) | Unsafe for non-local deployment; mutation endpoints (embedding generation) exposed if deployed |
| Embedding generation endpoints mutate state and depend on external Ollama | P1 | `POST /api/embeddings/*`, `OllamaEmbeddingClient` | Operational coupling; availability/cost/latency risk; needs access control/rate limiting |
| Duplicate review persistence/workflow incomplete | P1 | `duplicate_reviews` table/entity exists but no review API | Human-in-the-loop decision capture not available via API |
| Product dedup not implemented end-to-end | P2 | Product schema exists; no product embedding/matching endpoints | Future extension incomplete; docs may over-promise if read quickly |
| Potential config/documentation drift | P2 | `.env.example` and `README.md` modified in working tree; README content very detailed/evolving | Onboarding confusion; environment mismatch risk |
| No containerized backend/deploy artifact | P2 | No `Dockerfile`, no compose service for backend | Manual runtime setup; environment inconsistencies |
| External validation blocked by data governance/evidence constraints | P1 (project milestone risk) | `docs/external-validation/phase-6.4.6-report.md` status `WAITING_FOR_AUTHORIZED_DATASET` | Cannot credibly validate on external/non-synthetic data; Phase 6.5 blocked |
| "Calibration" can be misinterpreted | P2 | Calibration uses proxy embeddings (documented in code/docs) | Risk of overstating model quality if reports are read out of context |

## 9. Prioritized TODO (P0/P1/P2) with effort

Effort scale: **S** (<=0.5 day), **M** (1-2 days), **L** (3-5 days), **XL** (>1 week).

| Priority | TODO | Why | Effort | Dependencies / notes |
|---|---|---|---|---|
| P0 | Commit/split the current uncommitted work into coherent, reviewable commits (schema/backend/docs/tests) | Preserve provenance and make audit/repro possible | M | Requires owner decision on commit boundaries; do not mix unrelated phase artifacts |
| P0 | Add CI (build + tests + formatting/checks) on push/PR | Prevent regressions; current repo has no automated gate | M | Need GitHub/GitLab remote first |
| P1 | Define and document a release/runbook baseline (exact commands, env, expected DB state, model setup) | Reduce setup ambiguity across Docker/JDK/Ollama | S | Use existing README sections; keep env names only |
| P1 | Add minimal API security for mutating endpoints (at least local profile guard/token/basic auth) | Protect embedding generation/persistence actions from unintended use | M | Must not break local dev; depends on deployment target |
| P1 | Implement duplicate review API (list pending pair details + submit confirm/reject/skip + audit history) | Complete human-in-the-loop workflow promised by schema | L | Uses existing `duplicate_pairs`/`duplicate_reviews`; needs transaction/design decisions |
| P1 | Add backend Dockerfile + compose service (optional profile) | Reproducible deployment/local startup | M | Coordinate with existing `db`/`flyway` services and Ollama connectivity |
| P1 | Resolve external-validation data blocker (authorized dataset intake + profiling) | Needed for credible external validation before Phase 6.5 | XL | Legal/provenance/PII constraints; follow `docs/external-validation/phase-6.4.6-*` |
| P2 | Implement frontend MVP (review queue + pair detail + candidate view) | Make system usable by reviewers | XL | Backend review endpoints and stable API contract needed |
| P2 | Add product embedding/matching vertical slice | Schema already prepared; expands scope beyond customers | L | Define canonical product text/scoring rules |
| P2 | Add observability/ops hardening (structured metrics, request tracing, rate limiting) | Production readiness | M | Especially for Ollama calls and batch jobs |
| P2 | Clean up documentation drift and mark experimental/internal scripts clearly | Avoid misinterpretation of proxy-calibration vs real-model validation | S | Keep Phase 6.4.x guardrail/protocol docs aligned |

## 10. CEO Summary (max 10 lines)

1. **mzn / Smart Duplicate Detection System** is a working backend-first prototype for duplicate customer detection (Spring Boot + Postgres/pgvector + Ollama embeddings).
2. Core plumbing exists: migrations, synthetic dataset (950 rows), read APIs, embedding generation, pgvector retrieval, and hybrid scoring.
3. The repo is **not production-ready**: no frontend, no auth, no CI/CD, no deployment packaging.
4. Only **1 git commit** exists; most backend/validation work is currently **uncommitted** in a dirty working tree (major provenance risk).
5. Schema and code show good engineering discipline (Flyway, validation, layered design, tests present).
6. Duplicate-review workflow is incomplete (DB/model exists, but no review API).
7. Matching quality is **not externally validated**; external dataset intake is blocked pending authorized data/provenance.
8. Current "calibration" evidence includes proxy-embedding analysis and must not be marketed as real-model production calibration.
9. Nearest-term priorities: commit/split work, add CI, secure mutating endpoints, and finish review workflow API.
10. Best next business step: run a controlled internal pilot on authorized real data after governance + validation gate passes.

## Questions for the owner (UNKNOWN / needs confirmation)

- Is “mzn” the intended product/repo name, or should this repo be renamed/rebranded from `duplicate-detector` / “Smart Duplicate Detection System”?
- Which uncommitted changes are approved for commit (backend implementation, V6, Phase 6.4.x docs/artifacts), and what is the desired commit/branch strategy?
- What is the target deployment environment (local only, internal server, cloud) and security model (authn/authz requirements)?
- Is there an authorized external dataset available now for Phase 6.4.6 profiling/validation, with provenance/license/checksum?
- Should the project prioritize reviewer UI next, or API hardening + review endpoints first?
- Is the temporary embedding model (`nomic-embed-text`, 768d) acceptable for the next milestone, or is migration back to `bge-m3` (1024d) planned?
