# Phase 6.4.3 — External Adjudication Packet Preparation Report

Phase: 6.4.3 (packet preparation only)  
Status: `PACKET_BLOCKED`  
Human labeling started: NO  
Duplicate pairs persisted: NO  
Production persistence executed: NO  
Guardrail adopted: NO  
Phase 6.5 started: NO

---

## 1. What was inspected

The following existing implementation and reports were inspected before any
change was made:

- `docs/duplicate-validation-readiness.md`
- `docs/duplicate-guardrail-validation.md`
- `docs/duplicate-decision-analysis.md`
- `docs/candidate-recall-report.md`
- `backend/src/main/java/com/smartdup/service/CandidateRetrievalService.java`
- `backend/src/main/java/com/smartdup/service/HybridDuplicateScoringService.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateDecisionEvaluator.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateDecisionService.java`
- validation/calibration/guardrail evaluation packages
- `scripts/generate_data.py`
- `docs/duplicate-decision-analysis-evidence/duplicate-decision-candidates.json`

The read-only snapshot path is confirmed: reuse
`CandidateRetrievalService.findCandidates(...)` with `topK=50` and
`minSimilarity=0.50`, canonicalize pairs as `(min(id), max(id))`, keep the best
direction deterministically, and never call Ollama or write to a database table.

## 2. Frozen configuration

| Setting | Frozen value |
| --- | --- |
| Embedding model | `nomic-embed-text:latest` |
| Production configured model base | `nomic-embed-text` |
| Embedding dimensions | 768 |
| topK | 50 |
| minSimilarity | 0.50 |
| Embedding weight | 0.60 |
| Name weight | 0.15 |
| Email weight | 0.10 |
| Phone weight | 0.10 |
| Address weight | 0.05 |
| Production persistence decision threshold | 0.70 |
| Sampling seed | 20261117 |
| Dataset SHA-256 | `01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52` |

The guardrail is recorded only as internal analysis metadata. It was not adopted
as a production rule and is not reviewer-visible.

## 3. Snapshot generation method

`ExternalValidationSnapshotService` generated the snapshot in memory from the
read-only production candidate surface:

- source customers: 950
- active embeddings: 950
- raw candidate rows: 47,500
- canonical unique pairs: 32,817

No embedding was regenerated, no customer was modified, and no SQL write was
issued. The snapshot hash excludes the volatile timestamp and git revision so
it is reproducible.

## 4. Exact sample counts

The documented priority order was applied without inventing rows or reassigning
pairs to compensate for shortages.

| Priority | Stratum | Target | Raw | Available after reservations | Allocated | Shortage |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 1 | `KNOWN_POSITIVES` | 150 | 150 | 150 | 150 | 0 |
| 2 | `GUARDRAIL_EMAIL` | 500 | 0 | 0 | 0 | 500 |
| 3 | `CURRENT_RULE_FP_RISK` | 500 | 66 | 59 | 59 | 441 |
| 4 | `NEAR_BOUNDARY_REJECTED` | 300 | 104 | 94 | 94 | 206 |
| 5 | `GUARDRAIL_PHONE` | 500 | 114 | 0 | 0 | 500 |
| 6 | `GUARDRAIL_ADDRESS` | 500 | 110 | 0 | 0 | 500 |
| 7 | `ADDRESS_BAND` | 300 | 2,142 | 2,019 | 300 | 0 |
| 8 | `SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE` | 500 | 1,077 | 1,018 | 500 | 0 |
| 9 | `RANDOM_CANDIDATES` | 1,000 | 32,817 | 31,714 | 1,000 | 0 |
|  | **Total** | **4,250** |  |  | **2,103** | **2,147** |

The exact 4,250-unique-pair verification therefore cannot pass. Only 2,103
unique canonical pairs are allocatable under the frozen priority rules.

## 5. Stratum shortages

- `GUARDRAIL_EMAIL`: shortage **500**; raw eligible pairs = 0.
- `CURRENT_RULE_FP_RISK`: shortage **441**; raw = 66, available after priority reservations = 59.
- `NEAR_BOUNDARY_REJECTED`: shortage **206**; raw = 104, available after priority reservations = 94.
- `GUARDRAIL_PHONE`: shortage **500**; raw = 114, but all are already reserved by higher-priority strata.
- `GUARDRAIL_ADDRESS`: shortage **500**; raw = 110, but all are already reserved by higher-priority strata.

No row was invented, duplicated, or silently moved into another stratum to hide
these shortages.

## 6. Blinding verification

- Reviewer-visible fields are limited to opaque pair ID and raw customer A/B
  name, email, phone, address, and city.
- Reviewer/adjudication label and rationale fields begin empty.
- Reviewer templates contain no `original_id`, seed flag, identity group,
  production decision, guardrail result, threshold, rule name, confidence,
  similarity score, hybrid score, or prior validation label.
- Because the packet is blocked, both reviewer templates contain headers only.
- `sampling-manifest.json` and `internal-snapshot-summary.json` are marked
  internal-only and deliberately omit row-level hidden-label mappings.
- Tests assert the absence of forbidden hidden/prediction fields.

## 7. Protocol artifacts created

- `docs/external-validation-protocol.md`
- `docs/external-validation/protocol.md`
- `docs/external-validation/README.md`
- `docs/external-validation/sampling-manifest.json`
- `docs/external-validation/reviewer-template.csv`
- `docs/external-validation/adjudication-template.csv`
- `docs/external-validation/internal-snapshot-summary.json`
- isolated code under `backend/src/main/java/com/smartdup/externalvalidation/`
- isolated tests under `backend/src/test/java/com/smartdup/externalvalidation/`
- `docs/external-validation/phase-6.4.3-report.md`

## 8. Manifest/checksum

| Field | Value |
| --- | --- |
| Packet version | `6.4.3-packet-v1` |
| Protocol version | `6.4.3-protocol-v1` |
| Source snapshot hash | `4689988530d4191f9550b898875dddd7970bf71caeec7114790bb0535c178642` |
| Packet hash | `455ad6965b7a6b858cca55152885862d15ca614e398661a5a46a7d882784e0c9` |
| Configuration fingerprint | `e8a8aa2060217c5b1993b420611aaa3f65c70b1efb19c78a742d99ff3322c97f` |
| Generation timestamp | `2026-11-17T22:28:40.120405Z` |
| Software revision | `3accbe5a4f7e0998615a624267f7c6561de51593` |
| Total rows | 2,103 |
| Required rows | 4,250 |
| Status | `PACKET_BLOCKED` |

## 9. Tests

`./mvnw -B clean test` completed successfully:

```text
Tests run: 194, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS
```

New isolated tests verify deterministic sampling, canonical uniqueness, exact
target counts with sufficient synthetic data, blocked-stratum reporting,
reviewer blinding, header-only blocked templates, deterministic manifest output,
checksum reproducibility, and no production-data mutation. No existing test was
weakened or rewritten. Stale generated duplicate migration copies were removed
from `backend/target/` only; no Flyway source migration was changed.

## 10. Build

`./mvnw -B -DskipTests package` completed successfully and produced
`backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar`.

## 11. Endpoint verification

The packaged application was started on port 18080 because port 8080 was
occupied by an unrelated listener. All required endpoints returned HTTP 200:

- `GET /api/health` — `"status":"UP"`, `"database":"UP"`, `"flywayVersion":"6"`
- `GET /actuator/health` — `"status":"UP"`
- `GET /api/embeddings/stats` — 950 customers, 950 active embeddings, model `nomic-embed-text`, 768 dimensions
- `GET /api/duplicates` — empty page, `totalElements: 0`

## 12. DB verification

Exact observed tuple:

```text
950|950|0|0|6
```

Meaning:

- `customers` = 950
- active `record_embeddings` = 950
- `duplicate_pairs` = 0
- `duplicate_reviews` = 0
- Flyway = V6

## 13. Dataset checksum

```text
01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52  datasets/customers.csv
```

The dataset SHA-256 is unchanged.

## 14. Confirmation that production is unchanged

Production thresholds, weights, scoring formula, embeddings, customers,
dataset, Flyway version, duplicate schema, and persistence workflow remain
unchanged. The proposed guardrail remains unadopted analysis metadata only.

## 15. Confirmation that duplicate persistence did not occur

No duplicate pair was persisted. The persistence workflow was not executed.
`duplicate_pairs` and `duplicate_reviews` remain empty, and no Flyway migration
or duplicate-schema change was created.

## 16. Confirmation that human labeling has NOT started

No human labeling was performed. No `DUPLICATE`, `NOT_DUPLICATE`, or `UNCERTAIN`
label was assigned automatically. Reviewer/adjudication templates contain only
headers and empty label/rationale fields.

## 17. Exact next step

Stop Phase 6.4.3. Obtain explicit authorization and a read-only candidate
surface capable of supplying the missing 2,147 pairs — especially the 500
email-evidence pairs plus the FP-risk, near-boundary, phone-evidence, and
address-evidence shortages — then rerun Phase 6.4.3 from a clean state. Until
then, do not persist duplicates, do not label pairs, do not adopt the guardrail,
and do not start Phase 6.5.

---

FINAL STATUS: `PACKET_BLOCKED`
