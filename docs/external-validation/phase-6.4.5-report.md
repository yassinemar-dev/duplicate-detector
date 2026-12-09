# Phase 6.4.5 — External Validation Data Acquisition & Dataset Design Report

PHASE STATUS: `DATA_REQUIREMENTS_DEFINED`

Phase: 6.4.5 (data acquisition / dataset design only)  
Human labeling started: NO  
Reviewer packets generated: NO  
Duplicate pairs persisted: NO  
Duplicate reviews persisted: NO  
Guardrail adopted: NO  
Production data changed: NO  
Production embeddings changed: NO  
Flyway / schema / config changed: NO  
Phase 6.5 started: NO

---

## 1. Baseline confirmation (read-only)

The following documents were inspected before any change was made:

- `docs/external-validation/phase-6.4.4-report.md`
- `docs/external-validation/phase-6.4.4-gap-analysis.md`
- `docs/external-validation/phase-6.4.3-report.md`
- `docs/duplicate-validation-readiness.md`
- `docs/duplicate-guardrail-validation.md`
- `docs/duplicate-decision-analysis.md`
- `docs/candidate-recall-report.md`
- existing external-validation code, candidate retrieval/scoring code, and
  dataset loader/generator code.

The isolated read-only analyzer was re-run and the required baseline was
re-confirmed:

```text
customers          = 950
embeddings         = 950
duplicate_pairs    = 0
duplicate_reviews  = 0
Flyway             = 6
dataset SHA256     = 01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52
```

The baseline dataset was not modified. No production table was written.

## 2. Why the current dataset is insufficient

Phase 6.4.4 ended in `EXTERNAL_DATA_REQUIRED`. The frozen surface contains
47,500 raw candidate rows and 32,817 canonical pairs, but only 2,103 pairs are
allocatable against the 4,250-pair requirement — a 2,147-pair shortfall. The
shortfall is invariant across `topK = 50/100/250/500/949` and
`minSimilarity = 0.50/0.40/0.30`, including the full 450,775-pair universe.

The binding constraints are signal gaps, not retrieval limits:

- `GUARDRAIL_EMAIL`: 0 raw eligible pairs (950 distinct normalized emails,
  0 collision groups) — `ABSENT SIGNAL`;
- `GUARDRAIL_PHONE`: 114 raw pairs, all same-identity, 0 available after
  reservations — `OVERLAP/RESERVATION` + `SAMPLING`;
- `GUARDRAIL_ADDRESS`: 110 raw pairs, 0 available after reservations —
  `OVERLAP/RESERVATION` + `SAMPLING`;
- `CURRENT_RULE_FP_RISK`: 66 raw / 59 available, 441 short;
- `NEAR_BOUNDARY_REJECTED`: 104 raw / 94 available, 206 short.

Generating more synthetic collisions would repeat the
`SYNTHETIC_DATA_LIMIT_REACHED` condition. Only genuinely external,
independently sourced records can supply the missing signal.

## 3. Required external characteristics

The full specification is in
`docs/external-validation/phase-6.4.5-data-requirements.md`. In summary:

- stable `record_id`, `full_name`, `email`, `phone`, `address`, `city`, plus
  hidden identity-group and provenance fields;
- genuine duplicate diversity (changed email, changed phone, changed address,
  name variation, transliteration, formatting variation, multiple fields changed);
- genuine non-duplicate diversity (same name / different contacts, similar
  names, similar addresses, high embedding similarity with different identity,
  phone and email collision scenarios);
- 300 independently adjudicated DUPLICATE pairs (including 150 known positives
  re-adjudicated blind) and 3,000 independently adjudicated NOT_DUPLICATE pairs;
- 4,250 total pairs across the unchanged nine frozen strata;
- at least 200 independently reviewed cases per high-risk stratum;
- leakage-safe identity groups with 3,000+ groups minimum (5,000+ preferred);
- explicit license, provenance, checksums, versions, seeds, and exclusion rules.

`original_id` and `is_seed_duplicate` from the synthetic dataset remain forbidden
as external validation evidence.

## 4. Sources investigated

Thirteen candidate sources were investigated and are documented in
`docs/external-validation/phase-6.4.5-source-assessment.md`:

| # | Source | Verdict |
| ---: | --- | --- |
| 1 | Current synthetic dataset | `UNSUITABLE` |
| 2 | Faker library | `UNSUITABLE` |
| 3 | Synthea | `PARTIALLY_SUITABLE` |
| 4 | Yelp Dataset | `PARTIALLY_SUITABLE` |
| 5 | FEC bulk data | `PARTIALLY_SUITABLE` |
| 6 | UK Companies House | `PARTIALLY_SUITABLE` |
| 7 | Magellan repository | `UNKNOWN` |
| 8 | Febrl / ANU datasets | `UNKNOWN` |
| 9 | OpenAddresses / OSM | `UNSUITABLE` |
| 10 | Organization's own authorized data | `UNKNOWN` |
| 11 | Commercial data provider | `PARTIALLY_SUITABLE` |
| 12 | Voter registration aggregators | `UNSUITABLE` |
| 13 | Leaked / breached / stolen data | `UNSUITABLE` |

No source was downloaded, imported, or used. Web search was unavailable and two
data portals were unreachable, so those sources are marked `UNKNOWN` rather than
assumed suitable. No source met all requirements.

## 5. Source assessment conclusion

**No `SUITABLE` source was identified.** The strongest schema fit is the
organization's own authorized customer data (source 10), which is `UNKNOWN`
because it has not been proposed, approved, or profiled. The cleanest public
option, Synthea (source 3), is Apache-2.0 licensed and reproducible but synthetic
and lacks native email collisions, so it cannot serve as independent ground
truth.

The following are explicitly rejected for this purpose:

- more Faker or current-dataset synthesis (`SYNTHETIC_DATA_LIMIT_REACHED`);
- voter files and other real-person PII sources with restrictive or unclear terms;
- any leaked, breached, stolen, or private personal data.

## 6. Recommended acquisition path

1. **Primary path — authorized internal data.** Ask the data owner, legal, and
   privacy functions to approve a frozen, de-identified snapshot of customer
   records that contain `full_name`, `email`, `phone`, `address`, `city`, stable
   customer IDs, and independently maintained merge/duplicate history. Profile it
   against the screening thresholds in §9. Do not access it before approval.
2. **Fallback path — licensed provider.** If internal data cannot be approved,
   evaluate a commercial identity/contact provider with an explicit research-use
   license, documented permissible purpose, and independently verifiable entity
   linkage. Freeze a specific licensed snapshot and checksum.
3. **Supplementary only — Synthea.** May be used to test pipeline mechanics, but
   not as the source of the 4,250 adjudication pairs and never as independent
   labels.

No acquisition, download, or import occurs in this phase.

## 7. Governance plan

Proposed structure, to be created only after a source is approved:

```text
external-validation/
    raw/            immutable source artifacts + checksums + license
    normalized/     versioned normalized records + schema version
    manifests/      source manifest, split manifest, exclusion log, seeds
    reviewer/       blinded packets (no hidden metadata)
    adjudication/   independent labels + rationale + audit log
```

Every artifact must record: source name and URL, license, acquisition date,
source SHA-256, preprocessing version, normalization version, schema version,
identity-group strategy, split strategy, exclusion rules, sampling seed, and
provenance metadata. Reviewer-visible fields are limited to `pair_id`,
`full_name`, `email`, `phone`, `address`, `city`. Identity groups, source labels,
scores, decisions, thresholds, and confidence bands stay hidden.

## 8. Identity-group split plan

- Identity groups are built from source-side provenance or independent linkage,
  never from synthetic `original_id`.
- Assignment is at the group level: `development ~60%`, `validation ~20%`,
  `final_holdout ~20%`.
- No identity group appears in more than one split; no pair spans two splits;
  contact fields shared across groups are co-assigned or excluded from the
  holdout.
- The split manifest is checksummed and frozen before sampling. The final holdout
  stays sealed until the protocol is frozen and dev/validation results accepted.
- A new external-data sampling seed is documented separately; the frozen
  20261117 analysis seed is not reused as an external-data seed.

## 9. Expected validation capacity

Screening thresholds a candidate source must pass before selection:

| Check | Threshold |
| --- | ---: |
| Distinct identity groups | ≥ 3,000 (prefer ≥ 5,000) |
| Identity groups with ≥ 2 records | ≥ 500 (prefer ≥ 1,000) |
| Total adjudicable unique pairs | ≥ 4,250 |
| Independently adjudicated DUPLICATE | ≥ 300 |
| Independently adjudicated NOT_DUPLICATE | ≥ 3,000 |
| Shared-email evidence pairs | ≥ 500 |
| Shared-phone evidence pairs | ≥ 500 |
| Similar-address evidence pairs | ≥ 500 |
| Near-boundary pairs | ≥ 300 |
| Address-band pairs | ≥ 300 |
| Same-name / high-embedding / no-evidence pairs | ≥ 500 |
| Random candidates | ≥ 1,000 |
| Reviewed cases per high-risk stratum | ≥ 200 |

No investigated public source could be confirmed against these thresholds from
the available documentation. Capacity for the recommended primary path remains
`UNKNOWN` until a snapshot is proposed and profiled.

## 10. Risks

- **Privacy/legal:** real contact data may not be permissible for this use;
  restrictions must be resolved before acquisition.
- **Label independence:** source labels are not automatically ground truth;
  independent adjudication is mandatory.
- **Distribution shift:** current data is Faker `fr_FR`; a real source may shift
  name/phone/address distributions enough to change score calibration.
- **Rarity of collisions:** genuine cross-identity email/phone collisions are
  uncommon; the source must be screened before commitment.
- **Leakage:** shared contact fields or merge history can leak identity across
  splits; group-level assignment and the holdout seal are mandatory.
- **Reproducibility:** mutable public snapshots require exact artifact checksums.
- **Scope creep:** no human labeling, packet generation, or Phase 6.5 work may
  begin from this decision.

## 11. Exact next step

Obtain explicit authorization and propose a concrete source snapshot. Profile it
against §9, freeze the dataset checksum and identity-group split manifest, and
only then plan a clean rerun of Phase 6.4.3. Do not acquire or import data into
production automatically, do not generate the 4,250-pair packet, do not begin
human labeling, and do not start Phase 6.5.

---

## 12. Final decision

```text
DATA_REQUIREMENTS_DEFINED
```

Requirements and governance design are complete, but a concrete source still
needs to be selected and approved. No data was acquired or imported.
