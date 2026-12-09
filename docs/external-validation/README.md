# External validation packet

Status: `PACKET_BLOCKED`

This directory is an analysis-only validation artifact. No duplicate pair was persisted, no label was assigned, and production configuration was not changed.

## Blockers

- GUARDRAIL_EMAIL: shortage=500 (raw=0, available_after_reservations=0, allocated=0)
- CURRENT_RULE_FP_RISK: shortage=441 (raw=66, available_after_reservations=59, allocated=59)
- NEAR_BOUNDARY_REJECTED: shortage=206 (raw=104, available_after_reservations=94, allocated=94)
- GUARDRAIL_PHONE: shortage=500 (raw=114, available_after_reservations=0, allocated=0)
- GUARDRAIL_ADDRESS: shortage=500 (raw=110, available_after_reservations=0, allocated=0)

The 4,250-pair packet was NOT materialized. Reviewer templates contain headers only.

Access restriction: reviewers receive only `reviewer-template.csv` and
`adjudication-template.csv`. `sampling-manifest.json` and
`internal-snapshot-summary.json` are internal-only and contain no row-level
hidden-label mapping.

Artifacts:

- `protocol.md` — frozen review protocol
- `sampling-manifest.json` — deterministic sampling and checksums
- `reviewer-template.csv` — blinded reviewer worksheet
- `adjudication-template.csv` — adjudicator worksheet
- `internal-snapshot-summary.json` — non-sensitive snapshot summary
