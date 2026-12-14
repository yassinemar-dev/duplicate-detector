# Smart Duplicate Detection System

[![Backend CI](https://github.com/yassinemar-dev/duplicate-detector/actions/workflows/ci.yml/badge.svg)](https://github.com/yassinemar-dev/duplicate-detector/actions/workflows/ci.yml)

End-of-studies project (PFE): a monorepo that demonstrates a human-in-the-loop duplicate detection workflow for customer records. The backend stores embeddings in PostgreSQL/pgvector, retrieves candidates with cosine similarity, scores them with a hybrid (semantic + deterministic) formula, and exposes a review API plus a small React UI.

> **Honest status (2026-12-14):** this is a working demo/MVP on a **synthetic** dataset. It is **not production-validated**. External/adjudicated validation remains `REQUIRES_EXTERNAL_VALIDATION`.

## What works

- PostgreSQL 16 + pgvector schema (Flyway V1–V6) with canonical pair uniqueness
- Synthetic dataset: 950 customers (800 originals + 150 seeded duplicates)
- Customer embedding generation via Ollama `nomic-embed-text` (768 dims), idempotent
- Candidate retrieval (pgvector cosine) + hybrid scoring (embedding + name/email/phone/address)
- Decision threshold `0.76` (owner policy Option 2, 2026-12-14): synthetic-only, avoids false positives, accepts lower recall
- Controlled detection endpoint (`DRY_RUN` / guarded `PERSIST`)
- Review workflow API: pair detail, confirm/reject/skip, append-only history, transactional status update
- Minimal API-key guard for mutating endpoints (`X-API-Key`)
- React + TypeScript + Vite + Tailwind MVP frontend
- Docker Compose for db/flyway/backend
- 209 DB-independent tests (unit + MVC slice) passing; DB integration tests exist but require a live pre-seeded DB

## Architecture (summary)

```text
customers -> canonical text -> Ollama embedding (768) -> record_embeddings (pgvector HNSW)
      -> candidate retrieval (cosine) -> hybrid score -> confidence band
      -> controlled detect (DRY_RUN/PERSIST guarded) -> duplicate_pairs (PENDING)
      -> human review (confirm/reject/skip) -> duplicate_reviews (append-only) + pair status
```

Details: [`docs/architecture.md`](docs/architecture.md). DB details: [`database/README.md`](database/README.md).

## Quickstart (local demo)

Prereqs: Docker, Java 21, Node 18+, Ollama (`nomic-embed-text`) for embedding generation.

```bash
# 1) DB + migrations + dataset (idempotent, non-destructive)
./scripts/demo_setup.sh

# 2) Backend
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# 3) Frontend
cd frontend
npm install
npm run dev
```

- API: http://localhost:8080
- Swagger: http://localhost:8080/swagger-ui.html
- UI: http://localhost:5173

If embeddings are missing, generate them (idempotent):

```bash
ollama pull nomic-embed-text
curl -s -X POST 'http://localhost:8080/api/embeddings/customers/generate-all?batchSize=25' | jq
```

Demo script: [`docs/DEMO.md`](docs/DEMO.md).

## Docker

```bash
docker compose up -d --build db flyway backend
curl -s http://localhost:8080/api/health
```

The backend image is built from `backend/Dockerfile` (repo-root build context). `OLLAMA_BASE_URL` defaults to `http://host.docker.internal:11434`.

## Key endpoints

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/health` | DB/Flyway health |
| GET | `/api/customers` | paginated |
| GET | `/api/customers/{id}` | detail |
| GET | `/api/dashboard/stats` | counts |
| POST | `/api/embeddings/customers/{id}` | generate/skip/reuse (mutating) |
| POST | `/api/embeddings/customers/generate-all` | batch (mutating) |
| GET | `/api/embeddings/stats` | coverage |
| GET | `/api/duplicates` | paginated, optional `status` |
| GET | `/api/duplicates/candidates/{customerId}` | read-only hybrid candidates |
| POST | `/api/duplicates/detect?mode=DRY_RUN\|PERSIST` | controlled detect (mutating; PERSIST guarded) |
| GET | `/api/duplicates/{id}` | pair detail (both sides) |
| POST | `/api/duplicates/{id}/reviews` | append review + update status (mutating) |
| GET | `/api/duplicates/{id}/reviews` | append-only history |

Mutating endpoints require `X-API-Key` when `API_KEY` is configured. When `API_KEY` is empty, mutating calls are allowed only on the `local` Spring profile.

## Tests

```bash
cd backend
./mvnw -B test \
  -Dtest='!*IntegrationTest,!*RepositoryTest,!Phase644GapAnalysisTest,!ExternalValidationPacketGenerationTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
```

Current DB-independent result: **209 tests, 0 failures, 0 errors, 0 skipped**.

DB-dependent integration tests require a live pre-seeded PostgreSQL/pgvector DB (950 customers + real embeddings). No Testcontainers.

## Honest limitations

- **Synthetic-only validation.** The 0.76 threshold was validated on the synthetic labelled set (TP 95 / FP 0 / FN 55). Not production-authorized.
- **External validation required.** `REQUIRES_EXTERNAL_VALIDATION` (see `docs/duplicate-validation-readiness.md`).
- **Proxy-calibration caveat.** Earlier calibration used proxy embeddings; real-model calibration is limited.
- **No real production auth.** API key is a demo guard, not user auth/RBAC.
- **No full all-pairs bulk workflow/productization.** Detection is controlled/paged.
- **No frontend CI/tests** (kept out of scope for the deadline).
- **Local embedding model.** `nomic-embed-text` (768 dims) is temporary; `bge-m3` (1024) would require a migration.

## Docs

- [`docs/architecture.md`](docs/architecture.md)
- [`docs/DEMO.md`](docs/DEMO.md)
- [`docs/PRESENTATION_FACTS.md`](docs/PRESENTATION_FACTS.md)
- [`backend/README.md`](backend/README.md)
- [`database/README.md`](database/README.md)
- [`PROJECT_REPORT.md`](PROJECT_REPORT.md)
