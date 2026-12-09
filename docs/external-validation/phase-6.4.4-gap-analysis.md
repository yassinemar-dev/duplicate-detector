# Phase 6.4.4 — Validation Surface Gap Analysis

Phase: 6.4.4 (analysis only)  
Status: `ANALYSIS COMPLETE — PRODUCTION UNCHANGED`  
Human labeling started: NO  
Duplicate pairs persisted: NO  
Guardrail adopted: NO  
Phase 6.4.5 started: NO  
Phase 6.5 started: NO

---

## 1. Executive conclusion

The current 950-customer dataset cannot support the complete 4,250-pair
external adjudication plan, regardless of whether retrieval is broadened within
the existing candidate surface.

The frozen `topK=50 / minSimilarity=0.50` surface contains 32,817 canonical
unique pairs, but only 2,103 are allocatable under the priority-ordered,
overlap-aware protocol. Increasing `topK` to 100, 250, 500, or 949 increases the
canonical pair population up to 450,775 — the complete unordered 950-customer
pair universe — but the allocatable total remains exactly 2,103 in every tested
configuration. Lowering `minSimilarity` from 0.50 to 0.40 or 0.30 adds no
candidates because all nearest-neighbor lists at each tested `topK` already
contained only similarities at or above 0.50.

The decisive constraint is not raw pair count. It is the absence or scarcity of
specific evidence-bearing pair types:

- `GUARDRAIL_EMAIL` is structurally impossible: all 950 normalized emails are
  distinct, so no pair can have `emailSimilarity > 0`.
- `CURRENT_RULE_FP_RISK` has only 66 raw pairs and 59 after prior reservations.
- `NEAR_BOUNDARY_REJECTED` has only 104 raw pairs and 94 after prior reservations.
- `GUARDRAIL_PHONE` and `GUARDRAIL_ADDRESS` have raw counts of 114 and 110, all
  consumed by higher-priority strata, and both remain short even before overlap.
- All 114 phone-collision pairs are same-identity generator relationships; there
  are zero cross-identity phone collisions.

FINAL DECISION: `EXTERNAL_DATA_REQUIRED`

---

## 2. Phase 6.4.3 baseline

### 2.1 Frozen configuration

| Setting | Value |
| --- | ---: |
| Model | `nomic-embed-text:latest` |
| Configured model base | `nomic-embed-text` |
| Embedding dimensions | 768 |
| `topK` | 50 |
| `minSimilarity` | 0.50 |
| Embedding / name / email / phone / address weights | 0.60 / 0.15 / 0.10 / 0.10 / 0.05 |
| HIGH / MEDIUM bands | 0.85 / 0.70 |
| Persistence decision threshold | 0.70 |
| Guardrail address threshold (analysis only) | 0.70 |
| Sampling seed | 20261117 |
| Dataset SHA-256 | `01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52` |

The guardrail remains internal analysis metadata only. It was not adopted as a
production rule.

### 2.2 Reproduction

The baseline was reproduced by an isolated, test-only analyzer:

- `backend/src/test/java/com/smartdup/analysis/Phase644GapAnalysisTest.java`
- output: `backend/target/phase-6.4.4-analysis.json`

The analyzer calls the repository query directly with analysis-only values,
reuses the unchanged production scorer, canonicalizes pairs exactly as Phase
6.4.3 did, and reuses the frozen `ExternalValidationSampler`. It writes only to
`backend/target/` and issues no database write.

Exact reproduced values:

| Measure | Value |
| --- | ---: |
| Customers | 950 |
| Active embeddings | 950 |
| Raw candidate rows | 47,500 |
| Canonical unique pairs | 32,817 |
| Known positives present | 150 |
| Allocatable validation pairs | 2,103 |
| Required validation pairs | 4,250 |
| Shortage | 2,147 |
| `duplicate_pairs` | 0 |
| `duplicate_reviews` | 0 |
| Flyway version | V6 |

The shortage is reproducible and unchanged.

---

## 3. Structural shortages

Percentages are relative to the 32,817-pair canonical baseline population.

| Priority | Stratum | Target | Raw eligible | After reservations | Max allocation | Shortage | % of population | Classification |
| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 1 | `KNOWN_POSITIVES` | 150 | 150 | 150 | 150 | 0 | 0.4571% | NONE |
| 2 | `GUARDRAIL_EMAIL` | 500 | 0 | 0 | 0 | 500 | 0.0000% | ABSENT SIGNAL |
| 3 | `CURRENT_RULE_FP_RISK` | 500 | 66 | 59 | 59 | 441 | 0.2011% | SAMPLING + OVERLAP/RESERVATION |
| 4 | `NEAR_BOUNDARY_REJECTED` | 300 | 104 | 94 | 94 | 206 | 0.3169% | SAMPLING + OVERLAP/RESERVATION |
| 5 | `GUARDRAIL_PHONE` | 500 | 114 | 0 | 0 | 500 | 0.3474% | OVERLAP/RESERVATION + SAMPLING |
| 6 | `GUARDRAIL_ADDRESS` | 500 | 110 | 0 | 0 | 500 | 0.3352% | OVERLAP/RESERVATION + SAMPLING |
| 7 | `ADDRESS_BAND` | 300 | 2,142 | 2,019 | 300 | 0 | 6.5271% | NONE |
| 8 | `SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE` | 500 | 1,077 | 1,018 | 500 | 0 | 3.2818% | NONE |
| 9 | `RANDOM_CANDIDATES` | 1,000 | 32,817 | 31,714 | 1,000 | 0 | 100.0000% | NONE |

Interpretation:

- `GUARDRAIL_EMAIL` is not a sampling miss. The signal is absent from the
  dataset.
- `CURRENT_RULE_FP_RISK` and `NEAR_BOUNDARY_REJECTED` are primarily sampling
  shortages in the score band, with small additional losses from priority
  overlap.
- `GUARDRAIL_PHONE` and `GUARDRAIL_ADDRESS` are fully consumed by higher-priority
  strata, but each is also too small in raw terms to reach its 500-pair target.
- The remaining strata can be filled from the current surface.

No row was invented, duplicated, relabeled, or reassigned to hide a shortage.

---

## 4. Retrieval-surface experiments

All experiments were read-only and isolated. Production `topK=50`,
`minSimilarity=0.50`, weights, threshold, scoring formula, embeddings, dataset,
schema and Flyway state were not changed.

`minSimilarity=0.50`, `0.40`, and `0.30` produced identical results for every
`topK`. At each tested `topK`, the repository returned exactly `topK × 950`
directed rows, so lowering the similarity floor added no pairs.

| topK / minSim | Raw rows | Canonical pairs | Known positives | Same-name (≥0.999) | Phone evidence | Email evidence | Address ≥0.50 | Address ≥0.70 | Hybrid ≥0.65 | Hybrid ≥0.70 | Hybrid ≥0.75 | Allocatable |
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

The full unordered universe is `950 × 949 / 2 = 450,775` canonical pairs. It
was also evaluated directly and produced the same allocatable total: 2,103.

The raw stratum counts for the five blocked strata were unchanged at every
tested configuration:

| Stratum | Raw eligible at every tested configuration | After reservations |
| --- | ---: | ---: |
| `GUARDRAIL_EMAIL` | 0 | 0 |
| `CURRENT_RULE_FP_RISK` | 66 | 59 |
| `NEAR_BOUNDARY_REJECTED` | 104 | 94 |
| `GUARDRAIL_PHONE` | 114 | 0 |
| `GUARDRAIL_ADDRESS` | 110 | 0 |

Conclusion: a broader read-only surface cannot produce the missing validation
strata. It changes the denominator, not the evidence-bearing numerator.

---

## 5. Email investigation

The production email signal is exact normalized equality after trim, Unicode
NFKC, and lower-casing. There is no fuzzy email matching.

Findings:

| Measure | Value |
| --- | ---: |
| Distinct normalized email classes | 950 |
| Email collision groups | 0 |
| Email collision pairs | 0 |
| Email-evidence pairs in baseline surface | 0 |
| Email-evidence pairs in full universe | 0 |

Answers to the required questions:

1. Email similarity is always zero because every normalized email value is
   unique; no two customers share an email.
2. There are no duplicate or collision email values in the dataset.
3. The current candidate surface cannot expose email evidence under any `topK`
   or `minSimilarity` value, because evidence requires an exact shared email.
4. The email branch is impossible to validate with this dataset.
5. External validation therefore requires external data containing genuinely
   shared or unchanged email values. No synthetic collision was created.

Classification: `ABSENT SIGNAL`.

---

## 6. Phone investigation

The production phone signal is exact equality after formatting normalization
and Moroccan national-prefix handling.

Findings:

| Measure | Value |
| --- | ---: |
| Distinct normalized phone classes | 836 |
| Canonical phone collision groups | 114 |
| Canonical phone collision pairs | 114 |
| Cross-identity collision groups | 0 |
| Cross-identity collision pairs | 0 |
| Same-identity collision groups | 114 |
| Same-identity collision pairs | 114 |
| Cross-identity phone pairs in baseline surface | 0 |
| Same-identity phone pairs in baseline surface | 114 |
| Phone-evidence pairs in full universe | 114 |

Identity classification used hidden `original_id` roots only as a diagnostic
signal-characterization aid. It did not create labels and was not used to assign
or validate pairs.

Conclusions:

- Current retrieval cannot expose cross-identity phone collisions because none
  exist in the dataset.
- The 114 phone-evidence pairs are insufficient for a 500-pair stratum, are all
  same-identity generator relationships, and are fully reserved by
  higher-priority strata.
- External data is required for realistic cross-identity phone-collision
  scenarios.

---

## 7. Address investigation

Address similarity uses normalized fuzzy text similarity over the address field.

| Address threshold | Baseline pairs | Full-universe pairs |
| --- | ---: | ---: |
| ≥ 0.50 | 2,334 | 24,106 |
| ≥ 0.60 | 644 | 5,413 |
| ≥ 0.65 | 343 | 2,179 |
| ≥ 0.70 | 192 | 814 |
| ≥ 0.75 | 142 | 387 |
| ≥ 0.80 | 114 | 192 |

Broadening retrieval increases low and mid-band address-similar pairs,
including a rise from 192 to 814 pairs at `addressSimilarity >= 0.70`. However,
the `GUARDRAIL_ADDRESS` stratum also requires `hybridScore >= 0.70`; its raw
count remains 110 at every tested configuration and all 110 are reserved by
higher-priority strata.

The additional broad-surface address pairs therefore do not satisfy the
stratum definition and cannot fill the 500-pair shortage.

---

## 8. FP-risk population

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
| FP-risk pairs with generator-positive metadata (diagnostic only) | 7 | 7 |

The 7 generator-positive metadata matches are not independently validated
evidence. They were not treated as labels. The genuine high-risk non-duplicate
population is not established by this dataset, and 66 pairs are far below the
500-pair target.

The count does not increase when retrieval is broadened because the constraint
is the production score band, not candidate recall.

---

## 9. Maximum validation capacity

A. Current `topK=50` surface

- Unique real candidate pairs: 32,817
- Allocatable under protocol: 2,103

B. Broad retrieval surface

- Unique real candidate pairs: 32,817 → 450,775 across the tested matrix
- Allocatable under protocol: 2,103 in all 15 configurations

C. Full 950×950 unordered pair universe

- Unique real candidate pairs: 450,775
- Allocatable under protocol: 2,103

Explicit answer:

```text
Can the current 950-customer dataset support the complete 4,250-pair external validation plan?
NO
```

Why: the universe contains enough pairs in aggregate, but the protocol requires
evidence-specific strata. Email evidence is absent; phone collisions are only
same-identity; FP-risk and near-boundary populations are too small; phone and
address strata are fully consumed by reservations. No permissible retrieval
change creates the missing evidence.

`original_id` was not used to create labels, and synthetic metadata was not
counted as independently validated evidence.

---

## 10. External data requirements

### 10.1 REQUIRED — protocol- or acceptance-criteria-derived

| Requirement | Minimum |
| --- | ---: |
| Unique adjudicable pairs | 4,250 |
| Known positives for independent re-labeling | 150 |
| Adjudicated DUPLICATE pairs for recall gate | 300 |
| Adjudicated NOT_DUPLICATE pairs for FPR gate | 3,000 |
| `GUARDRAIL_EMAIL` pairs at hybrid ≥ 0.70 with email evidence | 500 |
| `CURRENT_RULE_FP_RISK` pairs | 500 |
| `NEAR_BOUNDARY_REJECTED` pairs | 300 |
| `GUARDRAIL_PHONE` pairs at hybrid ≥ 0.70 with phone evidence | 500 |
| `GUARDRAIL_ADDRESS` pairs at hybrid ≥ 0.70 with address ≥ 0.70 | 500 |
| `ADDRESS_BAND` pairs | 300 |
| `SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE` pairs | 500 |
| `RANDOM_CANDIDATES` | 1,000 |
| Reviewed pairs per high-risk stratum | 200 |
| Shared-email evidence pairs | 500 |
| Shared-phone evidence pairs | 500 |
| Similar-address evidence pairs | 500 |

These values come from the frozen 4,250-pair protocol and its acceptance gates.
They are not invented to compensate for the current dataset.

### 10.2 Minimum customers

No exact REQUIRED customer count is justified by the current evidence. The
minimum depends on collision rates, identity-group separation, holdout design,
and how many pairs satisfy both evidence and hybrid-score conditions.

Arithmetic lower bound from pair count alone: 93 unrelated customers satisfy
`n(n-1)/2 >= 4,250`. This is a RECOMMENDED lower bound only and is not
sufficient for the stratified protocol, because it does not supply 500 shared
email pairs, 500 shared phone pairs, or 3,000 NOT_DUPLICATE pairs.

A RECOMMENDED planning approach is to source a signal-rich external population
with independent identity groups and validate its collision/score yield in a
pilot before fixing the customer count.

### 10.3 RECOMMENDED — planning targets, not protocol-derived

| Requirement | Recommended minimum |
| --- | ---: |
| Changed-contact duplicate cases | 200 |
| Unchanged-contact duplicate cases | 200 |
| Missing-field cases | 200 |
| Same-name NOT_DUPLICATE cases | 200 |
| Shared-phone NOT_DUPLICATE cases | 200 |
| Shared-email NOT_DUPLICATE cases | 200 |
| Similar-address NOT_DUPLICATE cases | 200 |

The 200 planning figure is aligned with the protocol's minimum of 200 reviewed
pairs per high-risk stratum. These are RECOMMENDED, not REQUIRED, and no data
was created for them in this phase.

---

## 11. Proposed revised validation architecture

This is a proposal only. No existing protocol artifact was changed.

1. Keep the current 950-customer dataset and frozen Phase 6.4.3 artifacts
   untouched as the development surface and audit baseline.
2. Obtain separately authorized external data containing genuine shared-email,
   cross-identity shared-phone, similar-address, same-name, changed-contact,
   unchanged-contact, and missing-field cases.
3. Freeze a new dataset checksum and identity-group split manifest before any
   sampling. Do not mix development and final-holdout identity groups.
4. Generate embeddings for the external population only in a separately
   authorized future run. Do not regenerate the current 950 embeddings.
5. Reuse the unchanged production scorer, weights, threshold, and frozen
   stratum definitions. Do not adopt the guardrail.
6. Rebuild the 4,250-pair packet from the combined or external surface and
   require the sampler to be unblocked before any reviewer worksheet is issued.
7. Preserve blinding: no `original_id`, seed flag, identity group, production
   decision, guardrail result, score, threshold, or prior validation label is
   shown to reviewers.
8. Run independent two-reviewer adjudication plus adjudicator escalation.
9. Evaluate acceptance gates exactly as specified in the frozen protocol.

---

## 12. Risks

- More low-similarity pairs increase reviewer burden and label noise without
  filling evidence-specific strata.
- Broad surfaces can over-represent easy negatives and distort stratified
  prevalence.
- Shared-contact external data may concentrate many pairs in a few identity
  groups, weakening independence and bootstrap validity.
- Identity leakage between development and holdout would invalidate final
  metrics.
- Domain shift between synthetic generator data and external data could make
  current thresholds non-transferable.
- Missing contact fields can depress hybrid scores and hide evidence that the
  protocol intends to test.
- Added PII requires stricter access control and retention governance.
- Adopting the guardrail or changing weights/thresholds would invalidate the
  frozen evidence definition and all prior Phase 6.4 analysis.

---

## 13. Exact next step

Stop Phase 6.4.4.

Obtain explicit authorization and a signal-rich external dataset capable of
supplying the missing evidence-bearing strata, especially 500 email-evidence
pairs plus the FP-risk, near-boundary, cross-identity phone, and address-evidence
shortages. Then rerun Phase 6.4.3 from a clean state with a newly frozen dataset
checksum and identity-group split manifest.

Do not persist duplicates, start human labeling, adopt the guardrail, change
production configuration, create synthetic collisions, regenerate embeddings,
modify the dataset or schema, start Phase 6.4.5, or start Phase 6.5.

---

FINAL STATUS: `ANALYSIS COMPLETE — EXTERNAL_DATA_REQUIRED`
