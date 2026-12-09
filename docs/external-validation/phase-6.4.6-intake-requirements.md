# Phase 6.4.6 — External Dataset Intake Requirements

Phase: 6.4.6 (intake + profiling only)  
STATUS: `WAITING_FOR_AUTHORIZED_DATASET`  
Authorized external dataset present: NO  
Data downloaded: NO  
Data imported: NO  
Reviewer packets generated: NO  
Human labeling started: NO  
Phase 6.5 started: NO

---

## 1. Purpose

Phase 6.4.5 ended in `DATA_REQUIREMENTS_DEFINED`. This document states the exact
delivery contract that an authorized external dataset snapshot must satisfy
before Phase 6.4.6 profiling can begin. It does **not** authorize or create a
dataset. No dataset was found in the workspace, so no profiling was performed.

## 2. Mandatory precondition

No dataset will be accepted unless it is **explicitly provided and authorized**
for this validation purpose by its data owner. The following are not sufficient:

- a file merely existing in the repository or workspace;
- a public dataset downloaded automatically;
- a dataset lacking a named license/authorization record;
- synthetic records, synthetic duplicates, or perturbed records invented to fill
  a stratum;
- data derived from `datasets/customers.csv` or synthetic `original_id` metadata;
- leaked, breached, stolen, or private personal data.

## 3. Exact expected delivery contract

Each record must supply the following fields. Identity-group metadata may remain
hidden from reviewers and must never be exported in a reviewer packet.

| Field | Required | Description |
| --- | --- | --- |
| `record_id` | YES | stable, unique record identifier |
| `full_name` | YES | full name text |
| `email` | YES | email text (blank permitted) |
| `phone` | YES | phone text (blank permitted) |
| `address` | YES | street address text |
| `city` | YES | city text |
| `identity_group_id` | YES | stable group identifier for leakage-safe splits and duplicate grouping |
| `provenance` | YES | source reference back to the raw source row |

Optional hidden fields: `source_label`, `source_record_ref`, additional identity
or contact fields (date of birth, postal code, employer, etc.).

## 4. Required accompanying metadata

The delivery must include all of the following:

- **source name**;
- **license / authorization** (named authority, permitted use, and document reference);
- **acquisition date**;
- **source checksum** (SHA-256 of the exact delivered artifact);
- **preprocessing version**;
- **normalization version**;
- **schema version**;
- **provenance documentation** (lineage from source to each normalized record).

Additional strongly recommended metadata: identity-group construction strategy,
split strategy, exclusion rules, sampling seed, data-owner contact, and
retention/deletion policy.

## 5. Delivery location

The authorized snapshot must be placed in a controlled external-validation
workspace, separate from production, for example:

```text
external-validation/
    raw/            immutable delivered artifact + checksum + license + authorization
    normalized/     versioned normalized records + schema version
    manifests/      source manifest, provenance, exclusion log, seeds
    reviewer/       blinded packets (created only in a later authorized phase)
    adjudication/   independent labels (created only after human review begins)
```

The original source file must never be modified. Profiling operates on a
read-only copy. No directory in this layout was created in Phase 6.4.6.

## 6. What happens after delivery

Only after an authorized snapshot and complete provenance are supplied:

1. verify checksum, schema, and authorization;
2. copy read-only into the controlled workspace;
3. compute aggregate profile statistics (no raw PII in reports);
4. evaluate validation capacity and split readiness;
5. report one of `DATASET_PROFILED`,
   `DATASET_VALIDATION_CAPACITY_INSUFFICIENT`, or `DATASET_VALIDATION_READY`.

None of these steps occurred in this phase.

## 7. Explicit prohibitions

No fake records. No synthetic duplicates. No reviewer pairs. No production
writes. No embeddings. No Flyway or schema changes. No scoring, weight, or
threshold changes. No guardrail adoption. No human labeling. No Phase 6.5.
