# Demo Guide (5–7 minutes)

This demo uses the **synthetic** dataset (950 customers, 150 seeded duplicates). It is **not production-validated**. The decision threshold is `0.76` (owner policy Option 2: avoid false positives, accept lower recall). External validation remains `REQUIRES_EXTERNAL_VALIDATION`.

## 0) Preconditions

- Docker running
- Java 21 + Maven wrapper available (or use Docker backend)
- Node 18+ for frontend
- Ollama running with `nomic-embed-text` **only if embeddings are missing**

## 1) Setup (idempotent, non-destructive)

```bash
./scripts/demo_setup.sh
```

Expected: `customers: 950`, `active embeddings: 950` (model `nomic-embed-text`), pairs/reviews may be 0 or existing.

If embeddings are missing:

```bash
ollama pull nomic-embed-text
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# in another terminal:
curl -s -X POST 'http://localhost:8080/api/embeddings/customers/generate-all?batchSize=25' | jq
```

## 2) Start the stack

Backend (local, no API key in local profile):

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Frontend:

```bash
cd frontend
npm install
npm run dev
```

Health check:

```bash
curl -s http://localhost:8080/api/health | jq
```

Expected: `"status":"UP"`, `"database":"UP"`, `"flywayVersion":"6"`.

## 3) Dashboard (30s)

Open `http://localhost:5173/`.

Say: “The system already has 950 synthetic customers and 950 active embeddings. The dashboard shows the current review state (pending/confirmed/rejected/skipped) and embedding coverage.”

## 4) Dry-run detection (60s)

In the UI: open **Detection** -> click **Dry run**.

Or via API:

```bash
curl -s -X POST 'http://localhost:8080/api/duplicates/detect?mode=DRY_RUN' | jq
```

Expected (synthetic-only, threshold 0.76): qualifying `95`, `inserted 0` (dry-run writes nothing), `thresholdUsed 0.76`. The dry-run validator for the labelled set expects TP 95 / FP 0 / FN 55 (see `docs/duplicate-persistence-report.md`).

Say: “Dry-run evaluates the real stored embeddings with the hybrid scorer, but writes nothing. At threshold 0.76 we get 95 qualifying pairs with no false positives on the labelled synthetic set.”

## 5) Persist guard (30s)

Click **Persist (guarded)** with the default config.

Expected UI: a clear 409 message stating PERSIST is disabled, synthetic-only validated, and NOT production-authorized.

API equivalent:

```bash
curl -i -s -X POST 'http://localhost:8080/api/duplicates/detect?mode=PERSIST' | head -20
```

Expected: HTTP 409 with a problem-detail explaining the guard.

Say: “Persistence is deliberately guarded. The owner decision allows controlled synthetic-only persistence at 0.76, but the endpoint stays locked unless explicitly enabled.”

## 6) Enable controlled persist and review a pair (2–3 min)

Restart backend with the guard enabled (synthetic-only demo):

```bash
cd backend
DUPLICATE_DETECT_PERSIST_ENABLED=true ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Persist:

```bash
curl -s -X POST 'http://localhost:8080/api/duplicates/detect?mode=PERSIST' | jq
```

Expected: `inserted` > 0 on a clean DB (or `alreadyExisting` > 0 on rerun), `mode: "PERSIST"`. Rerunning is idempotent and never overwrites reviewed pairs.

In the UI:

1. Open **Duplicates** (filter PENDING).
2. Open a pair. Point out the side-by-side comparison and highlighted differences.
3. Enter reviewer name, add a comment, click **Confirm** (or Reject/Skip).
4. Show the status changed and the **Review history** entry.

API equivalent:

```bash
curl -s 'http://localhost:8080/api/duplicates?status=PENDING&size=5' | jq
curl -s http://localhost:8080/api/duplicates/1 | jq    # use an actual id
curl -s -X POST http://localhost:8080/api/duplicates/1/reviews \
  -H 'Content-Type: application/json' \
  -d '{"decision":"CONFIRMED","reviewer":"demo.reviewer","comment":"Same person, different email"}' | jq
curl -s http://localhost:8080/api/duplicates/1/reviews | jq
```

Say: “A human decision is appended as history and the pair status is updated in the same transaction. History is never deleted.”

## 7) Swagger (30s)

Open `http://localhost:8080/swagger-ui.html` and show the detect + review endpoints.

## Optional: reset demo state (ONLY duplicate_pairs/duplicate_reviews)

Do **not** run automatically. This deletes only duplicate-pair and review demo rows; it does **not** touch customers or embeddings.

```sql
-- Review before running. Destructive for duplicate_pairs/duplicate_reviews only.
BEGIN;
TRUNCATE TABLE duplicate_reviews, duplicate_pairs RESTART IDENTITY;
COMMIT;
```

Run manually with:

```bash
docker compose exec -T db psql -U dup -d dupdb -c "BEGIN; TRUNCATE TABLE duplicate_reviews, duplicate_pairs RESTART IDENTITY; COMMIT;"
```

## What to say if something fails

- **DB not up / health DOWN:** “The DB is the source of truth; I’ll start docker compose db and rerun migrations. No data is deleted by setup.”
- **Embeddings missing:** “Detection needs stored embeddings. The setup script prints the exact generate command; generation is idempotent and skips existing vectors.”
- **Persist returns 409:** “That’s expected — the guard is on by default because this is synthetic-only and not production-authorized. I can enable it explicitly for the controlled demo.”
- **POST returns 401:** “The API key guard is enabled. For local demo we run with the `local` profile, or pass `X-API-Key` / set `VITE_API_KEY`.”
- **Docker build slow/fails:** “I can run the backend locally with Maven and keep Postgres in Docker; the code and tests are the same.”
- **No pairs after detect:** “Either embeddings are missing or the page has no qualifying sources. Dry-run shows the counts; I’ll use the known dataset page or run without customerId.”

## Notes / honesty

- Synthetic dataset only; no external validation.
- Proxy calibration was used in earlier evaluation; real-model calibration remains limited by data/validation scope.
- Candidate generation is controlled/paged; not a bulk production workflow.
- No auth beyond demo API key; no frontend CI.
