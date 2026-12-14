# Phase 6.4 — Duplicate Decision & Persistence Report

Phase: 6.4  
Status: IMPLEMENTED — CONTROLLED PERSISTENCE BLOCKED BY DRY-RUN VALIDATION  
Runtime database writes in this phase: NONE  
Phase 6.5 started: NO

## 1. Outcome

The read-only decision workflow was implemented and executed against the real
PostgreSQL/pgvector development database. The dry-run found the 150 labelled
relationships and produced 195 qualifying unordered pairs at the explicitly
approved decision threshold of `0.70`.

Validation failed because 59 qualifying pairs are outside the labelled set
(false positives). Per the Phase 6.4 rule that persistence must not proceed
when the dry-run reveals a problem, **no `duplicate_pairs` rows were
persisted**. The approved decision threshold and production weights were not
changed to force a passing result.

Detailed machine-generated dry-run evidence:
`backend/target/duplicate-persistence-dry-run.md`.

## 2. Schema audit

The existing schema is sufficient; no Flyway migration was created or changed.

- V1 `duplicate_pairs_different_customers` rejects self-pairs.
- V1 checks `similarity` in `[0, 1]`.
- V3 `uq_duplicate_pairs_customer_pair` uses
  `LEAST(customer_a_id, customer_b_id), GREATEST(customer_a_id, customer_b_id)`
  and prevents both `(A,B)` and `(B,A)` from coexisting.
- V3 `duplicate_pairs_one_pair_type`, product constraints and
  `duplicate_pairs_status_check` remain intact.
- `similarity`, `status`, `created_at` and `updated_at` are already present.
  The hybrid score is stored in `similarity`; component similarity values are
  produced in the report from the unchanged production scoring pipeline, so
  each decision is explainable without new columns.

Flyway remained at `V6`.

## 3. Files changed for Phase 6.4

### Production code

- `backend/src/main/java/com/smartdup/config/DuplicatePersistenceProperties.java`
- `backend/src/main/java/com/smartdup/SmartDupApplication.java`
- `backend/src/main/resources/application.yml`
- `backend/src/main/java/com/smartdup/repository/DuplicatePairRepository.java`
- `backend/src/main/java/com/smartdup/repository/RecordEmbeddingRepository.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicatePairKey.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/QualifyingDuplicatePair.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateDecisionEvaluator.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateDecisionResult.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateDecisionService.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/ValidationResult.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateValidationEvaluator.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateValidationService.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DatabaseIntegrity.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateIntegrityService.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicatePersistenceResult.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicatePersistenceMode.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicatePersistenceService.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicatePersistenceReportWriter.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicatePersistenceRunner.java`

### Tests

- `backend/src/test/java/com/smartdup/config/DuplicatePersistencePropertiesTest.java`
- `backend/src/test/java/com/smartdup/duplicatepersistence/DuplicatePairKeyTest.java`
- `backend/src/test/java/com/smartdup/duplicatepersistence/DuplicateDecisionEvaluatorTest.java`
- `backend/src/test/java/com/smartdup/duplicatepersistence/DuplicateValidationEvaluatorTest.java`
- `backend/src/test/java/com/smartdup/duplicatepersistence/DuplicatePairRepositoryIntegrationTest.java`
- `backend/src/test/java/com/smartdup/duplicatepersistence/DuplicatePersistenceServiceIntegrationTest.java`
- `backend/src/test/java/com/smartdup/candidaterecall/CandidateRecallServiceIntegrationTest.java`
  (dynamic duplicate-pair assertion so read-only Phase 6.3 checks tolerate a
  future Phase 6.4 write)

Earlier phases also remain uncommitted in the working tree; this report lists
only files introduced or changed for Phase 6.4.

## 4. Implementation details

- Added explicit `app.duplicate.persistence.decision-threshold`, default
  `0.70`, env `DUPLICATE_DECISION_THRESHOLD`. HIGH `0.85` and MEDIUM `0.70`
  remain unchanged confidence classification bands only.
- Added opt-in `top-k` (default `50`) and `min-similarity` (default `0.50`)
  retrieval controls for this workflow only.
- Reuses existing `CandidateRetrievalService` and
  `HybridDuplicateScoringService`; no new scoring formula was introduced.
- Canonicalizes every pair as `(min(customerId), max(customerId))`, rejects
  self-pairs, and deduplicates reversed discoveries before persistence.
- Stores canonical customer pairs with `PENDING` status and the hybrid score
  in `similarity`.
- Persistence is guarded by validation, an unordered-pair existence check and
  the V3 unique expression index. A second persistence run skips existing
  pairs; this is covered by a rolled-back PostgreSQL integration test.
- `original_id` is loaded only by `DuplicateValidationService` for TP/FP/FN
  reporting. It is never consulted by the decision or persistence path.
- The CLI runner is disabled in normal application runs, always performs a
  dry-run first, and writes the database only in explicit `persist` mode.

## 5. Real dry-run metrics

Configuration:

| Setting | Value |
| --- | ---: |
| Model | `nomic-embed-text` |
| Weights (embedding/name/email/phone/address) | `0.60 / 0.15 / 0.10 / 0.10 / 0.05` |
| HIGH / MEDIUM confidence bands | `0.85 / 0.70` |
| Explicit persistence decision threshold | `0.70` |
| topK / minSimilarity | `50 / 0.50` |

| Metric | Value |
| --- | ---: |
| Active embeddings evaluated | 950 |
| Qualifying unordered pairs | 195 |
| TP | 136 |
| FP | 59 |
| FN | 14 |
| Precision | 0.6974 |
| Recall | 0.9067 |
| F1 | 0.7884 |
| Self-pairs | 0 |
| Invalid customer IDs | 0 |
| Reversed/duplicate keys | 0 |
| Acceptable for controlled persistence | **NO** |

## 6. False-positive investigation

The 59 false positives were inspected against the real customer rows:

- 56 were pairs of two non-seed customers;
- 2 were non-seed/seed pairs matched to a different labelled original;
- 1 was a seed/seed pair.

The dataset contains 800 non-seed customers but only 756 distinct full names.
Many false-positive pairs have identical names, near-identical addresses and
embedding similarity around `0.90–0.98`. These are extreme nearest-neighbor
collisions that the calibration's 300 uniformly sampled negatives did not
represent, which reconciles calibration FP=0 at `0.70` with full-pipeline FP=59.

Read-only sensitivity checks:

- `topK=1`: TP 136, FP 37, FN 14. Known originals are pgvector rank 1 for all
  150 positives, but this does not remove nearest-neighbor collisions among
  non-seed customers.
- `topK=5`: TP 136, FP 59, FN 14 (same as the default in this run).
- Score sweep from the dry-run output: FP becomes zero only at threshold
  `>= 0.76`, where TP drops to 95 and FN rises to 55.

Therefore the failure is neither a reversed-pair bug nor a self-pair bug and
is not fixed by narrowing retrieval. Raising the decision threshold to `0.76`
would be a material policy change and was not applied without approval.

## 7. Persistence and idempotency

- Production `duplicate_pairs` persisted: **0**
- Production `duplicate_reviews` persisted: **0**
- Production idempotency rerun: **not executed**, because persistence was
  correctly blocked.
- Idempotency test evidence: `DuplicatePersistenceServiceIntegrationTest`
  persists one canonical pair using a test-only embedding model, reruns the
  workflow, observes `persistedPairs=0` and `skippedExistingPairs=1`, and
  confirms integrity remains clean. All writes are rolled back.

## 8. Database integrity and Flyway state

Verified after all read-only runs:

| Check | Value |
| --- | ---: |
| Customers | 950 |
| Active embeddings | 950 |
| Total embedding rows | 950 |
| Products | 0 |
| duplicate_pairs | 0 |
| duplicate_reviews | 0 |
| Total customer pairs | 0 |
| Distinct unordered customer pairs | 0 |
| Self-pairs | 0 |
| Reversed duplicates | 0 |
| Invalid customer IDs | 0 |
| Invalid scores | 0 |
| Non-PENDING pairs | 0 |
| Flyway version | V6 |

No customer, product, embedding, review or duplicate-pair row was written by
the dry-run or runtime verification.

## 9. Verification

- Focused Phase 6.4 tests: 21 passed, 0 failed.
- `./mvnw -B clean test`: 182 tests passed, 0 failures, 0 errors, 1 skipped.
- `./mvnw -B -DskipTests package`: BUILD SUCCESS.
- Built-jar startup on `BACKEND_PORT=8081`: UP, database UP, Flyway version 6.
- `GET /api/health`: HTTP 200, status UP.
- `GET /actuator/health`: HTTP 200, status UP.
- `GET /api/embeddings/stats`: HTTP 200; model `nomic-embed-text`, 768
  dimensions, 950 customers, 950 active embeddings, 950 total embeddings.
- `GET /api/duplicates`: HTTP 200; empty page, `totalElements=0`.

## 10. Explicit confirmations

- Existing production weights changed: **NO**
- Existing HIGH/MEDIUM thresholds changed: **NO**
- Calibration recommendation thresholds `0.60`/`0.65` adopted: **NO**
- Calibration weight configuration B adopted: **NO**
- `original_id` used as a production decision source: **NO**
- `original_id` used for validation only: **YES**
- Merge logic implemented: **NO**
- Review/approval workflow implemented: **NO**
- Frontend changes made: **NO**
- Customer data changed: **NO**
- Embedding data changed or regenerated: **NO**
- Ollama called during Phase 6.4: **NO**
- Flyway migration created, applied or modified: **NO**
- Applied migrations modified: **NO**
- Controlled persistence executed: **NO**
- Phase 6.5 started: **NO**

## 11. Required decision to unblock

Persistence remains blocked until an explicit policy decision is made about the
59 false positives. The two validated options are:

1. Keep threshold `0.70` and do not persist this candidate set, or
2. Explicitly change the separate decision threshold to at least `0.76`,
   accepting TP 95 / FP 0 / FN 55, then rerun dry-run validation and only
   persist if it passes.

No such change was made in this phase.

### Policy decision (2026-12-14, owner/CEO)

- **Decision:** Option 2 selected.
- **Decision threshold:** `0.76` (separate `app.duplicate.persistence.decision-threshold` / `DUPLICATE_DECISION_THRESHOLD`; HIGH/MEDIUM confidence bands remain unchanged).
- **Rationale:** avoid false positives; accept lower recall.
- **Scope:** synthetic dataset only (`950` customers, `150` labelled duplicate relationships, real stored `nomic-embed-text` embeddings). **Not production-validated.**
- **Dry-run validation (2026-12-14, env override `DUPLICATE_DECISION_THRESHOLD=0.76`, no DB writes):** evaluated customers `950`, qualifying unordered pairs `95`, `TP 95 / FP 0 / FN 55 / TN n/a (pair-level labelled-set validation)`, precision `1.0000`, recall `0.6333`, F1 `0.7755`, acceptable for controlled persistence by the Phase 6.4 validator = `YES` on this synthetic labelled set.
- **Production authorization:** still **NOT authorized for production**. `REQUIRES_EXTERNAL_VALIDATION` remains in force (`docs/duplicate-validation-readiness.md`, `docs/external-validation-protocol.md`). The controlled PERSIST API path remains guarded by `app.duplicates.detect.persist-enabled=false` by default and returns a clear 409 when disabled.
