# PROJECT REPORT — Smart Duplicate Detection System (MZN)

**Date:** 2026-12-14  
**Repo:** `/Users/obito/Documents/duplicate-detector` (no remote configured)  
**Branch/HEAD:** `main` / `fec2f1e`  
**Status:** Demo/MVP complete on synthetic data; **NOT production-authorized**.

## 1. CEO summary

We have a working end-to-end demo: 950 synthetic customers are embedded in pgvector, candidates are scored by a hybrid semantic+deterministic scorer, a controlled detection endpoint can dry-run (and persist only when explicitly enabled), and a reviewer can confirm/reject/skip pairs in a React UI with append-only audit history. The decision threshold was set to **0.76** by owner policy (Option 2) to avoid false positives on the synthetic labelled set (TP 95 / FP 0 / FN 55). This is **synthetic-only** evidence; external adjudicated validation is still required before any production use.

## 2. Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Spring Data JPA, Flyway, SpringDoc OpenAPI |
| DB | PostgreSQL 16 + pgvector (HNSW cosine index) |
| Embeddings | Ollama `nomic-embed-text` (768 dims, local) |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS, React Router |
| Infra | Docker Compose (db/flyway/backend), GitHub Actions CI |
| Tests | JUnit 5, Mockito, Spring MockMvc/WebMvcTest (DB-independent selection) |

## 3. Real git history (all commits, grouped)

### Foundation / data / matching
- `32982d4` `feat(matching): add pgvector candidate retrieval and hybrid scoring` — pgvector cosine candidate retrieval + hybrid scoring service/controllers.
- `516383a` `feat(analysis): add calibration, recall, persistence, and validation tooling` — analysis/calibration/recall/persistence/validation tooling.
- `d8bf44e` `test(backend): add unit, integration, and validation test suites` — large test suite across layers.
- `54b8bb7` `docs: add architecture notes, analysis reports, and external-validation artifacts` — reports/evidence/protocol docs.
- `4f7c253` `docs: update project READMEs, env template, and add audit report` — README/env/audit cleanup.

### CI / test hygiene
- `3dd6629` `ci: add GitHub Actions build and test workflow` — initial CI.
- `6cedf6a` `ci: run only database-independent tests on GitHub Actions` — CI excludes DB-dependent/live tests.
- `2048044` `docs: correct testing description (no Testcontainers)` — removed Testcontainers claims.

### Review workflow API
- `7b56334` `feat(review): add duplicate review service and endpoints` — pair detail, review submission, history, policy.
- `a7852c0` `test(review): add review API tests` — controller/service/policy tests.
- `781346a` `docs: document duplicate review API` — docs for review endpoints and status rules.

### Phase 1 — threshold decision (synthetic-only)
- `c388598` `docs: record policy decision (threshold 0.76, synthetic-only)` — recorded owner Option 2, dry-run evidence.
- `30f627f` `feat(config): set default decision threshold to 0.76` — default threshold/env example/test update.

### Phase 2 — controlled detection
- `549ef90` `feat(detect): add controlled duplicate detection endpoint` — POST detect DRY_RUN/PERSIST, guard, canonical idempotent insert.
- `2795180` `test(detect): add detection endpoint tests` — dry-run/no-write, 409 guard, idempotency, canonical, missing embedding, invalid mode.

### Phase 3 — security + Docker
- `bdc04dd` `feat(security): add API key protection for mutating endpoints` — X-API-Key filter, local-profile bypass when key empty.
- `c3aec7d` `build: add backend Dockerfile and compose service` — multi-stage Dockerfile and compose backend service.

### Phase 4 — frontend MVP
- `7de6ece` `feat(frontend): scaffold app, dashboard and duplicates list` — Vite/React/TS/Tailwind scaffold, dashboard, list.
- `d671bb2` `feat(frontend): add pair detail review and detection pages` — side-by-side review and detection UI.

### Phase 5 — demo readiness
- `fec2f1e` `docs: add demo setup script and demo guide` — idempotent setup script and demo runbook.

### Phase 6 — final docs
- (this commit) docs updates / report / presentation facts.

## 4. Features table

| Feature | Status | Notes |
| --- | --- | --- |
| Customer/product read API | Implemented | paginated, validated |
| Embedding generation (Ollama) | Implemented | idempotent generate/skip/reuse |
| Candidate retrieval (pgvector) | Implemented | read-only cosine similarity |
| Hybrid scoring | Implemented | embedding+name+email+phone+address |
| Decision threshold 0.76 | Implemented (default) | synthetic-only owner decision; not prod-authorized |
| Controlled detection endpoint | Implemented | DRY_RUN default; PERSIST guarded by `DUPLICATE_DETECT_PERSIST_ENABLED=false` |
| Review workflow API | Implemented | detail, submit review, history, transactional, append-only |
| API-key guard for mutating endpoints | Implemented (demo) | `X-API-Key`; local-profile bypass when empty |
| Frontend MVP | Implemented | dashboard/list/detail-review/detect |
| Docker backend | Implemented | Dockerfile + compose service |
| CI (DB-independent) | Implemented | GitHub Actions |
| DB integration tests | Present | require live pre-seeded DB; excluded from CI |
| External adjudicated validation | NOT done | required before production |
| Production auth/RBAC | NOT done | demo API key only |
| Bulk async matching | NOT done | controlled/paged only |

## 5. API endpoints

| Method | Path | Mutating | Auth guard |
| --- | --- | --- | --- |
| GET | `/api/health` | no | open |
| GET | `/api/customers` | no | open |
| GET | `/api/customers/{id}` | no | open |
| GET | `/api/products` | no | open |
| GET | `/api/products/{id}` | no | open |
| GET | `/api/dashboard/stats` | no | open |
| GET | `/api/embeddings/stats` | no | open |
| POST | `/api/embeddings/customers/{id}` | yes | X-API-Key when configured |
| POST | `/api/embeddings/customers/generate-all` | yes | X-API-Key when configured |
| GET | `/api/duplicates` | no | open |
| GET | `/api/duplicates/candidates/{customerId}` | no | open |
| POST | `/api/duplicates/detect?mode=DRY_RUN\|PERSIST` | yes | X-API-Key when configured; PERSIST also requires detect guard |
| GET | `/api/duplicates/{id}` | no | open |
| POST | `/api/duplicates/{id}/reviews` | yes | X-API-Key when configured |
| GET | `/api/duplicates/{id}/reviews` | no | open |

## 6. Validation / quality evidence

- Dry-run validation (2026-12-14, local real DB, 950 customers, 950 active embeddings, no DB writes): threshold 0.76 => qualifying 95, TP 95 / FP 0 / FN 55, precision 1.0000, recall 0.6333, F1 0.7755.
- DB-independent tests: **209 run, 0 failures, 0 errors, 0 skipped**.
- Build: backend compiles; frontend `npm run build` passes; `docker compose build backend` passes; `docker compose up` health returns UP.

## 7. Risks / limitations

- Synthetic-only labelled evidence; no external adjudicated labels.
- Threshold 0.76 chosen to avoid FPs on synthetic set; may miss real duplicates (lower recall).
- Proxy-calibration caveat from earlier phases remains.
- PERSIST is guarded off by default and not production-authorized.
- Demo API key is not authentication/authorization.
- No frontend automated tests/CI.
- Local Ollama model dependency; `nomic-embed-text` is a temporary model choice.

## 8. Remaining TODO

- Complete external validation packet labeling and adjudication.
- Revisit threshold/guardrails with real labels.
- Add proper auth (OIDC/RBAC) and audit user identity.
- Productize batch/async matching and monitoring.
- Add frontend tests and e2e smoke.
- Evaluate bge-m3 migration path (new migration, re-embed, recalibrate).

## 9. How to run demo

See `docs/DEMO.md` and `scripts/demo_setup.sh`.
