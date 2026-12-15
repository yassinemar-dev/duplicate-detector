# Presentation Facts (one-page)

**Project:** Smart Duplicate Detection System (PFE)  
**Date:** 2026-12-14  
**Status:** Demo/MVP on synthetic data — **not production-authorized** (`REQUIRES_EXTERNAL_VALIDATION`)

## Problem

Duplicate customer records (typos, name variants, email/phone/address changes) pollute CRM/data workflows. The system detects probable duplicates and routes them to a human reviewer.

## Approach

- Canonical text built from customer fields
- Embedding via Ollama `nomic-embed-text` (768 dimensions) stored in PostgreSQL/pgvector (HNSW cosine index)
- Candidate retrieval by cosine similarity (`topK=50`, `minSimilarity=0.50`)
- Hybrid score = embedding + deterministic name/email/phone/address similarities (weights 0.60/0.15/0.10/0.10/0.05)
- Controlled detect (DRY_RUN or guarded PERSIST) creates `PENDING` duplicate pairs
- Human review (Confirm/Reject/Skip) appends immutable history and updates pair status transactionally

## Key numbers (verified from repo/reports/commands)

| Metric | Value | Source |
| --- | --- | --- |
| Customers | 950 (800 originals + 150 seeded duplicates) | dataset / README |
| Labelled duplicate relationships | 150 (`original_id`) | reports |
| Active embeddings (nomic-embed-text, 768) | 950 | DB dry-run / embedding stats |
| Raw candidate rows (topK=50, minSim=0.50) | 47,500 | `docs/duplicate-validation-readiness.md` |
| Canonical unordered candidate pairs | 32,817 | `docs/duplicate-validation-readiness.md` |
| Decision threshold (active default) | 0.76 | owner policy Option 2 (2026-12-14) |
| Dry-run @ 0.76 (synthetic) | qualifying 95, TP 95, FP 0, FN 55 | `backend/target/duplicate-persistence-dry-run-076.md` (2026-12-14) |
| Precision @ 0.76 (synthetic) | 1.0000 | same |
| Recall @ 0.76 (synthetic) | 0.6333 | same |
| F1 @ 0.76 (synthetic) | 0.7755 | same |
| Dry-run @ 0.70 (earlier, not used) | qualifying 195, TP 136, FP 59, FN 14 | `docs/duplicate-persistence-report.md` |
| DB-independent tests | 210 pass, 0 fail, 0 skip | `docs/evidence/test-unit.log` |
| Test inventory | 54 classes, 230 test methods (227 `@Test` + 3 `@ParameterizedTest`) | `docs/evidence/test-inventory.md` |
| API e2e smoke | 55 checks pass, 0 fail, 15/15 endpoint mappings | `docs/evidence/e2e-smoke.log` |
| Commits | 32 | `git rev-list --count HEAD` (after this fact sheet commit) |
| API endpoints (controller mappings) | 15 | code scan / e2e log |
| Candidate retrieval, one customer (avg of 20) | 0.0347 s | `docs/evidence/metrics.md` |
| Full DRY_RUN, 950 customers (5 pages) | 16.363 s | `docs/evidence/metrics.md` |
| Full PERSIST, 950 customers (5 pages) | 17.932 s | `docs/evidence/metrics.md` |

## Architecture (implemented)

- Java 21 / Spring Boot 3.5 backend (layered: controller/service/repo/DTO)
- PostgreSQL 16 + pgvector + Flyway migrations
- React + TypeScript + Vite + Tailwind frontend MVP
- Docker Compose (db + flyway + backend)
- GitHub Actions CI (DB-independent tests)

## API surface

- Health/stats: `GET /api/health`, `GET /api/dashboard/stats`, `GET /api/embeddings/stats`
- Data: `GET /api/customers`, `GET /api/customers/{id}`
- Embeddings (mutating): `POST /api/embeddings/customers/{id}`, `POST /api/embeddings/customers/generate-all`
- Duplicates: `GET /api/duplicates`, `GET /api/duplicates/candidates/{customerId}`, `GET /api/duplicates/{id}`
- Detection (mutating, guarded): `POST /api/duplicates/detect?mode=DRY_RUN|PERSIST`
- Reviews (mutating): `POST /api/duplicates/{id}/reviews`, `GET /api/duplicates/{id}/reviews`

## Limitations (say these out loud)

- Synthetic-only validation; **not production-authorized**.
- External/adjudicated validation required (`REQUIRES_EXTERNAL_VALIDATION`).
- Earlier calibration used proxy embeddings; real-model calibration is limited.
- PERSIST is guarded off by default; controlled/synthetic only.
- API key is a demo guard, not real auth/RBAC.
- No bulk all-pairs productization, no frontend tests/CI.

## Roadmap

- External adjudicated validation packet labeling + acceptance criteria
- Real-embedding calibration on validated data
- Bulk/async matching workflow with audit
- Proper auth (OIDC/RBAC), observability, production deployment
- Frontend tests and UX hardening

## UNVERIFIED

- Real-world precision/recall on non-synthetic data (no external labels).
- Production performance/SLO under real load.
- bge-m3 migration impact (model not used in this build).
- Embedding generation time per customer (Ollama was not running during QA).

## QA evidence (2026-12-15)

Full testing report: `docs/TESTING.md`. Logs: `docs/evidence/`. Screenshots:
`docs/screenshots/` (15-GitHub Actions captured manually).

