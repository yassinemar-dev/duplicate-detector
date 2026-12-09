# Phase 6.4.1 — Independent Validation of Proposed Duplicate Guardrail

Phase: 6.4.1 (evaluation only)  
Status: VALIDATION COMPLETE — PRODUCTION UNCHANGED  
Production persistence executed: NO  
Phase 6.5 started: NO

## 1. Production rule and evaluated rule

### PRODUCTION RULE

```text
hybridScore >= 0.7
```

The production rule, weights, confidence bands, scoring service, persistence behavior, schema, Flyway version, customers, embeddings and model were not modified.

### EVALUATED RULE

```text
hybridScore >= 0.7 AND (phoneSimilarity > 0 OR emailSimilarity > 0 OR addressSimilarity >= 0.7)
```

This rule was evaluated offline only. It was not adopted.

A score-only comparison at 0.76 was also evaluated:

```text
hybridScore >= 0.76
```

## 2. Exact implementation reused

No scoring formula was reimplemented. The evaluation composed these existing implementations:

| Existing component | How it was reused |
| --- | --- |
| `CandidateRetrievalService` | Called for every active customer with the configured `topK` and `minSimilarity`; it internally calls the production hybrid scorer. |
| `HybridDuplicateScoringService` | Used directly for deterministic-sample pairs; it computes the authoritative weighted hybrid score. |
| `FieldSimilarityService` | Used inside the hybrid scorer for all field similarities, and directly to verify the synthetic email edge case. |
| `DuplicateScoringProperties` | Snapshot only; production weights and HIGH/MEDIUM bands were read, not changed. |
| `DuplicatePersistenceProperties` | Snapshot only; supplied the existing `0.70` decision threshold, `topK=50` and `minSimilarity=0.50`. |
| `CalibrationDatasetBuilder` | Built the 150 known positives plus 300 deterministic assumed negatives for each seed. |
| `ProxyEmbeddingService.similarity` | Reused the existing calibration cosine similarity utility for stored production vectors. |
| `DuplicateDecisionEvaluator` | Reused canonical pair identity and the existing higher-score direction preference. |
| `RecordEmbeddingRepository` | Read-only access to active stored vectors. |

`original_id` was used only to assign evaluation labels. It was not used by any decision rule.

Production configuration snapshot:

| Setting | Value |
| --- | ---: |
| Model | nomic-embed-text |
| Expected dimensions | 768 |
| Embedding weight | 0.6000 |
| Name weight | 0.1500 |
| Email weight | 0.1000 |
| Phone weight | 0.1000 |
| Address weight | 0.0500 |
| HIGH band | >=0.8500 |
| MEDIUM band | >=0.7000 |
| Decision threshold | 0.7000 |
| topK | 50 |
| minSimilarity | 0.5000 |

## 3. Main validation metrics

Population: full production candidate retrieval, 950 sources, 47500 raw candidate rows, 32817 canonical unordered pairs, 150/150 known positives present.

| Rule | TP | FP | FN | TN | Precision | Recall | F1 | Positive coverage | FPR | FNR |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| PRODUCTION RULE | 136 | 59 | 14 | 32608 | 0.6974 | 0.9067 | 0.7884 | 0.9067 | 0.0018 | 0.0933 |
| EVALUATED RULE | 129 | 0 | 21 | 32667 | 1.0000 | 0.8600 | 0.9247 | 0.8600 | 0.0000 | 0.1400 |
| EVALUATED RULE: higher threshold | 95 | 0 | 55 | 32667 | 1.0000 | 0.6333 | 0.7755 | 0.6333 | 0.0000 | 0.3667 |

EVALUATED RULE additional rates: positive coverage 0.8600, false-positive rate 0.0000, false-negative rate 0.1400.

## 4. Address-threshold sweep

The hybrid threshold was held constant at 0.7000.

| Rule | TP | FP | FN | Precision | Recall | F1 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Proposed guardrail, address >= 0.50 | 135 | 4 | 15 | 0.9712 | 0.9000 | 0.9343 |
| Proposed guardrail, address >= 0.60 | 133 | 3 | 17 | 0.9779 | 0.8867 | 0.9301 |
| Proposed guardrail, address >= 0.65 | 131 | 1 | 19 | 0.9924 | 0.8733 | 0.9291 |
| Proposed guardrail, address >= 0.70 | 129 | 0 | 21 | 1.0000 | 0.8600 | 0.9247 |
| Proposed guardrail, address >= 0.75 | 128 | 0 | 22 | 1.0000 | 0.8533 | 0.9209 |
| Proposed guardrail, address >= 0.80 | 126 | 0 | 24 | 1.0000 | 0.8400 | 0.9130 |
## 5. Ablation results

Ablations used `addressSimilarity >= 0.7000` wherever an address component is enabled.

| Rule | TP | FP | FN | Precision | Recall | F1 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A: phone only | 114 | 0 | 36 | 1.0000 | 0.7600 | 0.8636 |
| B: email only | 0 | 0 | 150 | 0.0000 | 0.0000 | 0.0000 |
| C: address only, address >= 0.70 | 110 | 0 | 40 | 1.0000 | 0.7333 | 0.8462 |
| D: phone OR address, address >= 0.70 | 129 | 0 | 21 | 1.0000 | 0.8600 | 0.9247 |
| E: email OR address, address >= 0.70 | 110 | 0 | 40 | 1.0000 | 0.7333 | 0.8462 |
| F: phone OR email OR address, address >= 0.70 | 129 | 0 | 21 | 1.0000 | 0.8600 | 0.9247 |

Signal verification at the PRODUCTION RULE (candidate universe):

| Signal | TP mean | FP mean | Verification |
| --- | ---: | ---: | --- |
| embeddingSimilarity | 0.9742 | 0.9306 | high for both classes |
| nameSimilarity | 0.6816 | 0.9820 | FP mean exceeds TP mean |
| emailSimilarity | 0.0000 | 0.0000 | email evidence count: TP=0, FP=0 |
| phoneSimilarity | 0.8382 | 0.0000 | phone evidence count: TP=114, FP=0 |
| addressSimilarity | 0.7918 | 0.2912 | separates TP from FP |
| hybridScore | 0.8102 | 0.7202 | production score |

## 6. Edge-case analysis

| Case | Description | Representative pair | Hybrid | Name | Email | Phone | Address | EVALUATED RULE | Why |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | --- | --- |
| A | Same name, different phone/email/address | 69 / 127 | 0.7012 | 1.0000 | 0.0000 | 0.0000 | 0.1905 | non-duplicate | Non-duplicate: hybrid score 0.7012 passes, but phone=0.00, email=0.00 and address=0.1905 provide no enabled evidence branch. |
| B | Same name and same phone | -1 / -2 | 0.8200 | 1.0000 | 0.0000 | 1.0000 | 0.0000 | duplicate | Duplicate: hybrid score 0.8200 passes and phone evidence is present. |
| C | Same name and same address but different phone/email | -1 / -2 | 0.7700 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | duplicate | Duplicate: hybrid score 0.7700 passes and address >= 0.70 is present. |
| D | Different name and same phone | 81 / 917 | 0.8770 | 0.9375 | 0.0000 | 1.0000 | 0.8182 | duplicate | Duplicate: hybrid score 0.8770 passes and phone evidence OR address >= 0.70 is present. |
| E | Different name and same email | -1 / -2 | 0.8000 | 0.6667 | 1.0000 | 0.0000 | 0.0000 | duplicate | Duplicate: hybrid score 0.8000 passes and email evidence is present. |
| F | Very high embedding similarity with no contact/address evidence | 378 / 838 | 0.7531 | 0.9167 | 0.0000 | 0.0000 | 0.4737 | non-duplicate | Non-duplicate: hybrid score 0.7531 passes, but phone=0.00, email=0.00 and address=0.4737 provide no enabled evidence branch. |

Source detail: A = observed candidate pair; B = in-memory construction from production field-similarity services; C = not observed in the candidate set; in-memory construction; D = observed candidate pair; E = in-memory construction; no real email match exists in this dataset; F = observed candidate pair.

## 7. Multi-seed stability

The 150 positive relationships were held constant. Only assumed negatives were re-sampled with seeds 42, 43, 44, 45, 46 (300 negatives per seed).

| Seed | Positives | Negatives | Current TP | Current FP | Guardrail TP | Guardrail FP | Precision | Recall | F1 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 42 | 150 | 300 | 136 | 0 | 129 | 0 | 1.0000 | 0.8600 | 0.9247 |
| 43 | 150 | 300 | 136 | 0 | 129 | 0 | 1.0000 | 0.8600 | 0.9247 |
| 44 | 150 | 300 | 136 | 0 | 129 | 0 | 1.0000 | 0.8600 | 0.9247 |
| 45 | 150 | 300 | 136 | 0 | 129 | 0 | 1.0000 | 0.8600 | 0.9247 |
| 46 | 150 | 300 | 136 | 0 | 129 | 0 | 1.0000 | 0.8600 | 0.9247 |

Aggregate: mean precision 1.0000, mean recall 0.8600, mean F1 0.9247, min/max FP 0/0, total FP 0, min/max TP 129/129.

## 8. Precision/recall/F1 comparison

| Configuration | TP | FP | FN | Precision | Recall | F1 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| PRODUCTION RULE | 136 | 59 | 14 | 0.6974 | 0.9067 | 0.7884 |
| EVALUATED RULE | 129 | 0 | 21 | 1.0000 | 0.8600 | 0.9247 |
| EVALUATED RULE: higher threshold | 95 | 0 | 55 | 1.0000 | 0.6333 | 0.7755 |

## 9. Is FP=0 stable?

FP=0 was observed on the full candidate universe and for every deterministic negative seed. That is stable within this synthetic evaluation dataset. It is not yet sufficient evidence of real-world robustness: the negative labels are assumed rather than adjudicated, the positives are 150 synthetic seed relationships, and the address cut-off was selected from a grid on the same data.

## 10. Risks and limitations

- The address threshold lies just above the highest observed false-positive address similarity; small distribution shifts could reintroduce FPs.
- Email evidence never fires on this dataset, so the email branch is unverified by real positives or real false positives.
- Phone evidence is the main discriminator, but a shared phone alone is not proof of identity in general data.
- Same name/same address pairs with different contacts would be classified as duplicates by the EVALUATED RULE; this behavior was inspected in edge case C.
- Candidate retrieval is restricted to `topK=50` and `minSimilarity=0.50`; pairs outside that retrieval surface are not represented.
- No manually adjudicated non-duplicate set, holdout population, or independent dataset was available in this phase.

## 11. Final recommendation

NEEDS_MORE_VALIDATION

Keep the PRODUCTION RULE unchanged. The EVALUATED RULE is promising on this synthetic dataset, but FP=0 has not been shown to generalize beyond it. Before any adoption, validate on independently sourced or human-adjudicated negative pairs, include realistic contact collisions, and choose the address cut-off on a holdout set rather than the evaluation set.

## 12. Integrity confirmations

| Check | Result |
| --- | --- |
| Production scoring code | unchanged |
| Production weights and bands | unchanged |
| Production decision threshold | unchanged |
| Persistence workflow | not called |
| duplicate_pairs | 0 |
| duplicate_reviews | 0 |
| Flyway | V6 |
| Active embeddings | 950 |

