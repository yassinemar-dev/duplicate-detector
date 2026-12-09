# Phase 6.2 — Real embedding calibration report

> **Embedding mode:** `REAL_PRODUCTION_EMBEDDINGS (nomic-embed-text, 768 dims; active stored pgvector rows, CALIBRATION_PROXY NOT used)`
>
> This evaluation reads the active stored `nomic-embed-text` production embeddings for all evaluation customers. No `CALIBRATION_PROXY` vector and no Ollama call is used. The results validate the scoring pipeline against real production embeddings, subject to the limitations below.

## Dataset

| Item | Value |
| --- | ---: |
| Customers | 950 |
| Labelled seed duplicates | 150 |
| Positive pairs (`duplicate -> original_id`) | 150 |
| Sampled negative pairs | 300 |
| Deterministic negative seed | 42 |
| Reference review threshold | 0.7000 |

Negatives are sampled uniformly from the full customer population with rejection of self-pairs, same known identity, known positive pairs and duplicate pairs. They are assumed negatives, not manually adjudicated non-duplicates.

## Threshold evaluation — current weights

| Threshold | Precision | Recall | F1 | Accuracy | Specificity | FPR | FNR | TP | FP | TN | FN |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0.5000 | 0.3641 | 1.0000 | 0.5338 | 0.4178 | 0.1267 | 0.8733 | 0.0000 | 150 | 262 | 38 | 0 |
| 0.5500 | 0.6881 | 1.0000 | 0.8152 | 0.8489 | 0.7733 | 0.2267 | 0.0000 | 150 | 68 | 232 | 0 |
| 0.6000 | 0.9804 | 1.0000 | 0.9901 | 0.9933 | 0.9900 | 0.0100 | 0.0000 | 150 | 3 | 297 | 0 |
| 0.6500 | 1.0000 | 0.9733 | 0.9865 | 0.9911 | 1.0000 | 0.0000 | 0.0267 | 146 | 0 | 300 | 4 |
| 0.7000 | 1.0000 | 0.9067 | 0.9510 | 0.9689 | 1.0000 | 0.0000 | 0.0933 | 136 | 0 | 300 | 14 |
| 0.7500 | 1.0000 | 0.7533 | 0.8593 | 0.9178 | 1.0000 | 0.0000 | 0.2467 | 113 | 0 | 300 | 37 |
| 0.8000 | 1.0000 | 0.4933 | 0.6607 | 0.8311 | 1.0000 | 0.0000 | 0.5067 | 74 | 0 | 300 | 76 |
| 0.8500 | 1.0000 | 0.3800 | 0.5507 | 0.7933 | 1.0000 | 0.0000 | 0.6200 | 57 | 0 | 300 | 93 |
| 0.9000 | 0.0000 | 0.0000 | 0.0000 | 0.6667 | 1.0000 | 0.0000 | 1.0000 | 0 | 0 | 300 | 150 |
| 0.9500 | 0.0000 | 0.0000 | 0.0000 | 0.6667 | 1.0000 | 0.0000 | 1.0000 | 0 | 0 | 300 | 150 |

### Current-weight operating points

| Selection | Threshold | Precision | Recall | F1 | TP | FP | TN | FN |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Best F1 | 0.6000 | 0.9804 | 1.0000 | 0.9901 | 150 | 3 | 297 | 0 |
| Best precision | 0.6500 | 1.0000 | 0.9733 | 0.9865 | 146 | 0 | 300 | 4 |
| Best recall | 0.6000 | 0.9804 | 1.0000 | 0.9901 | 150 | 3 | 297 | 0 |
| At reference review threshold | 0.7000 | 1.0000 | 0.9067 | 0.9510 | 136 | 0 | 300 | 14 |

## Weight evaluation

Weights are embedding/name/email/phone/address percentages. Each configuration is evaluated over the full threshold grid; the table shows its best-F1 point.

| Configuration | Weights | Best F1 threshold | Precision | Recall | F1 | FP | FN |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A - Current | 60/15/10/10/5 | 0.6000 | 0.9804 | 1.0000 | 0.9901 | 3 | 0 |
| B - Embedding-heavy | 70/10/5/10/5 | 0.7000 | 1.0000 | 1.0000 | 1.0000 | 0 | 0 |
| C - Field-balanced | 50/20/10/15/5 | 0.5500 | 0.9867 | 0.9867 | 0.9867 | 2 | 2 |
| D - Identity-heavy | 40/20/15/20/5 | 0.5000 | 1.0000 | 0.9200 | 0.9583 | 0 | 12 |

Best configuration by best-F1 (ties keep the earlier configuration): **B - Embedding-heavy**, 70/10/5/10/5.

### Weight configurations at the reference review threshold (0.7000)

| Configuration | Precision | Recall | F1 | TP | FP | TN | FN |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| A - Current | 1.0000 | 0.9067 | 0.9510 | 136 | 0 | 300 | 14 |
| B - Embedding-heavy | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| C - Field-balanced | 1.0000 | 0.7867 | 0.8806 | 118 | 0 | 300 | 32 |
| D - Identity-heavy | 1.0000 | 0.5000 | 0.6667 | 75 | 0 | 300 | 75 |

## Hybrid-score distributions — current weights

| Group | Count | Min | Max | Mean | Median | P25 | P75 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Known positives | 150 | 0.6335 | 0.8770 | 0.7961 | 0.7825 | 0.7501 | 0.8588 |
| Sampled negatives | 300 | 0.4412 | 0.6185 | 0.5300 | 0.5300 | 0.5121 | 0.5460 |

Positive/negative overlap region: **none**.

## Field signal distributions

| Signal | Group | Mean | Median | P25 | P75 |
| --- | --- | ---: | ---: | ---: | ---: |
| embeddingSimilarity | positive | 0.9753 | 0.9770 | 0.9691 | 0.9855 |
| embeddingSimilarity | negative | 0.8115 | 0.8128 | 0.7921 | 0.8337 |
| nameSimilarity | positive | 0.6355 | 0.8708 | 0.2308 | 0.9231 |
| nameSimilarity | negative | 0.2003 | 0.1875 | 0.1333 | 0.2500 |
| emailSimilarity | positive | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| emailSimilarity | negative | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| phoneSimilarity | positive | 0.7600 | 1.0000 | 1.0000 | 1.0000 |
| phoneSimilarity | negative | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| addressSimilarity | positive | 0.7927 | 0.8297 | 0.7375 | 0.8571 |
| addressSimilarity | negative | 0.2619 | 0.2414 | 0.1869 | 0.3204 |
| hybridScore | positive | 0.7961 | 0.7825 | 0.7501 | 0.8588 |
| hybridScore | negative | 0.5300 | 0.5300 | 0.5121 | 0.5460 |

## Real embedding coverage

| Check | Value |
| --- | ---: |
| Configured model | nomic-embed-text |
| Expected dimensions | 768 |
| Customers | 950 |
| Total embedding rows | 950 |
| Active production rows for configured model | 950 |
| Customers with active production embedding | 950 |
| Customers missing active production embedding | 0 |
| Duplicate active customers | 0 |
| Wrong-model active rows | 0 |
| Wrong-dimension rows | 0 |
| Invalid-vector rows | 0 |
| Invalid-hash rows | 0 |

## Confidence using current production thresholds

HIGH >= 0.8500, MEDIUM >= 0.7000, LOW < 0.7000.

| Group | Count | HIGH | MEDIUM | LOW |
| --- | ---: | ---: | ---: | ---: |
| Known positives | 150 | 57 | 79 | 14 |
| Sampled negatives | 300 | 0 | 0 | 300 |

## Limitations

- The embedding signal is the real stored production vector; no calibration proxy was used in this evaluation.
- All 950 customers were covered by active production embeddings at evaluation time; the coverage table records the check.
- Negatives are sampled assumed negatives from different known identities, not human-adjudicated non-duplicates.
- Pair-level evaluation assumes the candidate pair is already retrieved; it does not measure all-pairs candidate-generation recall.
- The sample is synthetic and the negative sample is finite; differences between weight configurations may not be statistically significant.
- No production scoring configuration was changed by this report.

# Phase 6.2 vs Phase 5.3 — embedding-source comparison

Both columns use the same labelled pairs, deterministic negative seed, field similarities, weight configurations, evaluator and threshold grid. Only the embedding signal differs: `CALIBRATION_PROXY` versus stored `nomic-embed-text` production vectors.

| Metric | CALIBRATION_PROXY (Phase 5.3) | REAL nomic-embed-text (Phase 6.2) |
| --- | ---: | ---: |
| Positive pairs | 150 | 150 |
| Negative pairs | 300 | 300 |
| Deterministic seed | 42 | 42 |
| Best-F1 threshold | 0.5500 | 0.6000 |
| Best-F1 precision | 1.0000 | 0.9804 |
| Best-F1 recall | 1.0000 | 1.0000 |
| Best-F1 F1 | 1.0000 | 0.9901 |
| At reference review threshold | 0.7000 | 0.7000 |
| TP at review threshold | 82 | 136 |
| FP at review threshold | 0 | 0 |
| TN at review threshold | 300 | 300 |
| FN at review threshold | 68 | 14 |
| Precision at review threshold | 1.0000 | 1.0000 |
| Recall at review threshold | 0.5467 | 0.9067 |
| F1 at review threshold | 0.7069 | 0.9510 |
| Positive hybrid mean | 0.7176 | 0.7961 |
| Negative hybrid mean | 0.2625 | 0.5300 |
| Positive/negative overlap region | none | none |
| Positive embedding-similarity mean | 0.8444 | 0.9753 |
| Negative embedding-similarity mean | 0.3657 | 0.8115 |

## F1 by threshold

| Threshold | Proxy precision | Proxy recall | Proxy F1 | Real precision | Real recall | Real F1 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0.5000 | 1.0000 | 1.0000 | 1.0000 | 0.3641 | 1.0000 | 0.5338 |
| 0.5500 | 1.0000 | 1.0000 | 1.0000 | 0.6881 | 1.0000 | 0.8152 |
| 0.6000 | 1.0000 | 0.9200 | 0.9583 | 0.9804 | 1.0000 | 0.9901 |
| 0.6500 | 1.0000 | 0.8733 | 0.9324 | 1.0000 | 0.9733 | 0.9865 |
| 0.7000 | 1.0000 | 0.5467 | 0.7069 | 1.0000 | 0.9067 | 0.9510 |
| 0.7500 | 1.0000 | 0.4600 | 0.6301 | 1.0000 | 0.7533 | 0.8593 |
| 0.8000 | 1.0000 | 0.0267 | 0.0519 | 1.0000 | 0.4933 | 0.6607 |
| 0.8500 | 0.0000 | 0.0000 | 0.0000 | 1.0000 | 0.3800 | 0.5507 |
| 0.9000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| 0.9500 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |

This is pair-level scoring evaluation. Candidate-generation recall is not measured by this comparison.

