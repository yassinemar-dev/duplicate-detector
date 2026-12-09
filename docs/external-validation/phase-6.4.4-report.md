# Phase 6.4.4 — Validation Surface Gap Analysis & External Data Requirements Report

Phase: 6.4.4 (analysis only)  
Status: `ANALYSIS COMPLETE — PRODUCTION UNCHANGED`  
Human labeling started: NO  
Duplicate pairs persisted: NO  
Duplicate reviews persisted: NO  
Guardrail adopted: NO  
Phase 6.4.5 started: NO  
Phase 6.5 started: NO

---

## 1. Scope and method

This phase inspected the existing validation protocol, Phase 6.4.3 artifacts,
readiness/guardrail/decision/recall reports, candidate retrieval and scoring
code, duplicate persistence code, and the pgvector query with its configurable
limits. No production behavior was changed.

An isolated, test-only analyzer was added at:

```text
backend/src/test/java/com/smartdup/analysis/Phase644GapAnalysisTest.java
```

It:

- calls the repository query directly with analysis-only `topK` and
  `minSimilarity` values;
- reuses the unchanged production `HybridDuplicateScoringService`;
- canonicalizes pairs exactly as Phase 6.4.3;
- reuses the frozen `ExternalValidationSampler`;
- asserts the exact 32,817 / 2,103 / 4,250 baseline;
- writes results only to `backend/target/phase-6.4.4-analysis.json`;
- issues no SQL write and calls no Ollama endpoint.

The duplicate persistence package was inspected completely. No change was made
there. `duplicate_pairs` is written only by
`DuplicatePersistenceService.persist()`, which was not invoked. No code writes
`duplicate_reviews`. No pair was invented, duplicated, relabeled, or synthesized.

---

## 2. Baseline

| Measure | Value |
| --- | ---: |
| Customers | 950 |
| Active embeddings | 950 |
| Production `topK` | 50 |
| Production `minSimilarity` | 0.50 |
| Raw candidate rows | 47,500 |
| Canonical candidate pairs | 32,817 |
| Known positives present | 150 |
| Allocatable validation pairs | 2,103 |
| Required validation pairs | 4,250 |
| Shortage | 2,147 |

The Phase 6.4.3 baseline is reproducible and unchanged.

---

## 3. Structural shortage analysis

Percentages are relative to the 32,817-pair canonical baseline population.

| Stratum | Target | Raw | After reservations | Allocated | Shortage | % population | Classification |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `KNOWN_POSITIVES` | 150 | 150 | 150 | 150 | 0 | 0.4571% | NONE |
| `GUARDRAIL_EMAIL` | 500 | 0 | 0 | 0 | 500 | 0.0000% | ABSENT SIGNAL |
| `CURRENT_RULE_FP_RISK` | 500 | 66 | 59 | 59 | 441 | 0.2011% | SAMPLING + OVERLAP/RESERVATION |
| `NEAR_BOUNDARY_REJECTED` | 300 | 104 | 94 | 94 | 206 | 0.3169% | SAMPLING + OVERLAP/RESERVATION |
| `GUARDRAIL_PHONE` | 500 | 114 | 0 | 0 | 500 | 0.3474% | OVERLAP/RESERVATION + SAMPLING |
| `GUARDRAIL_ADDRESS` | 500 | 110 | 0 | 0 | 500 | 0.3352% | OVERLAP/RESERVATION + SAMPLING |
| `ADDRESS_BAND` | 300 | 2,142 | 2,019 | 300 | 0 | 6.5271% | NONE |
| `SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE` | 500 | 1,077 | 1,018 | 500 | 0 | 3.2818% | NONE |
| `RANDOM_CANDIDATES` | 1,000 | 32,817 | 31,714 | 1,000 | 0 | 100.0000% | NONE |

The critical blockers are:

- `GUARDRAIL_EMAIL`: structurally absent signal.
- `CURRENT_RULE_FP_RISK` and `NEAR_BOUNDARY_REJECTED`: score-band sampling
  shortages with minor reservation losses.
- `GUARDRAIL_PHONE` and `GUARDRAIL_ADDRESS`: fully consumed by reservations and
  also too small in raw terms.

---

## 4. Retrieval experiment results

All values below are from isolated read-only experiments. Production
configuration was not changed. `minSimilarity` values of 0.50, 0.40, and 0.30
produced identical results at every `topK` because all nearest-neighbor lists
already contained only similarities at or above 0.50.

| topK / minSim | Raw rows | Canonical pairs | Known positives | Same-name ≥0.999 | Phone | Email | Address ≥0.50 | Address ≥0.70 | Hybrid ≥0.65 | Hybrid ≥0.70 | Hybrid ≥0.75 | Allocatable |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 50 / 0.50 | 47,500 | 32,817 | 150 | 57 | 114 | 0 | 2,334 | 192 | 768 | 195 | 114 | 2,103 |
| 50 / 0.40 | 47,500 | 32,817 | 150 | 57 | 114 | 0 | 2,334 | 192 | 768 | 195 | 114 | 2,103 |
| 50 / 0.30 | 47,500 | 32,817 | 150 | 57 | 114 | 0 | 2,334 | 192 | 768 | 195 | 114 | 2,103 |
| 100 / 0.50 | 95,000 | 65,936 | 150 | 57 | 114 | 0 | 4,471 | 246 | 770 | 195 | 114 | 2,103 |
| 100 / 0.40 | 95,000 | 65,936 | 150 | 57 | 114 | 0 | 4,471 | 246 | 770 | 195 | 114 | 2,103 |
| 100 / 0.30 | 95,000 | 65,936 | 150 | 57 | 114 | 0 | 4,471 | 246 | 770 | 195 | 114 | 2,103 |
| 250 / 0.50 | 237,500 | 159,334 | 150 | 57 | 114 | 0 | 10,023 | 413 | 770 | 195 | 114 | 2,103 |
| 250 / 0.40 | 237,500 | 159,334 | 150 | 57 | 114 | 0 | 10,023 | 413 | 770 | 195 | 114 | 2,103 |
| 250 / 0.30 | 237,500 | 159,334 | 150 | 57 | 114 | 0 | 10,023 | 413 | 770 | 195 | 114 | 2,103 |
| 500 / 0.50 | 475,000 | 297,787 | 150 | 57 | 114 | 0 | 17,669 | 642 | 770 | 195 | 114 | 2,103 |
| 500 / 0.40 | 475,000 | 297,787 | 150 | 57 | 114 | 0 | 17,669 | 642 | 770 | 195 | 114 | 2,103 |
| 500 / 0.30 | 475,000 | 297,787 | 150 | 57 | 114 | 0 | 17,669 | 642 | 770 | 195 | 114 | 2,103 |
| 949 / 0.50 | 901,550 | 450,775 | 150 | 57 | 114 | 0 | 24,106 | 814 | 770 | 195 | 114 | 2,103 |
| 949 / 0.40 | 901,550 | 450,775 | 150 | 57 | 114 | 0 | 24,106 | 814 | 770 | 195 | 114 | 2,103 |
| 949 / 0.30 | 901,550 | 450,775 | 150 | 57 | 114 | 0 | 24,106 | 814 | 770 | 195 | 114 | 2,103 |

The full unordered pair universe is `950 × 949 / 2 = 450,775`. It was evaluated
directly and still allocated only 2,103 pairs under the frozen protocol.

Conclusion: broader retrieval cannot produce the missing validation strata.

---

## 5. Signal availability

### Email

| Measure | Value |
| --- | ---: |
| Distinct normalized email classes | 950 |
| Collision groups | 0 |
| Collision pairs | 0 |
| Email-evidence pairs in full universe | 0 |

Email evidence is structurally absent. The email branch cannot be validated
with this dataset. External shared/unchanged email data is required.

### Phone

| Measure | Value |
| --- | ---: |
| Distinct normalized phone classes | 836 |
| Collision groups | 114 |
| Collision pairs | 114 |
| Cross-identity collision groups | 0 |
| Cross-identity collision pairs | 0 |
| Same-identity collision groups | 114 |
| Same-identity collision pairs | 114 |

All phone evidence is same-identity generator metadata. The current retrieval
surface cannot expose cross-identity phone collisions because none exist.

### Address

| Threshold | Baseline | Full universe |
| --- | ---: | ---: |
| ≥ 0.50 | 2,334 | 24,106 |
| ≥ 0.60 | 644 | 5,413 |
| ≥ 0.65 | 343 | 2,179 |
| ≥ 0.70 | 192 | 814 |
| ≥ 0.75 | 142 | 387 |
| ≥ 0.80 | 114 | 192 |

Additional address-similar pairs in the broad surface do not satisfy the
`GUARDRAIL_ADDRESS` requirement because that stratum also requires
`hybridScore >= 0.70`; its raw count remains 110.

### FP-risk

Definition:

```text
hybridScore >= 0.70
AND phoneSimilarity = 0
AND emailSimilarity = 0
AND addressSimilarity < 0.70
```

| Measure | Baseline | Full universe |
| --- | ---: | ---: |
| FP-risk pairs | 66 | 66 |
| Pairs with generator-positive metadata (diagnostic only) | 7 | 7 |

Generator metadata was not treated as independently validated evidence.

---

## 6. Maximum validation capacity

| Surface | Unique real pairs | Allocatable under protocol |
| --- | ---: | ---: |
| Current `topK=50` | 32,817 | 2,103 |
| Broad retrieval, best tested | 450,775 | 2,103 |
| Full 950×950 unordered universe | 450,775 | 2,103 |
| Required | — | 4,250 |

Explicit answer:

```text
Can the current 950-customer dataset support the complete 4,250-pair external validation plan?
NO
```

The universe contains enough pairs in aggregate, but the evidence-specific
strata are absent or insufficient. `original_id` was not used to create labels.

---

## 7. External data requirements

### REQUIRED

| Requirement | Minimum |
| --- | ---: |
| Unique adjudicable pairs | 4,250 |
| Known positives for re-labeling | 150 |
| Adjudicated DUPLICATE pairs for recall gate | 300 |
| Adjudicated NOT_DUPLICATE pairs for FPR gate | 3,000 |
| `GUARDRAIL_EMAIL` pairs | 500 |
| `CURRENT_RULE_FP_RISK` pairs | 500 |
| `NEAR_BOUNDARY_REJECTED` pairs | 300 |
| `GUARDRAIL_PHONE` pairs | 500 |
| `GUARDRAIL_ADDRESS` pairs | 500 |
| `ADDRESS_BAND` pairs | 300 |
| `SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE` pairs | 500 |
| `RANDOM_CANDIDATES` | 1,000 |
| Shared-email evidence pairs | 500 |
| Shared-phone evidence pairs | 500 |
| Similar-address evidence pairs | 500 |
| Reviewed pairs per high-risk stratum | 200 |

No exact REQUIRED customer count is justified by current evidence. The
pair-count arithmetic lower bound is 93 customers, but that is not sufficient
for the signal-stratified protocol.

### RECOMMENDED

| Requirement | Recommended minimum |
| --- | ---: |
| Changed-contact duplicate cases | 200 |
| Unchanged-contact duplicate cases | 200 |
| Missing-field cases | 200 |
| Same-name NOT_DUPLICATE cases | 200 |
| Shared-phone NOT_DUPLICATE cases | 200 |
| Shared-email NOT_DUPLICATE cases | 200 |
| Similar-address NOT_DUPLICATE cases | 200 |

These are planning targets aligned with the protocol's 200-pair high-risk
stratum minimum, not protocol-mandated values.

---

## 8. Decision

FINAL DECISION: `EXTERNAL_DATA_REQUIRED`

---

## 9. Tests

```bash
./mvnw -B clean test
```

Result:

```text
Tests run: 195, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS
```

The new analyzer test is isolated and read-only. Existing tests remain intact.
The analyzer regenerated `backend/target/phase-6.4.4-analysis.json` during the
clean test.

---

## 10. Build

```bash
./mvnw -B -DskipTests package
```

Result:

```text
BUILD SUCCESS
```

Artifact:

```text
backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar
```

---

## 11. Endpoint verification

The packaged application was started on port `18080`. All required endpoints
returned HTTP 200:

| Endpoint | Result |
| --- | --- |
| `GET /api/health` | `status=UP`, `database=UP`, `flywayVersion=6` |
| `GET /actuator/health` | `status=UP` |
| `GET /api/embeddings/stats` | 950 customers, 950 active embeddings, 768 dimensions |
| `GET /api/duplicates` | empty page, `totalElements=0` |

---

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

---

## 13. Dataset checksum

```text
01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52
```

The checksum equals the frozen value from Phase 6.4.3 and was re-asserted by
the isolated analyzer.

---

## 14. Production unchanged confirmation

Production weights, threshold, scoring formula, topK, minSimilarity,
embeddings, customers, dataset, Flyway version, schema, duplicate persistence
code, and protocol artifacts were unchanged. The proposed guardrail remains
unadopted analysis metadata only.

No duplicate pair was persisted. No human labeling was performed. No synthetic
email or phone collision was created. No Phase 6.4.5 or Phase 6.5 work was
started.

---

## 15. Exact next step

Stop Phase 6.4.4.

Obtain explicit authorization and a signal-rich external dataset capable of
supplying the missing evidence-bearing strata, especially 500 email-evidence
pairs plus the FP-risk, near-boundary, cross-identity phone, and address-evidence
shortages. Then rerun Phase 6.4.3 from a clean state with a newly frozen dataset
checksum and identity-group split manifest.

Do not proceed to Phase 6.4.5 or Phase 6.5.

---

FINAL STATUS: `ANALYSIS COMPLETE — EXTERNAL_DATA_REQUIRED`
