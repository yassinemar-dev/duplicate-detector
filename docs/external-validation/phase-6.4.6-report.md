# Phase 6.4.6 — External Dataset Intake & Profiling Report

FINAL STATUS: `WAITING_FOR_AUTHORIZED_DATASET`

Phase: 6.4.6 (intake + profiling only)  
Authorized external dataset present: NO  
Data downloaded: NO  
Data imported: NO  
Profile produced: NO  
Reviewer packets generated: NO  
Human labeling started: NO  
Duplicate pairs persisted: NO  
Duplicate reviews persisted: NO  
Guardrail adopted: NO  
Production changed: NO  
Phase 6.5 started: NO

---

## 1. Read-only baseline

The production baseline was confirmed without modification:

```text
customers          = 950
embeddings         = 950
duplicate_pairs    = 0
duplicate_reviews  = 0
Flyway             = 6
```

Dataset checksum:

```text
01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52
```

Production configuration remains unchanged:

```text
embedding model        = nomic-embed-text:latest
embedding dimensions   = 768
topK                   = 50
minSimilarity          = 0.50
weights                = 0.60 / 0.15 / 0.10 / 0.10 / 0.05
decision threshold     = 0.70
```

Nothing was changed.

## 2. Authorized external dataset search

The following locations were inspected:

```text
external-validation/            — missing
data/external-validation/       — missing
datasets/external-validation/   — missing
docs/external-validation/       — prior-phase docs and templates only
```

A repository-wide search for source, license, authorization, acquisition date,
provenance, checksums, identity-group metadata, and merge/linkage labels found
only documentation describing what is **required** (Phases 6.4.3–6.4.5) and
prior-phase analysis artifacts. No explicitly authorized external dataset
snapshot is present anywhere in the workspace.

The only data files are:

- `datasets/customers.csv` — the frozen production synthetic dataset (explicitly
  excluded as an external source);
- `docs/external-validation/reviewer-template.csv` and `adjudication-template.csv`
  — empty templates;
- prior-phase analysis evidence derived from the synthetic dataset.

Per the strict safety rule, no dataset was invented, downloaded, or treated as
authorized merely because it exists.

## 3. Outcome

Because no authorized external dataset is available, no intake checksum,
profiling, diversity analysis, capacity analysis, or split-readiness evaluation
was performed. No `external-validation/profile.json` was created. All profiling
metrics are `NOT_AVAILABLE` in `phase-6.4.6-profile.md`.

This is not `BLOCKED_PROVENANCE` (no data exists to have deficient provenance)
and not `DATASET_PROFILED` / `DATASET_VALIDATION_READY` (no dataset was profiled).
The exact blocking condition is the absence of an explicitly authorized dataset.

## 4. Required input

The exact expected delivery contract is documented in
`docs/external-validation/phase-6.4.6-intake-requirements.md`:

```text
record_id
full_name
email
phone
address
city
identity_group_id
provenance
```

Additionally required: source name, license/authorization, acquisition date,
source checksum (SHA-256), preprocessing version, normalization version, schema
version, and provenance documentation. Identity-group metadata may remain hidden
from reviewers.

## 5. Artifacts created

- `docs/external-validation/phase-6.4.6-intake-requirements.md`
- `docs/external-validation/phase-6.4.6-profile.md`
- `docs/external-validation/phase-6.4.6-report.md`

No synthetic records, no synthetic duplicates, and no reviewer pairs were
created. No raw PII is recorded.

## 6. Privacy / provenance check

Not applicable: no candidate dataset exists to assess. No raw email, phone,
address, name, or other personal data was accessed beyond the already-frozen
production dataset checksum verification.

## 7. No production integration

The external dataset remains entirely absent. No SQL writes were executed
against production tables; no embeddings were generated; no Flyway migration,
schema, configuration, scoring, weight, or threshold was changed.

## 8. Risks

- Validation remains blocked until an authorized, signal-rich external snapshot
  is delivered with complete provenance.
- Any future dataset must be profiled for email/phone/address/name collision
  signal and identity-group capacity before the 4,250-pair protocol can be
  revisited.
- Distribution shift and label independence must be assessed after delivery;
  neither can be assessed now.

## 9. Exact next step

Obtain explicit authorization and deliver an external dataset snapshot with the
contract in §4 into a controlled external-validation workspace. Then rerun
Phase 6.4.6 to compute the aggregate profile, capacity, and split readiness.
Do not generate the 4,250-pair packet, start adjudication, integrate the dataset
into production, or start Phase 6.5.

---

## 10. Verification

```text
./mvnw -B clean test        → BUILD SUCCESS (195 tests, 0 failures, 0 errors, 1 skipped)
./mvnw -B -DskipTests package → BUILD SUCCESS
production DB               → 950|950|0|0|6
dataset SHA-256             → 01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52
```

Confirmed: no production rows changed, no embeddings generated, no duplicate
pairs, no duplicate reviews, no schema changes, no Flyway changes, no production
configuration changes, no human labeling, no reviewer packet, no guardrail
adoption, no Phase 6.5.

---

## 11. Final status

```text
WAITING_FOR_AUTHORIZED_DATASET
```
