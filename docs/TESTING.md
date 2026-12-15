# Testing Report (QA) — Smart Duplicate Detection System

Date: 2026-12-15  
Scope: internal QA of the `mzn` project with evidence for the final report and presentation.  
Status: synthetic dataset only; **not production-authorized** (`REQUIRES_EXTERNAL_VALIDATION`).

All evidence files live in `docs/evidence/`, screenshots in `docs/screenshots/`.

## 1. Strategy

| Level | What | Tooling | Runs without DB? |
| --- | --- | --- | --- |
| Unit | Services, policies, evaluators, utilities | JUnit 5 + Mockito | yes |
| Web slice | Controller JSON contracts, validation, problem details | `@WebMvcTest` + MockMvc | yes |
| DB integration | Real PostgreSQL/pgvector mapping, retrieval, calibration, persistence | `@SpringBootTest` / `@DataJpaTest` with `replace = NONE` | no (live pre-seeded DB) |
| API end-to-end | Every HTTP endpoint incl. guards, reviews, idempotency | `scripts/e2e_smoke.sh` (bash + curl + jq) | no |
| UI | Real browser screenshots of all pages | Playwright + system Chrome (`tools/screenshots`) | no |
| CI | DB-independent selection only | GitHub Actions | yes |

The CI/DB-independent selection is:

```bash
cd backend && ./mvnw -B test \
  -Dtest='!*IntegrationTest,!*RepositoryTest,!Phase644GapAnalysisTest,!ExternalValidationPacketGenerationTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## 2. What was run and the results

### 2.1 DB-independent suite

- Log: `docs/evidence/test-unit.log`
- Result: **Tests run: 210, Failures: 0, Errors: 0, Skipped: 0** (BUILD SUCCESS)

### 2.2 DB-dependent integration tests

Environment: local `dupdb` container, 950 customers, 950 active `nomic-embed-text` embeddings, `duplicate_pairs`/`duplicate_reviews` empty at the start.  
Log: `docs/evidence/test-integration.log`. The DB was reached through a local TCP proxy because a separate host PostgreSQL owns port 5432 (`DB_URL=jdbc:postgresql://127.0.0.1:5433/dupdb`).

The DB-dependent set is 12 classes: the 11 `*IntegrationTest`/`*RepositoryTest` classes plus `ExternalValidationPacketGenerationTest` (also DB-dependent and excluded from CI).

| # | Class | Tests | Result |
| ---: | --- | ---: | --- |
| 1 | `DatabaseMappingRepositoryTest` | 4 | PASS |
| 2 | `RecordEmbeddingRepositoryTest` | 3 | PASS |
| 3 | `DuplicatePairRepositoryIntegrationTest` | 3 | PASS |
| 4 | `CandidateRetrievalIntegrationTest` | 7 | PASS |
| 5 | `EmbeddingGenerationIntegrationTest` | 1 | PASS |
| 6 | `OllamaEmbeddingIntegrationTest` | 1 | SKIPPED (live Ollama not running; opt-in) |
| 7 | `CalibrationServiceIntegrationTest` | 3 | PASS |
| 8 | `RealEmbeddingCalibrationServiceIntegrationTest` | 2 | PASS |
| 9 | `CandidateRecallServiceIntegrationTest` | 1 | PASS |
| 10 | `GuardrailValidationServiceIntegrationTest` | 1 | **ERROR** at 0.76 (see 2.3) |
| 11 | `DuplicatePersistenceServiceIntegrationTest` | 1 | PASS |
| 12 | `ExternalValidationPacketGenerationTest` | 1 | **ERROR** at 0.76 (see 2.3) |
| | **Total** | **28** | 25 pass, 1 skipped, 2 errors |

### 2.3 The two errors are caused by the owner threshold change, not by DB state

Both classes are analysis/evidence tooling pinned to the **frozen Phase 6.4.3 evidence definition at threshold 0.70**:

- `ExternalValidationPacketGenerationTest`: `IllegalStateException: decisionThreshold changed from frozen 0.7 to 0.76` (`FrozenValidationConfig.assertMatchesProduction`).
- `GuardrailValidationServiceIntegrationTest`: `IllegalStateException: edge case has no representative pair` — edge case A requires a pair with hybrid `>= threshold` in the no-evidence band; after raising the decision threshold to 0.76 that band is empty.

Proof of causality: rerunning the same two classes with `DUPLICATE_DECISION_THRESHOLD=0.70` (environment override only, defaults untouched) gives **2 tests, 0 failures, 0 errors, BUILD SUCCESS** (appended to the same log). Assertions were not weakened. The frozen packet is historical evidence at 0.70; it would need a new packet version to move to 0.76, which is out of scope for this QA and does not change the external-validation requirement.

### 2.4 Test inventory

- File: `docs/evidence/test-inventory.md`
- **54 test classes**, **227 `@Test` methods**, **3 `@ParameterizedTest` methods** = **230 test methods**.

### 2.5 Frontend build

- Log: `docs/evidence/frontend-build.log`
- `cd frontend && npm run build`: **PASS** (tsc + vite build, 39 modules, ~0.6 s).

### 2.6 API end-to-end

- Script: `scripts/e2e_smoke.sh`
- Log: `docs/evidence/e2e-smoke.log`
- **15 endpoint mappings** in the controllers, all exercised.
- Result: **55 checks PASS, 0 FAIL** (`RESULT: PASS`).

Covered: health, dashboard, customers list/detail/404, products list/detail(404), embeddings stats, candidates for customers 1 / 801 (seeded duplicate) / 802, detect DRY_RUN, detect PERSIST with guard disabled (409), PERSIST twice with guard enabled (second run `inserted=0`), pair detail, reviews CONFIRMED/REJECTED/SKIPPED, re-review of an already reviewed pair, history newest-first, invalid decision (400), missing reviewer (400), unknown pair (404), mutating call without API key (401) / wrong key (401) / with key (200), GET stays open with API key set.

### 2.7 UI screenshots

- Tooling: `tools/screenshots` (Playwright, own `package.json`; not part of `frontend/`).
- Every screenshot was taken after a `page.getByText(...)` assertion, and the file is rejected if smaller than 5 KB.
- Viewport 1440x900; Swagger is full-page.

| File | Content |
| --- | --- |
| `docs/screenshots/01-dashboard-empty.png` | Dashboard before persist (pairs = 0) |
| `docs/screenshots/02-duplicates-empty.png` | Empty duplicates list |
| `docs/screenshots/03-detection-dryrun-result.png` | Dry-run counts + sample |
| `docs/screenshots/04-detection-persist-blocked-409.png` | Persist blocked (409 message) |
| `docs/screenshots/05-detection-persist-success.png` | Persist enabled, inserted count |
| `docs/screenshots/06-duplicates-list-pending.png` | Pending list with similarity % |
| `docs/screenshots/07-duplicates-filter-status.png` | Status filter applied |
| `docs/screenshots/08-pair-detail.png` | Side-by-side pair with highlighted differences |
| `docs/screenshots/09-review-form-filled.png` | Review form filled |
| `docs/screenshots/10-pair-confirmed-with-history.png` | Pair CONFIRMED + history |
| `docs/screenshots/11-pair-rejected-with-history.png` | Pair REJECTED + history (re-review) |
| `docs/screenshots/12-dashboard-after-review.png` | Dashboard counters after review |
| `docs/screenshots/13-swagger-ui.png` | Swagger UI (full page) |
| `docs/screenshots/14-health-json.png` | `/api/health` JSON in the browser |
| `docs/screenshots/16-unit-test-summary.png` | Terminal-style unit test summary |
| `docs/screenshots/17-e2e-smoke-pass-list.png` | Terminal-style e2e PASS list |

Screenshot 15 (GitHub Actions) is intentionally skipped: it is captured manually.

![Dashboard after review](screenshots/12-dashboard-after-review.png)
![Pair rejected with history](screenshots/11-pair-rejected-with-history.png)
![Swagger UI](screenshots/13-swagger-ui.png)

## 3. Measurements

See `docs/evidence/metrics.md`. Highlights:

| Measurement | Value |
| --- | ---: |
| Candidate retrieval, one customer (avg of 20) | 0.0347 s |
| Full DRY_RUN, 950 customers (5 pages of 200) | 16.363 s |
| Full PERSIST, 950 customers (5 pages of 200) | 17.932 s |
| Dry-run @ 0.76 | 95 qualifying, TP 95 / FP 0 / FN 55, precision 1.0000, recall 0.6333 |
| Dry-run @ 0.70 (earlier report) | 195 qualifying, TP 136 / FP 59 / FN 14, precision 0.6974, recall 0.9067 |
| Embedding generation per customer | UNVERIFIED (Ollama not running) |

## 4. Bugs found and fixed

| Bug | Impact | Fix commit |
| --- | --- | --- |
| Frontend `EmbeddingStats`/`DashboardStats` types did not match the backend DTOs (`activeCustomerEmbeddings`, `missingCustomerEmbeddings`, `confirmedReviews`, `rejectedReviews` did not exist) | Dashboard cards rendered blank/undefined | `a31ff2e fix(frontend): align dashboard cards with backend DTO field names` |
| Swagger description still said review actions and pair persistence were not implemented | Misleading API docs during the demo | `fa61830 fix(openapi): describe the implemented review and detection endpoints` (with `OpenApiConfigTest`) |

No scoring, embedding or calibration logic was changed.

## 5. Known limitations

- Synthetic dataset only; no external/adjudicated labels. Threshold 0.76 is an owner policy decision, not production validation.
- `GuardrailValidationServiceIntegrationTest` and `ExternalValidationPacketGenerationTest` fail at the new 0.76 default because their frozen evidence is at 0.70 (see 2.3). They pass with a 0.70 override.
- `OllamaEmbeddingIntegrationTest` was skipped (no live Ollama); embedding generation timing is UNVERIFIED.
- No frontend unit/e2e test framework; the UI was verified with Playwright screenshots only.
- The detect endpoint is paged (max 200), so a "full" run is 5 HTTP calls; per-page counts are not globally deduplicated.
- The E2E script writes demo pairs/reviews; reset with the SQL in `docs/DEMO.md` (done at the end of QA: pairs = 0, reviews = 0, persist guard back to false).
- Local environment only: host PostgreSQL occupies 5432, so the container was reached through a 5433 TCP proxy.

## 6. How to reproduce

```bash
# DB (synthetic dataset already loaded)
docker compose up -d db
./scripts/migrate.sh
./scripts/load_data.sh

# 1) DB-independent suite
cd backend && ./mvnw -B test \
  -Dtest='!*IntegrationTest,!*RepositoryTest,!Phase644GapAnalysisTest,!ExternalValidationPacketGenerationTest' \
  -Dsurefire.failIfNoSpecifiedTests=false

# 2) DB integration tests (one group at a time)
DB_URL=jdbc:postgresql://127.0.0.1:5433/dupdb DB_USERNAME=dup DB_PASSWORD=dup \
  ./mvnw -B test -Dtest='com.smartdup.calibration.*IntegrationTest'

# 3) API e2e (starts its own backend on 8091; needs the jar)
cd .. && ./scripts/e2e_smoke.sh

# 4) Frontend build
cd frontend && npm run build

# 5) UI screenshots (backend on 8080 + frontend dev server running)
cd ../tools/screenshots && npm install && node screenshot.mjs phase1
```

The 0.76 dry-run evidence was produced with:

```bash
cd backend
DUPLICATE_DECISION_THRESHOLD=0.76 ./mvnw -B -q spring-boot:run \
  -Dspring-boot.run.arguments="--spring.main.web-application-type=none \
  --app.duplicate.persistence.enabled=true --app.duplicate.persistence.mode=dry-run \
  --app.duplicate.persistence.output=target/duplicate-persistence-dry-run-076.md"
```
