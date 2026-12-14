# Phase 6.4.2 — Validation Readiness & Robustness Assessment

Phase: 6.4.2 (analysis only)  
Status: ASSESSMENT COMPLETE — PRODUCTION UNCHANGED  
Production persistence executed: NO  
Guardrail authorized for production: NO  
Phase 6.5 started: NO

This phase assesses what additional validation is required before duplicate
persistence can be authorized. It does not implement the guardrail, change any
threshold, change any weight, modify the dataset, regenerate embeddings,
create a migration, or persist a duplicate pair.

---

## 1. Current validation methodology

### Files inspected

- `backend/src/main/java/com/smartdup/calibration/CalibrationDatasetBuilder.java`
- `backend/src/main/java/com/smartdup/calibration/CalibrationEvaluator.java`
- `backend/src/main/java/com/smartdup/calibration/RealEmbeddingCalibrationService.java`
- `backend/src/main/java/com/smartdup/guardrailvalidation/*`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateDecisionEvaluator.java`
- `backend/src/main/java/com/smartdup/duplicatepersistence/DuplicateValidationService.java`
- `backend/src/main/java/com/smartdup/service/CandidateRetrievalService.java`
- `backend/src/main/java/com/smartdup/service/HybridDuplicateScoringService.java`
- `backend/src/main/java/com/smartdup/service/FieldSimilarityService.java`
- `backend/src/main/java/com/smartdup/service/TextRepresentationBuilder.java`
- `docs/duplicate-decision-analysis.md`
- `docs/duplicate-guardrail-validation.md`
- `datasets/README.md`
- `scripts/generate_data.py`
- `docs/candidate-recall-report.md`
- Existing evidence artifacts under `docs/duplicate-decision-analysis-evidence/`

### 1.1 How positives are generated

`CalibrationDatasetBuilder.build(...)` selects every customer with
`is_seed_duplicate = true`, requires a non-null `original_id`, verifies that the
original customer exists, and creates one positive `CalibrationPair` for the
`duplicate -> original` relationship.

The current dataset contains:

- 950 customers total;
- 800 original customers;
- 150 seed duplicates;
- 150 known `duplicate -> original` relationships;
- 800 identity groups when each original and its duplicates are grouped by
  identity root;
- 150 identity groups containing one original and one duplicate;
- 650 identity groups containing one original only.

`GuardrailValidationService.positiveKeys(...)` labels a canonical pair as
positive when one customer's `original_id` points to the other. Positives are
therefore direct generator relationships, not independently adjudicated
relationships.

### 1.2 How negatives are generated

`CalibrationDatasetBuilder` creates assumed negatives with a seeded
`java.util.Random` sampler. Each draw picks two customers uniformly from the
full customer population and rejects:

- self-pairs;
- pairs with the same known identity root;
- known positive pairs in either direction;
- duplicate pair keys.

For each seed, 300 unique assumed negatives are produced. Seeds `42`–`46` were
used in Phase 6.4.1. The positives are identical across all seeds; only the
assumed negative sample changes.

In the full candidate-universe evaluation, negatives are not sampled by
`CalibrationDatasetBuilder`. They are all canonical retrieved pairs that are not
one of the 150 direct `original_id` relationships. These pairs are treated as
negative without manual review.

### 1.3 How candidate pairs are selected

`GuardrailValidationService.buildCandidatePopulation(...)`:

1. Reads active customer IDs for model `nomic-embed-text` from
   `RecordEmbeddingRepository`.
2. Calls `CandidateRetrievalService.findCandidates(sourceId, 50, 0.50)` for each
   of the 950 source customers.
3. `CandidateRetrievalService` first applies the pgvector similarity query with
   `minSimilarity=0.50` and `topK=50`, then calls the production hybrid scorer
   for each returned candidate.
4. `DuplicateDecisionEvaluator.decide(..., 0.0)` is used to keep every retrieved
   candidate, not only pairs above the persistence threshold.
5. `DuplicatePairKey` canonicalizes direction as `(min(id), max(id))`.
6. `DuplicateDecisionEvaluator.prefer(...)` keeps the higher-scoring discovery
   direction; ties use the lower source ID.

This produced:

- 950 source customers;
- 47,500 raw candidate rows;
- 32,817 canonical unordered pairs;
- 150/150 known positives present;
- 32,667 cross-identity assumed negatives.

No same-identity non-direct sibling pairs were present in the canonical
candidate set.

### 1.4 How thresholds are evaluated

`CalibrationEvaluator`:

- scans thresholds `0.50, 0.55, ..., 0.95`;
- computes each pair score as the weighted sum in
  `CalibrationWeights.hybrid(...)`;
- computes confusion matrices with `score >= threshold`;
- reports best F1, best precision and best recall on the same signals;
- treats the first weight configuration as current production.

`RealEmbeddingCalibrationService` combines stored production embeddings,
`CalibrationDatasetBuilder`, `FieldSimilarityService`, the production weight
configuration and `CalibrationEvaluator`. It reads only.

`GuardrailValidationService` evaluates:

- `PRODUCTION RULE`: `hybridScore >= 0.70`;
- `EVALUATED RULE`: `hybridScore >= 0.70 AND (phoneSimilarity > 0 OR emailSimilarity > 0 OR addressSimilarity >= 0.70)`;
- score-only `0.76`;
- address grid `0.50, 0.60, 0.65, 0.70, 0.75, 0.80`;
- six ablations;
- five deterministic negative seeds.

### 1.5 How FP/FN are calculated

`GuardrailMetrics.from(...)` applies a rule predicate to each labelled pair:

- positive and predicted positive: TP;
- positive and predicted negative: FN;
- negative and predicted positive: FP;
- negative and predicted negative: TN.

For the candidate universe, "positive" means a direct `original_id`
relationship. For seed datasets, "positive" comes from
`CalibrationPair.positive()`. Neither source is externally adjudicated.

### 1.6 Current measured result — context only

| Rule | TP | FP | FN | TN | Precision | Recall | F1 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `PRODUCTION RULE` | 136 | 59 | 14 | 32,608 | 0.6974 | 0.9067 | 0.7884 |
| `EVALUATED RULE` | 129 | 0 | 21 | 32,667 | 1.0000 | 0.8600 | 0.9247 |
| Score-only `0.76` | 95 | 0 | 55 | 32,667 | 1.0000 | 0.6333 | 0.7755 |

These numbers are reproducible on this synthetic dataset. They are not evidence
of production-grade robustness.

---

## 2. Validation leakage/bias assessment

| ID | Source of leakage or optimistic bias | Assessment |
| --- | --- | --- |
| B1 | Synthetic positive labels | All 150 positives come from the generator's `original_id`; no independent human or external confirmation exists. |
| B2 | Fixed generator and fixed seed | A single deterministic script with `SEED=42` produced all records. The noise patterns are known and finite. |
| B3 | Assumed negatives | 32,667 candidate negatives and 300 negatives per seed are unlabelled. Undiscovered real duplicates would be counted as negatives. |
| B4 | No adjudicated non-duplicates | Same-name and high-similarity pairs are treated as non-duplicates because the generator did not link them, not because a reviewer ruled them out. |
| B5 | Threshold selected from same data | Address `0.70` was selected after observing the same candidate-universe sweep; this is in-sample threshold selection. |
| B6 | Multiple comparisons | Phase 6.4 and 6.4.1 compared many thresholds, ablations and strategies on the same records; the best observed point estimate is optimistically biased. |
| B7 | Small FP margin | The highest production false-positive address similarity is `0.6875`; the chosen cut-off `0.70` clears it by only `0.0125`. Small drift could reintroduce FPs. |
| B8 | Multi-seed is not independent validation | Seeds 42–46 reuse the same 150 positives, same customers, same embeddings, same scoring formula and same threshold. They only resample assumed negatives. |
| B9 | Candidate retrieval conditioning | Evaluation is limited to pgvector `topK=50`, `minSimilarity=0.50`. Pairs outside that surface are unseen, and the embedding input is built from the same name/email/phone/address/city fields used in scoring. |
| B10 | Embedding text construction | `TextRepresentationBuilder` emits `name`, `email`, `phone`, `address` and `city` in fixed labelled order. Repeated names can directly inflate cosine similarity between distinct records. |
| B11 | TN dominance | 32,608 TNs dominate the candidate universe. FPR and precision are sensitive to prevalence, which is unknown in real data. Seed sets use an artificial 150/300 positive-to-negative ratio. |
| B12 | Direction preference | The canonical pair keeps the higher-scoring discovery direction. This matches production but is mildly optimistic versus arbitrary direction selection. |
| B13 | Label/identity inconsistency risk | `CalibrationDatasetBuilder` excludes same-identity negatives, but the candidate-universe evaluation labels only direct duplicate-original pairs. No sibling pairs occurred here, but the methodology is not structurally identical. |
| B14 | Synthetic contact uniqueness | All 950 emails and raw addresses are unique; no different people share email, phone or address. Phone canonical collisions occur only inside known positive pairs. |
| B15 | email branch unverified | Email exact-match similarity is `0.0` for all observed positives and all observed negatives. The email branch never fires on real evaluation data. |
| B16 | Edge-case construction | Synthetic edge cases B, C and E use in-memory records and assumed labels. They show rule mechanics, not field-realistic performance. |
| B17 | No full-system outcome | No review, merge, idempotency or post-merge customer outcome is evaluated. Pair-level candidate correctness is not the same as safe persistence. |
| B18 | No distribution shift | No missing fields, real typo variety, international formats, shared household contacts, organizational addresses, locale drift or OOD names are represented. |

Overall: the current validation is internally consistent and read-only, but it
is a single-dataset, in-sample, synthetic assessment. Its zero-FP result is
stable only under the generator's label and sampling assumptions.

---

## 3. Synthetic vs held-out vs adjudicated validation

### Level 1 — Synthetic validation

Current Level 1 evidence:

- 150 synthetic positives;
- 300 deterministic assumed negatives per seed;
- seeds `42`–`46`;
- full candidate universe of 32,817 canonical pairs;
- real stored `nomic-embed-text` embeddings;
- production scoring services reused without modification.

Strength: verifies mechanics, reproducibility, candidate availability and
relative behavior inside the synthetic corpus.

Limitation: cannot establish external precision, false-positive robustness or
threshold generalization.

### Level 2 — Held-out synthetic validation

A mechanical group-level split is possible because identity roots exist: 800
groups, with 150 groups containing one duplicate pair and 650 singleton groups.
A valid future split must assign an entire identity root to one side only.
Randomly splitting individual rows would place a duplicate and its original in
different splits and must not be used.

However, the current dataset cannot support a genuinely held-out Level 2
validation:

- there is only one synthetic generation process and one fixed seed;
- there is no second independent generation batch;
- the "holdout" positives would use the same `original_id` mechanism and the
  same finite noise rules;
- negatives would still be assumed, not adjudicated;
- only 150 positive groups exist, so a holdout would be small;
- any address threshold learned on one subset would still be tuned to the same
  generator.

Therefore no valid Level 2 split is invented here. A meaningful Level 2 would
require a second independently generated batch with a different generation
seed and, at minimum, independently reviewed boundary negatives.

### Level 3 — Independently adjudicated validation

Level 3 requires each candidate pair to receive one of these labels:

- `DUPLICATE`
- `NOT_DUPLICATE`
- `UNCERTAIN`

Labels must come from two independent blinded reviewers with a third adjudicator
for disagreements. `original_id`, the candidate rule version and the proposed
guardrail threshold must be hidden from reviewers. No label may be fabricated or
inferred solely from the generator. Section 9 defines the exact sample and
protocol.

---

## 4. Dataset limitations

### Population structure

| Property | Value |
| --- | ---: |
| Rows | 950 |
| Originals | 800 |
| Seed duplicates | 150 |
| Known positive relationships | 150 |
| Identity groups | 800 |
| Identity groups with one duplicate | 150 |
| Singleton identity groups | 650 |
| Distinct raw names | 905 |
| Repeated-name groups | 35 |
| Rows in repeated-name groups | 80 |
| Unordered same-name pairs, all rows | 57 |
| Unordered same-name pairs, originals only | 56 |
| Distinct emails | 950 |
| Distinct raw addresses | 950 |
| Distinct normalized addresses | 950 |
| Distinct canonical phones | 836 |
| Canonical phone repeated groups | 114 |

The 114 canonical phone repeats are reformatting matches inside known positive
pairs. There are no cross-identity canonical phone matches in the candidate set.

### Field and scenario coverage

| Required scenario | Current evidence | Sufficiency |
| --- | --- | --- |
| Same person with changed phone | 36/150 positives have different canonical phone; 114/150 are only reformatting matches | Partial |
| Same person with changed email | 150/150 positives; no positive has an unchanged exact email | Partial; no unchanged-email positive exists |
| Same person with changed address | 150/150 positives by normalized text; address similarity range `0.4737`–`0.9259` | Partial |
| Same person with multiple changed fields | 150/150 have at least two changed fields; 36/150 have all four name/email/phone/address changed | Present but synthetic |
| Different people with same name | 56 same-name original pairs; 57 same-name candidate negatives; 51 of the 59 production FPs have `nameSimilarity=1.0` | Present but unadjudicated |
| Different people with similar addresses | 2,185 candidate negatives have address `>=0.50`; 71 have `>=0.70`; highest production FP address is `0.6875` | Present but unadjudicated |
| Different people with similar phone numbers | 0 cross-identity candidate pairs with `phoneSimilarity > 0` | Absent |
| Different people with high embedding similarity | 1,155 candidate negatives have embedding `>=0.90`; 11 `>=0.95`; 1 `>=0.98`; 59 pass `0.70` | Present but unadjudicated |
| Legitimate same-name customers | 57 same-name pairs are marked distinct by generator metadata only | Absent as verified real-world labels |

### Missing realistic variation

The dataset does not contain:

- real duplicate records with unchanged email or address;
- two distinct real customers sharing a phone number;
- two distinct real customers sharing an email address;
- shared household or organizational addresses;
- real address abbreviations beyond the generator's fixed rules;
- real name collisions beyond the limited Faker/Moroccan name pool;
- missing fields, placeholder values or formatting drift;
- non-French/Moroccan locale patterns;
- adversarial cross-field conflicts such as same phone but different name and
  address, or same name/address but different contacts;
- any independent confirmation that the repeated-name pairs are true
  non-duplicates.

The synthetic repeated-name pairs expose a real risk — name and embedding
similarity can mislead — but they are not a substitute for labels.

---

## 5. Threshold-selection analysis

Choosing `addressSimilarity >= 0.70` after observing the same candidate-universe
sweep introduces threshold-selection bias.

Evidence:

- the grid `0.50, 0.60, 0.65, 0.70, 0.75, 0.80` was evaluated on the same data;
- `0.70` is the first tested grid point with zero FPs;
- `0.65` still has one FP;
- the observed FP maximum address similarity is `0.6875`, only `0.0125` below
  the selected cut-off;
- earlier Phase 6.4 analysis also used the same candidate evidence to inspect
  lower address thresholds;
- no untouched holdout was used to confirm the selected cut-off.

This means `FP=0` is partly a consequence of selecting a boundary that separates
the observed synthetic classes. It does not establish that the same boundary
will separate real classes.

### Offline methodology proposal with separated selection and evaluation

1. Freeze scoring code, weights, model, `topK=50`, `minSimilarity=0.50` and the
   candidate-generation snapshot.
2. Build an adjudicated dataset with identity-group separation.
3. Split by identity root into a threshold-development set and a final holdout.
   No identity group may appear in both.
4. Pre-register the address grid and the objective. For example: choose the
   lowest address threshold whose development-set upper confidence bound on FPR
   satisfies the application limit while maximizing recall.
5. Select and lock the address threshold using development data only.
6. Evaluate the locked rule once on the untouched holdout.
7. Report confidence intervals and stratum-level results.
8. If the holdout influences any further threshold or rule change, treat it as
   consumed development data and obtain a new holdout.

This methodology is a proposal only. No production configuration was changed.

---

## 6. Validation matrix

| Validation dimension | Current evidence | Strength | Missing evidence | Required before production |
| --- | --- | --- | --- | --- |
| Candidate recall | Recall@50 = 150/150 on synthetic positives; all known originals ranked first by pgvector | Moderate for synthetic mechanics | Independent positives; recall outside topK50; real changed-contact cases | Adjudicated duplicate set with recall measured through the full retrieval surface |
| Embedding quality | 950/950 active embeddings; all synthetic positives have embedding `>=0.90` | Moderate for corpus integrity | Out-of-distribution text, real duplicates with major field changes, semantically similar non-duplicates | External embeddings evaluated on adjudicated duplicate and non-duplicate pairs |
| Field similarity | Production services reused; phone `114/150` TP, email `0`, address separates TP/FP synthetically | Weak to moderate | Real phone/email collisions, address drift, cross-field conflicts | Adjudicated field-level evidence across all guardrail branches |
| Threshold | Address sweep performed; `0.70` first zero-FP point | Weak because selected in-sample | Holdout-selected threshold; confidence interval; drift margin | Pre-registered selection on development data and one final locked holdout evaluation |
| Guardrail | Candidate universe TP 129, FP 0, FN 21; seeds 42–46 all FP 0 | Weak for external robustness | Independent labels; high-risk strata; prevalence-weighted precision | Locked rule evaluated once on adjudicated holdout against acceptance criteria |
| False positives | 59 current-rule FPs characterized; guardrail removes all observed FPs | Weak for generalization | Adjudicated non-duplicates, phone/email collisions, same-name review, address drift | At least 3,000 reviewed NOT_DUPLICATE pairs with FPR confidence bound |
| False negatives | 21 guardrail FNs on current positives | Weak | Real duplicates with changed phone/email/address; review outcomes | At least 300 adjudicated DUPLICATE pairs with recall confidence interval |
| Cross-field conflicts | Edge cases inspected synthetically; no real shared contacts | Very weak | Real cases where signals disagree | Dedicated adjudicated strata for phone-only, email-only, address-only and conflicting evidence |
| Same-name customers | 57 candidate same-name negatives; 51 current-rule FPs | Moderate for risk discovery | Independent confirmation that each is NOT_DUPLICATE | Explicit same-name stratum in adjudication with blind review |
| Real-world labels | None | Absent | All external labels | `DUPLICATE` / `NOT_DUPLICATE` / `UNCERTAIN` labels from blinded reviewers with adjudication |

---

## 7. Proposed acceptance criteria

### PROPOSED ACCEPTANCE CRITERIA — NOT ACHIEVED

These criteria are proposed for a future adjudicated holdout. They are not
claims about the current result.

The application risk profile is asymmetric: an incorrect auto-persisted merge
can corrupt customer records, mix identities and create privacy/compliance
harm, while a missed duplicate usually leaves an operational cleanup task. The
criteria therefore prioritize precision and false-positive control while keeping
a practical recall floor.

| Metric | Proposed target | Rationale |
| --- | --- | --- |
| Precision on auto-accepted pairs | Point estimate `>=0.995` and 95% one-sided lower confidence bound `>=0.995`; at least 600 accepted pairs reviewed | Wrong merges are high impact; precision must be demonstrated with a confidence bound, not a point estimate alone. |
| False-positive rate on NOT_DUPLICATE holdout | Point estimate `<=0.001` and 95% upper confidence bound `<=0.001`; at least 3,000 NOT_DUPLICATE pairs | Rule of three: zero FPs in 3,000 independent negatives gives an approximate 95% upper bound of 0.1%. |
| Recall on DUPLICATE holdout | Point estimate `>=0.85` and 95% lower confidence bound `>=0.80`; at least 300 DUPLICATE pairs | Preserve most of the synthetic recall gain while acknowledging lower priority than FP control. |
| False-negative rate | Point estimate `<=0.15` and 95% upper confidence bound `<=0.20` | Equivalent operational expression of the recall floor. |
| F1 | Point estimate `>=0.90` on the adjudicated holdout | Overall balance check; does not replace precision/FPR gates. |
| UNCERTAIN rate | `<=5%` of reviewed pairs; all disagreements adjudicated | Unresolved labels must not silently become negatives. |
| High-risk strata | Each critical stratum must have at least 200 reviewed pairs and 95% upper FPR `<=0.005` | Prevents a good aggregate score from hiding phone/email/address or same-name failure modes. |
| Threshold governance | Threshold selected only on development data; final holdout opened once | Prevents repeated in-sample threshold selection. |
| Production authorization | All numeric gates pass with reported confidence intervals | No authorization from synthetic-only results. |

Metrics should be reported both as observed adjudicated-sample metrics and as
production-prevalence-weighted estimates when stratified oversampling is used.

### CURRENT MEASURED RESULTS — NOT COMPARABLE TO PROPOSED CRITERIA

| Metric | Current synthetic candidate-universe result | Why not comparable |
| --- | --- | --- |
| Precision | 1.0000 | Labels are assumed; threshold selected in-sample; no confidence interval. |
| Recall | 0.8600 | 150 synthetic positives only; no external duplicates. |
| F1 | 0.9247 | Derived from synthetic labels. |
| FPR | 0.0000 | 32,667 assumed negatives; no adjudication. |
| FNR | 0.1400 | Only synthetic positive relationships. |

---

## 8. Whether more synthetic testing is useful

SYNTHETIC_DATA_LIMIT_REACHED

Additional experiments on the current dataset can still verify implementation
mechanics, determinism and read-only behavior, but they will not materially
reduce the dominant uncertainties:

- they cannot turn assumed negatives into labelled negatives;
- they cannot validate the email branch because no real email match exists;
- they cannot create genuine phone collisions between distinct people;
- they cannot provide independent threshold selection;
- they cannot add real-world field formats or cross-field conflicts;
- they cannot measure external precision or prevalence.

The next meaningful reduction in uncertainty requires independently labelled
data.

---

## 9. Exact requirements for external/adjudicated validation

### 9.1 Evidence snapshot

Create a read-only snapshot from the existing candidate retrieval surface using
the current production settings:

- model `nomic-embed-text`, 768 dimensions;
- `topK=50`, `minSimilarity=0.50`;
- raw source and candidate field values;
- all production similarity signals and hybrid score;
- confidence band;
- customer IDs, retrieval rank and cosine distance;
- model/configuration version and snapshot timestamp;
- a deterministic hash of the snapshot.

No duplicate pair may be persisted and no production schema may be changed. The
label artifact should be an access-controlled evidence file, not a new database
table, unless separately approved.

### 9.2 Minimum sample

At least:

| Stratum | Minimum pairs |
| --- | ---: |
| Random candidates from the production retrieval surface | 1,000 |
| Current-rule FP band: hybrid `>=0.70`, phone `=0`, email `=0`, address `<0.70` | 500 |
| Guardrail accepted by phone evidence | 500 |
| Guardrail accepted by email evidence | 500 |
| Guardrail accepted by address `>=0.70` | 500 |
| Same-name or high-embedding/no-evidence pairs | 500 |
| Near-boundary rejected pairs with hybrid `0.65`–`0.70` and any evidence | 300 |
| Address band `0.50`–`0.70` | 300 |
| Known 150 synthetic positives, independently relabelled rather than trusted | 150 |

Total minimum sample: 4,250 pairs.

After adjudication the set must contain at least 3,000 `NOT_DUPLICATE` pairs and
300 `DUPLICATE` pairs. If natural prevalence does not supply those counts,
expand the sample rather than assigning synthetic labels.

### 9.3 Reviewer protocol

- Two reviewers independently label each pair.
- Allowed labels are exactly `DUPLICATE`, `NOT_DUPLICATE` and `UNCERTAIN`.
- Reviewers are blind to `original_id`, production version, proposed rule and
  predicted class.
- A third adjudicator resolves disagreements.
- Reviewers record a short rationale and evidence used.
- Inter-rater agreement and disagreement counts are reported.
- `UNCERTAIN` pairs are adjudicated; if still unresolved, the rate must be
  `<=5%` and those pairs are reported separately, not silently counted as
  negatives.

### 9.4 Splitting and evaluation

- Split by identity root, never by individual row.
- No identity group may appear in both threshold development and final holdout.
- Select and lock the address threshold on development data only.
- Evaluate the locked rule once on the final holdout.
- Report confidence intervals, ideally with bootstrap resampling clustered by
  identity group.
- Report stratum-level metrics in addition to aggregate metrics.
- Report both unweighted and production-prevalence-weighted results when
  stratified oversampling is used.
- If the holdout is used to alter the rule or threshold, it is consumed and a
  fresh holdout is required.

### 9.5 Governance

- Pre-register the rule candidates, threshold grid, acceptance criteria and
  sampling plan before labels are opened.
- Store labels and reviewer decisions in a versioned, read-only evidence
  artifact.
- Preserve the evidence snapshot hash with the final report.
- Keep production rule, weights, thresholds, embeddings, dataset, schema and
  persistence workflow unchanged until acceptance is demonstrated.

---

## 10. Production readiness decision

REQUIRES_EXTERNAL_VALIDATION

### Policy decision (2026-12-14, owner/CEO)

- **Decision:** Option 2 from `docs/duplicate-persistence-report.md` section 11.
- **Decision threshold:** `0.76` (separate persistence decision threshold; scoring weights and HIGH/MEDIUM confidence bands unchanged).
- **Rationale:** avoid false positives; accept lower recall.
- **Scope:** synthetic dataset only. Not production-validated.
- **Dry-run validation evidence (2026-12-14):** `DUPLICATE_DECISION_THRESHOLD=0.76` dry-run against local PostgreSQL/pgvector (`950` customers, `950` active `nomic-embed-text` embeddings, `0` duplicate_pairs/reviews) reported `TP 95 / FP 0 / FN 55`, qualifying `95`, precision `1.0000`, recall `0.6333`, F1 `0.7755`, acceptable=`YES` on the synthetic labelled set. No DB writes.
- **Status:** this records an owner decision for controlled synthetic-scope operation only. It does **not** satisfy external/adjudicated validation acceptance criteria and does **not** authorize production persistence. `REQUIRES_EXTERNAL_VALIDATION` remains unchanged.

---

## 11. Exact next step

Create the external adjudication packet from the current read-only candidate
snapshot using the 4,250-pair sampling plan in section 9, with reviewer blinding
and group-level split governance defined before any labels are opened. No
production code change, persistence run, threshold change, dataset change or
Flyway migration is part of this step.

---

## 12. Verification and strict stop confirmations

| Check | Result |
| --- | --- |
| `./mvnw -B clean test` | BUILD SUCCESS; 188 tests, 0 failures, 0 errors, 1 skipped |
| `./mvnw -B -DskipTests package` | BUILD SUCCESS |
| `GET /api/health` | HTTP 200; `status=UP`; `database=UP`; Flyway `6` |
| `GET /actuator/health` | HTTP 200; `status=UP` |
| `GET /api/embeddings/stats` | HTTP 200; `nomic-embed-text`; 768 dimensions; 950 total customers; 950 active embeddings |
| `GET /api/duplicates` | HTTP 200; empty page; `totalElements=0` |
| Customers | 950 |
| Active embeddings | 950 |
| duplicate_pairs | 0 |
| duplicate_reviews | 0 |
| Flyway | V6 |
| Dataset SHA-256 | `01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52` |

Strict stop confirmations:

- Duplicate pairs persisted: NO
- Persistence workflow executed: NO
- Guardrail adopted: NO
- Production threshold changed: NO
- Production weights changed: NO
- Scoring formulas changed: NO
- Embeddings changed: NO
- Customers changed: NO
- Dataset changed: NO
- Flyway migration created or applied: NO
- Duplicate schema changed: NO
- Phase 6.5 started: NO

Only this documentation artifact was created in Phase 6.4.2.
