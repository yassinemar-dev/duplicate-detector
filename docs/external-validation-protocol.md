# External Adjudication Validation Protocol

Phase: 6.4.3 (packet preparation only)  
Protocol version: `6.4.3-protocol-v1`  
Packet version: `6.4.3-packet-v1`  
Status: PACKET PREPARATION — PRODUCTION UNCHANGED  
Human labeling started: NO  
Duplicate pairs persisted: NO

---

## 1. Objective

Define the blinded, independently adjudicated validation packet required before
duplicate persistence can be authorized. This protocol freezes the evidence
definition, sampling plan, reviewer blinding, governance and acceptance rules.
It does not create labels, adopt the proposed guardrail, change production
configuration or start any persistence workflow.

## 2. Frozen production configuration

The frozen configuration is compared at generation time against the live
read-only Spring properties. Generation fails if the values differ.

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
| HIGH band | >= 0.85 |
| MEDIUM band | >= 0.70 |
| Production persistence decision threshold | 0.70 |
| Sampling seed | 20261117 |
| Dataset SHA-256 | `01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52` |

The proposed guardrail

```text
hybridScore >= 0.70
AND (
    phoneSimilarity > 0
    OR emailSimilarity > 0
    OR addressSimilarity >= 0.70
)
```

is recorded only as an internal analysis field. It is not the production rule
and it is not shown to reviewers.

## 3. Candidate snapshot definition

The snapshot is generated in memory by `ExternalValidationSnapshotService`,
which reuses the existing read-only `CandidateRetrievalService` and the
unchanged production hybrid scorer. No Ollama call is made; no SQL write is
issued.

Generation steps:

1. Read active customer IDs for model `nomic-embed-text`.
2. Call `CandidateRetrievalService.findCandidates(id, 50, 0.50)` for each ID.
3. Canonicalize every retrieved pair as `(min(id), max(id))`.
4. When a pair is discovered more than once, keep the higher hybrid score; ties
   use the higher embedding similarity, then the lower source customer ID.
5. Assign stable opaque pair IDs `EV-000001`, `EV-000002`, ... in canonical ID
   order.
6. Compute the production decision and guardrail analysis fields internally.

Internal snapshot fields:

- pair ID
- customer A ID and customer B ID
- canonical unordered pair `(min(id), max(id))`
- endpoint retrieval rank, 1-based in the hybrid-ordered candidate list
- cosine distance
- embedding similarity
- name similarity
- email similarity
- phone similarity
- address similarity
- hybrid score
- confidence band
- production decision
- guardrail analysis decision
- model name/version
- scoring configuration fingerprint
- snapshot timestamp
- dataset checksum
- software/git revision when available
- raw customer field values

Hidden synthetic metadata (`original_id`, `is_seed_duplicate`, identity root)
is kept in a separate in-memory index and is never serialized into reviewer
artifacts.

## 4. Sampling methodology

Sampling is deterministic and overlap-aware. Strata are filled in priority
order because some pairs satisfy multiple strata. A pair is assigned to exactly
one stratum. Once assigned, it is unavailable to later strata.

Within each non-random stratum, candidates are ordered by canonical pair ID.
The random stratum uses `java.util.Random` with seed 20261117 over canonically
sorted pairs. No pair is invented, duplicated or reassigned to compensate for a
shortage. If any stratum cannot reach its target, the packet is marked
`PACKET_BLOCKED`.

## 5. Exact 4,250-pair strata

| Priority | Stratum | Target | Definition |
| ---: | --- | ---: | --- |
| 1 | `KNOWN_POSITIVES` | 150 | Hidden synthetic positive pairs, included only for independent re-labeling. |
| 2 | `GUARDRAIL_EMAIL` | 500 | hybrid >= 0.70 and emailSimilarity > 0. |
| 3 | `CURRENT_RULE_FP_RISK` | 500 | production decision true, phone = 0, email = 0, address < 0.70. |
| 4 | `NEAR_BOUNDARY_REJECTED` | 300 | hybrid in [0.65, 0.70) and phone > 0 or email > 0 or address >= 0.50. |
| 5 | `GUARDRAIL_PHONE` | 500 | hybrid >= 0.70 and phoneSimilarity > 0. |
| 6 | `GUARDRAIL_ADDRESS` | 500 | hybrid >= 0.70 and addressSimilarity >= 0.70. |
| 7 | `ADDRESS_BAND` | 300 | addressSimilarity in [0.50, 0.70). |
| 8 | `SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE` | 500 | nameSimilarity >= 0.999 or (embedding >= 0.90, phone = 0, email = 0, address < 0.50). |
| 9 | `RANDOM_CANDIDATES` | 1000 | Deterministic seeded sample of remaining canonical pairs. |
|  | **Total** | **4250** | Exactly 4,250 unique canonical pairs when unblocked. |

Priority 1 is mandatory because the 150 known positives must be included for
independent re-labeling. They are not exposed as positives to reviewers.

## 6. Reviewer blinding rules

Reviewers receive only:

- opaque pair ID;
- raw full name, email, phone, address and city for customer A;
- raw full name, email, phone, address and city for customer B;
- empty label and rationale fields.

Reviewers do NOT receive:

- `original_id`;
- synthetic duplicate or seed flags;
- identity group IDs;
- production decision;
- guardrail result;
- threshold or rule name;
- confidence band;
- any similarity score or hybrid score;
- labels from prior validation phases.

Reviewer worksheets are generated from rows that contain only the fields above.

## 7. Three-label protocol

Exactly three labels are permitted:

```text
DUPLICATE
NOT_DUPLICATE
UNCERTAIN
```

No label is assigned automatically. All label and rationale fields begin empty.
The packet contains structures for `reviewer_1_label`,
`reviewer_1_rationale`, `reviewer_2_label`, `reviewer_2_rationale`,
`adjudicator_label` and `adjudicator_rationale`.

## 8. Identity-group governance

- Identity root = original customer ID when present, otherwise the customer ID.
- No identity group may appear in both development and final holdout.
- Synthetic metadata remains hidden from reviewers.
- Group assignment is computed from hidden metadata only.
- Group-level bootstrap resampling is required for final confidence intervals.
- The split manifest must be approved before any labels are opened.

## 9. Development/holdout policy

- Threshold selection is performed only on development data.
- The final holdout remains untouched until the rule and threshold are locked.
- Once the final holdout is opened, it is consumed.
- Any rule change after holdout opening requires a fresh holdout.
- This phase performs no threshold tuning and opens no holdout.

## 10. Acceptance criteria

Proposed gates for a future adjudicated holdout:

| Metric | Target |
| --- | --- |
| Precision on auto-accepted pairs | point estimate >= 0.995 and 95% one-sided lower bound >= 0.995 |
| NOT_DUPLICATE holdout FPR | point estimate <= 0.001 and 95% upper bound <= 0.001 using at least 3,000 NOT_DUPLICATE pairs |
| DUPLICATE recall | point estimate >= 0.85 and 95% lower bound >= 0.80 using at least 300 DUPLICATE pairs |
| FNR | point estimate <= 0.15 and 95% upper bound <= 0.20 |
| F1 | point estimate >= 0.90 |
| UNCERTAIN rate | <= 5% after adjudication |
| High-risk strata | at least 200 reviewed pairs each and 95% upper FPR <= 0.005 |
| Threshold governance | development-only selection; one final holdout evaluation |

These are criteria, not current results. Current synthetic results are not
comparable to these gates.

## 11. Confidence interval methodology

- Wilson score intervals for precision, recall, FPR and FNR at 95%.
- One-sided bounds for the gating metrics listed above.
- Rule of three as a conservative FPR upper bound when zero false positives
  are observed in at least 3,000 NOT_DUPLICATE pairs.
- Bootstrap resampling clustered by identity group for aggregate metrics.
- Report both unweighted adjudicated-sample metrics and
  production-prevalence-weighted estimates when stratified oversampling is
  used.

## 12. UNCERTAIN handling

- `UNCERTAIN` is a valid independent reviewer label.
- Reviewers must record a rationale.
- Reviewer disagreements and UNCERTAIN labels go to the adjudicator.
- If a pair remains unresolved, it is reported separately.
- Unresolved pairs are never silently counted as `NOT_DUPLICATE`.
- The unresolved rate must be <= 5% for the packet to support authorization.

## 13. Reviewer disagreement/adjudication process

1. Two reviewers label independently and blindly.
2. Agreement produces the final label.
3. Disagreement, UNCERTAIN, or missing rationale is escalated.
4. The adjudicator sees both rationales but remains blind to synthetic labels,
   production predictions, rule names and thresholds.
5. Inter-rater agreement and disagreement counts are reported.
6. Adjudicator decisions are versioned with the packet.

## 14. Data retention/versioning

- Validation artifacts are versioned under `docs/external-validation/`.
- The manifest records packet version, protocol version, seed, source snapshot
  hash, packet hash, configuration fingerprint, timestamp and git revision.
- Raw customer PII in reviewer worksheets must remain access-restricted to
  authorized reviewers.
- Reviewers receive only `reviewer-template.csv` and
  `adjudication-template.csv`.
- `sampling-manifest.json` and `internal-snapshot-summary.json` are internal
  only; they deliberately omit row-level hidden-label mappings.
- Packet files must not be sent externally without separate authorization.
- No validation label may be written to `duplicate_pairs` or
  `duplicate_reviews`.
- Snapshot and label artifacts must be retained together for auditability.

## 15. Snapshot checksum

Source snapshot hash: `4689988530d4191f9550b898875dddd7970bf71caeec7114790bb0535c178642`

The value is written to `docs/external-validation/sampling-manifest.json` and
copied here after generation. The hash excludes volatile timestamp and git
revision so it is reproducible across runs with unchanged data.

## 16. Production unchanged statement

Production weights, thresholds, scoring formulas, embeddings, customers,
dataset, Flyway version, duplicate schema and persistence workflow remain
unchanged. The proposed guardrail is not adopted.

## 17. No persistence statement

No duplicate pair is persisted by this protocol or its packet-generation code.
No human labeling has been performed. No `DUPLICATE`, `NOT_DUPLICATE` or
`UNCERTAIN` value is assigned automatically.
