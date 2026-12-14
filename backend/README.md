# Backend

Spring Boot 3 / Java 21 REST API for the Smart Duplicate Detection System.
It serves the existing read APIs, implements customer embedding generation
against Ollama (`nomic-embed-text`, 768 dimensions), retrieves similar
customers with `pgvector` cosine distance, and combines that semantic signal
with deterministic name, email, phone and address similarity into a read-only
hybrid duplicate score. It also provides a read-only Phase 5.3 calibration
runner that evaluates the scoring pipeline against the 150 labelled
`original_id` relationships using deterministic **proxy embeddings**; it is
not production-model calibration and does not change production configuration.
All-pairs bulk matching is not productized. Controlled detection is available
via `POST /api/duplicates/detect` (DRY_RUN default; PERSIST guarded and disabled
by default). The review API works over stored pairs.

## Status

| Item | Status |
| --- | --- |
| Spring Boot 3.5 + Java 21 | Implemented |
| Maven build + wrapper | Implemented |
| PostgreSQL / pgvector connection | Implemented |
| Hibernate `ddl-auto=validate` | Implemented |
| Flyway history validation | Implemented |
| Layered architecture | Implemented |
| REST read API | Implemented |
| Customer embedding generation | Implemented (single + batch) |
| Candidate retrieval (pgvector cosine) | Implemented (read-only) |
| Hybrid duplicate scoring | Implemented (read-only, configurable weights) |
| Calibration / evaluation (Phase 5.3) | Implemented (read-only; proxy embeddings only) |
| Spring AI Ollama integration | Implemented (`nomic-embed-text`, 768 dimensions; temporary) |
| Swagger UI / OpenAPI | Implemented |
| Unit / repository / controller tests | Implemented (194 database-independent tests + DB integration tests, 1 opt-in live test) |
| Duplicate-pair persistence / matching | Controlled detect endpoint implemented (DRY_RUN / guarded PERSIST) |
| Duplicate review API | Implemented (pair detail, confirm/reject/skip, append-only history) |
| Mutating-endpoint API key guard | Implemented (`X-API-Key`, local-profile bypass when key empty) |

## Stack

- Java 21, Spring Boot 3.5.16, Maven
- Spring Web, Spring Data JPA, Spring Validation
- PostgreSQL driver, HikariCP
- Flyway (core + PostgreSQL module)
- Hibernate 6.6 vector module (maps `vector(768)` to `float[]`)
- Spring AI Ollama starter (`nomic-embed-text`, 768 dimensions; temporary)
- Springdoc OpenAPI / Swagger UI
- Spring Boot Actuator
- JUnit 5, AssertJ, Mockito

## Package layout

```text
backend/src/main/java/com/smartdup
├── SmartDupApplication.java
├── config/       # OpenAPI, CORS and duplicate-scoring properties
├── controller/   # thin HTTP layer
├── service/      # read APIs, embedding pipeline, transactions
├── repository/   # Spring Data JPA repositories
├── entity/       # mappings for the existing Flyway-managed tables
├── dto/          # API responses and pagination envelope
├── mapper/       # entity -> DTO conversion
├── exception/    # domain exceptions + global problem-detail handler
└── util/         # safe pagination/sort construction
```

Controllers never call repositories and never return JPA entities.

## Configuration

Defaults are in `src/main/resources/application.yml` and match
`docker-compose.yml` and `.env.example`.

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/dupdb` | JDBC URL |
| `DB_USERNAME` | `dup` | Database user |
| `DB_PASSWORD` | `dup` | Database password |
| `DB_POOL_MAX_SIZE` | `10` | Hikari maximum pool size |
| `DB_POOL_MIN_IDLE` | `2` | Hikari minimum idle connections |
| `BACKEND_PORT` | `8080` | HTTP port |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Embedding endpoint |
| `OLLAMA_EMBEDDING_MODEL` | `nomic-embed-text` | Active embedding model (temporary) |
| `EMBEDDING_DIMENSIONS` | `768` | Expected/validated vector size |
| `EMBEDDING_BATCH_SIZE` | `25` | Default page size for batch generation |
| `DUPLICATE_EMBEDDING_WEIGHT` | `0.60` | Hybrid weight for embedding similarity |
| `DUPLICATE_NAME_WEIGHT` | `0.15` | Hybrid weight for name similarity |
| `DUPLICATE_EMAIL_WEIGHT` | `0.10` | Hybrid weight for email similarity |
| `DUPLICATE_PHONE_WEIGHT` | `0.10` | Hybrid weight for phone similarity |
| `DUPLICATE_ADDRESS_WEIGHT` | `0.05` | Hybrid weight for address similarity |
| `DUPLICATE_HIGH_THRESHOLD` | `0.85` | HIGH confidence threshold (unchanged, not validated by Phase 5.3) |
| `DUPLICATE_MEDIUM_THRESHOLD` | `0.70` | MEDIUM confidence threshold (unchanged, not validated by Phase 5.3) |
| `CALIBRATION_ENABLED` | `false` | Enable the opt-in read-only calibration runner |
| `CALIBRATION_NEGATIVE_COUNT` | `300` | Number of deterministic negative pairs |
| `CALIBRATION_SEED` | `42` | Fixed negative-sampling seed |
| `CALIBRATION_OUTPUT` | `target/calibration-report.md` | Markdown report output path |
| `OLLAMA_CONNECT_TIMEOUT` | `5s` | Maximum time to connect to Ollama |
| `OLLAMA_READ_TIMEOUT` | `120s` | Maximum time for one embedding request |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Allowed frontend origin |

`application-local.yml` enables DEBUG logging for `com.smartdup` and is optional.

The embedding timeout/read settings apply to the auto-configured `RestClient`
used by Spring AI. They bound a slow or unreachable Ollama instance without
changing the database or the previously stored embedding.

## Database integration

The backend connects to the **existing** `dupdb` database. It does not create
or modify tables at runtime:

- `spring.jpa.hibernate.ddl-auto=validate` verifies every entity mapping
  against the real schema at startup.
- Flyway validates the existing `flyway_schema_history` (V1–V6). The migration
  files are copied from `database/migrations` into the jar at build time by
  `maven-resources-plugin`; they are **not** duplicated in `src/main/resources`.
  V1–V5 are unchanged; V6 switches the vector column to `vector(768)` for
  `nomic-embed-text`.
- `baseline-on-migrate=true` and `baseline-version=0` preserve the adoption
  behaviour for a pre-Flyway database.
- The 950 existing customers are never modified by startup, migrations, read
  endpoints or embedding generation. Embedding writes only touch
  `record_embeddings`.

## Run

Start the database and load the dataset from the repository root:

```bash
docker compose up -d db
./scripts/migrate.sh
./scripts/load_data.sh
```

Then, from `backend/` with Java 21 installed:

```bash
./mvnw spring-boot:run
# optional: ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

The API is available at `http://localhost:8080`.

The read APIs work without Ollama. To use the embedding endpoints, Ollama must
be running and the temporary model must be pulled:

```bash
ollama pull nomic-embed-text
ollama list
```

### Run without a local JDK 21 (Docker)

From the repository root:

```bash
# Run from the repository root. The whole repo is mounted so that
# ../database/migrations stays visible to the Maven resource copy.
docker run --rm --network duplicate-detector_default \
  -e DB_URL=jdbc:postgresql://db:5432/dupdb \
  -e DB_USERNAME=dup -e DB_PASSWORD=dup \
  -e OLLAMA_BASE_URL=http://host.docker.internal:11434 \
  -p 8080:8080 \
  -v "$PWD":/workspace -w /workspace/backend \
  maven:3.9-eclipse-temurin-21 \
  mvn spring-boot:run
```

`host.docker.internal` reaches Ollama running on the Docker Desktop host
(macOS/Windows). On Linux, use the host gateway address or run Ollama in the
Compose network instead.

### Build a runnable jar

```bash
cd backend
./mvnw clean package
java -jar target/smartdup-backend-0.1.0-SNAPSHOT.jar
```

The jar contains the Flyway migrations copied from `database/migrations`.

## API

Base path: `/api`.

| Method | Path | Description |
| --- | --- | --- |
| GET | `/api/health` | Application + database + Flyway version |
| GET | `/api/customers` | Paginated customers |
| GET | `/api/customers/{id}` | One customer |
| GET | `/api/products` | Paginated products (empty for now) |
| GET | `/api/products/{id}` | One product |
| GET | `/api/duplicates` | Paginated duplicate pairs, optional `status` |
| GET | `/api/duplicates/{id}` | One pair with both sides resolved into full records |
| POST | `/api/duplicates/{id}/reviews` | Append a review and update the pair status |
| GET | `/api/duplicates/{id}/reviews` | Append-only review history, newest first |
| GET | `/api/duplicates/candidates/{customerId}` | Similar customers with read-only hybrid duplicate scores |
| POST | `/api/duplicates/detect?mode=DRY_RUN\|PERSIST` | Controlled detection (DRY_RUN default; PERSIST guarded) |
| GET | `/api/dashboard/stats` | Aggregate counters |
| POST | `/api/embeddings/customers/{id}` | Generate, reuse or skip one customer embedding |
| POST | `/api/embeddings/customers/generate-all` | Batch-generate embeddings with failure tracking |
| GET | `/api/embeddings/stats` | Embedding coverage and version counters |

Collection query parameters:

```text
page=0            zero-based page index
size=20           1..100
sort=field,asc    field must be whitelisted per endpoint
status=PENDING     /api/duplicates only: PENDING|CONFIRMED|REJECTED|SKIPPED
```

Errors use RFC 9457 `application/problem+json`.

### Duplicate pair review

`GET /api/duplicates/{id}` returns one candidate pair with both sides resolved
into full customer records for customer pairs (or full products for product
pairs), plus the similarity score and current review status.

`POST /api/duplicates/{id}/reviews` appends one row to `duplicate_reviews` and
updates `duplicate_pairs.status` in a single transaction, then returns both the
updated pair and the new review:

```json
{
  "decision": "CONFIRMED",
  "reviewer": "alice@example.fr",
  "comment": "Same person, different email"
}
```

| Field | Required | Constraint |
| --- | --- | --- |
| `decision` | yes | `CONFIRMED`, `REJECTED` or `SKIPPED` |
| `reviewer` | yes | 1–120 characters (`VARCHAR(120)`) |
| `comment` | no | at most 4000 characters (API limit; the column is `TEXT`) |

The decision becomes the new pair status. The transition matrix is deliberately
permissive: every decision is accepted from every status, so `PENDING` and
`SKIPPED` pairs can be resolved and `CONFIRMED` / `REJECTED` pairs can be
re-reviewed. History is append-only: a new submission never updates or deletes
earlier review rows.

| Current status | Allowed decisions | New status |
| --- | --- | --- |
| `PENDING` | `CONFIRMED`, `REJECTED`, `SKIPPED` | same as the decision |
| `SKIPPED` | `CONFIRMED`, `REJECTED`, `SKIPPED` | same as the decision |
| `CONFIRMED` | `CONFIRMED`, `REJECTED`, `SKIPPED` | same as the decision |
| `REJECTED` | `CONFIRMED`, `REJECTED`, `SKIPPED` | same as the decision |

`GET /api/duplicates/{id}/reviews` returns that history newest first. It
supports `page`, `size` and `sort`; the allowed sort fields are `id`, `createdAt`
and `decision`, and the default is `createdAt,desc`.

A missing pair returns `404`. Invalid bodies, unknown decisions, a missing
`reviewer` and over-long fields return `400` as RFC 9457 problem details.

### Controlled detection

`POST /api/duplicates/detect?mode=DRY_RUN|PERSIST` (default `DRY_RUN`) evaluates
candidate pairs using the existing retrieval + hybrid scorer.

- `DRY_RUN`: returns counts and a sample; writes nothing.
- `PERSIST`: inserts qualifying canonical pairs (`A < B`) as `PENDING`; idempotent;
  never overwrites an existing pair or its status. Sources without an active
  embedding are counted and skipped.

Response fields: `sourcesScanned`, `candidatesEvaluated`, `qualifying`,
`inserted`, `alreadyExisting`, `skippedNoEmbedding`, `thresholdUsed`, `sample`.

Guard: `app.duplicates.detect.persist-enabled` / `DUPLICATE_DETECT_PERSIST_ENABLED`
defaults to `false`. When disabled, `PERSIST` returns `409` with a clear message
stating the result is synthetic-only validated and not production-authorized.

Decision threshold default is `0.76` (synthetic-only owner decision 2026-12-14,
Option 2; not production-authorized).

### API key guard (mutating endpoints)

Mutating endpoints (`POST /api/embeddings/*`, `POST /api/duplicates/detect`,
`POST /api/duplicates/{id}/reviews`) require header `X-API-Key` when `API_KEY`
is set. When `API_KEY` is empty, mutating calls are allowed only on the `local`
Spring profile; otherwise they return `401`. GET endpoints, `/api/health`, and
Swagger remain open.

### Embedding generation

`POST /api/embeddings/customers/{id}` builds a canonical text representation
from the customer fields, computes its SHA-256 hash and returns one of:

- `GENERATED` — a new vector was stored and the previous active row (if any)
  was marked inactive.
- `SKIPPED` — the active vector already has the current content hash; no model
  call is made.
- `REUSED` — a stored vector for the same content exists from an earlier
  version; it is re-activated instead of calling the model again.

The model call happens before the old active row is deactivated, so an Ollama
failure leaves the previous embedding usable. Superseded rows are preserved,
never deleted; a partial unique index guarantees at most one active embedding
per customer/model.

`POST /api/embeddings/customers/generate-all` accepts optional query
parameters:

```text
batchSize=25       page size, 1..500 (defaults to EMBEDDING_BATCH_SIZE)
maxCustomers=10    optional cap for controlled runs
```

Each customer commits independently. Failures are logged and returned in the
`failures` array without stopping the rest of the batch. Re-running is safe:
unchanged records are skipped, and previously failed records are retried.

Embedding errors:

| Status | Meaning |
| --- | --- |
| `404` | Customer does not exist |
| `502` | The model returned an invalid vector or dimensions |
| `503` | Ollama is unreachable, timed out or returned an HTTP error |

### Candidate retrieval and hybrid scoring

`GET /api/duplicates/candidates/{customerId}` is a read-only pgvector lookup
with hybrid scoring. It does not call Ollama and never creates, updates or
deletes embeddings or duplicate pairs.

```text
topK=10           optional, 1..50 (default 10)
minSimilarity=0.5 optional, 0.0..1.0 (default 0.50)
```

The query runs in a single parameterized statement for the embedding stage:

1. Select the source customer's active embedding for the configured model.
2. Compare it with active customer embeddings of the same model using pgvector
   cosine distance (`<=>`), excluding the source customer.
3. Keep candidates whose clamped similarity `LEAST(1, GREATEST(0, 1 - distance))`
   meets `minSimilarity`.
4. Deduplicate by customer, order by ascending cosine distance and apply `topK`.

`topK` and `minSimilarity` therefore still filter on **embedding** similarity.
The returned set is then loaded as customers, scored with deterministic field
signals, and re-ordered by hybrid score (descending), with embedding similarity
and customer id as deterministic tie-breakers.

Response:

```json
{
  "sourceCustomerId": 1,
  "model": "nomic-embed-text",
  "results": [
    {
      "customerId": 802,
      "embeddingModel": "nomic-embed-text",
      "cosineDistance": 0.07,
      "embeddingSimilarity": 0.93,
      "nameSimilarity": 0.96,
      "emailSimilarity": 1.0,
      "phoneSimilarity": 1.0,
      "addressSimilarity": 0.82,
      "hybridScore": 0.934,
      "confidence": "HIGH"
    }
  ],
  "totalCandidates": 1
}
```

`embeddingSimilarity` is `1 - cosineDistance`, clamped to `[0, 1]`; higher
means more similar. The raw distance is returned unchanged.

#### Hybrid formula

```text
hybridScore =
    0.60 * embeddingSimilarity
  + 0.15 * nameSimilarity
  + 0.10 * emailSimilarity
  + 0.10 * phoneSimilarity
  + 0.05 * addressSimilarity
```

The values above are **initial engineering defaults**. Phase 5.3 evaluated
them with deterministic proxy embeddings, but they are **not calibrated**
against real `nomic-embed-text` vectors. Weights come from
`app.duplicate.scoring`; they must be finite and non-negative and must sum to
`1.0` (within `1e-6`) or application startup fails. Override them with
`DUPLICATE_*_WEIGHT`.

#### Field normalization and similarity

| Field | Normalization | Similarity |
| --- | --- | --- |
| Name | Unicode NFKC, lower-case, punctuation to space, whitespace collapse | Normalized Levenshtein over Unicode code points, `1 - distance / maxLength` |
| Email | Unicode NFKC, trim, lower-case | Exact equality: `1.0` or `0.0` |
| Phone | Strip spaces/hyphens/parentheses/punctuation; `+212...` and `00212...` become `+212...`; Moroccan `0XXXXXXXXX` becomes `+212XXXXXXXXX`; other international numbers keep `+<country><number>` | Exact equality: `1.0` or `0.0` |
| Address | Same text normalization as name | Normalized Levenshtein, `1 - distance / maxLength` |

Bare national phone numbers without a recognized prefix are not guessed.
Meaningful letters and accents are preserved; only punctuation noise and
formatting are removed.

If either side of a field is missing or blank, that field contributes `0.0`.
Its weight stays in the formula and is **not redistributed**, so absent data
cannot inflate a score. A missing field is treated as no evidence, not as a
match.

#### Confidence bands

```text
>= 0.85        HIGH
0.70 - 0.8499  MEDIUM
< 0.70         LOW
```

`high-threshold` and `medium-threshold` are configurable. These are initial
engineering bands, not statistically validated cut-offs.

#### Calibration and evaluation (Phase 5.3)

The calibration workflow is a read-only, opt-in CLI runner. It loads the
existing customers, builds labelled pairs, computes pair signals, evaluates
thresholds/weights and writes a Markdown report. It is disabled during normal
application runs and never writes customers, embeddings or duplicate pairs.

```bash
java -jar target/smartdup-backend-0.1.0-SNAPSHOT.jar \
  --spring.main.web-application-type=none \
  --app.calibration.enabled=true \
  --app.calibration.output=../docs/calibration-report.md
```

Evaluation design:

- **Positives:** the 150 existing `customers.original_id` links
  (`duplicate -> original`). Labels come from the dataset; none are invented.
- **Negatives:** 300 pairs sampled uniformly from all 950 customers with seed
  `42`, rejecting self-pairs, the same known identity group, known positive
  pairs and repeated pairs. They are deterministic **assumed negatives**, not
  manually adjudicated non-duplicates.
- **Embeddings:** only customer 1 has a real `nomic-embed-text` vector, so the
  runner uses `ProxyEmbeddingService`, a deterministic 768-dimensional hashed
  lexical embedding built from canonical customer text. It never reads labels,
  `is_seed_duplicate` or `original_id`, and it is explicitly marked
  `CALIBRATION_PROXY`, **not** `nomic-embed-text`. No Ollama call is made.
- **Metrics:** TP/FP/TN/FN, precision, recall, F1, accuracy, specificity, FPR
  and FNR, with safe zero-denominator handling and no intermediate rounding.
- **Sweeps:** thresholds `0.50, 0.55, 0.60, 0.65, 0.70, 0.75, 0.80, 0.85,
  0.90, 0.95` and weight configurations A `60/15/10/10/5`,
  B `70/10/5/10/5`, C `50/20/10/15/5`, D `40/20/15/20/5`.
- **Scope:** pair-level evaluation assumes the candidate pair has already been
  retrieved; it does not measure all-pairs candidate-generation recall.

Measured proxy results (current weights):

| Threshold | Precision | Recall | F1 | TP | FP | TN | FN |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0.50 | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| 0.55 | 1.0000 | 1.0000 | 1.0000 | 150 | 0 | 300 | 0 |
| 0.60 | 1.0000 | 0.9200 | 0.9583 | 138 | 0 | 300 | 12 |
| 0.65 | 1.0000 | 0.8733 | 0.9324 | 131 | 0 | 300 | 19 |
| 0.70 | 1.0000 | 0.5467 | 0.7069 | 82 | 0 | 300 | 68 |
| 0.75 | 1.0000 | 0.4600 | 0.6301 | 69 | 0 | 300 | 81 |
| 0.80 | 1.0000 | 0.0267 | 0.0519 | 4 | 0 | 300 | 146 |
| 0.85–0.95 | 0.0000 | 0.0000 | 0.0000 | 0 | 0 | 300 | 150 |

Positive hybrid scores: min `0.5548`, max `0.8159`, mean `0.7176`, median
`0.7146`, P25 `0.6691`, P75 `0.7809`. Negative hybrid scores: min `0.1853`,
max `0.4170`, mean `0.2625`, median `0.2609`, P25 `0.2393`, P75 `0.2839`.
The proxy overlap region is **none**.

Weight results at each configuration's best-F1 point:

| Configuration | Weights | Threshold | Precision | Recall | F1 | FP | FN |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A — Current | 60/15/10/10/5 | 0.55 | 1.0000 | 1.0000 | 1.0000 | 0 | 0 |
| B — Embedding-heavy | 70/10/5/10/5 | 0.60 | 1.0000 | 1.0000 | 1.0000 | 0 | 0 |
| C — Field-balanced | 50/20/10/15/5 | 0.50 | 1.0000 | 0.9600 | 0.9796 | 0 | 6 |
| D — Identity-heavy | 40/20/15/20/5 | 0.50 | 1.0000 | 0.9000 | 0.9474 | 0 | 15 |

Provisional recommendation (not applied): keep `60/15/10/10/5`, and if these
proxy conclusions survive real-embedding recalibration use `HIGH >= 0.60`,
`REVIEW 0.55 - < 0.60`, `LOW < 0.55`. Do not treat the current `0.85` HIGH or
`0.70` MEDIUM bands as validated: under proxy scoring `0.85` recovers none of
the known positives. No production configuration is changed automatically.
The full report is [`../docs/calibration-report.md`](../docs/calibration-report.md).

Errors:

| Status | Meaning |
| --- | --- |
| `400` | `topK` outside 1..50 or `minSimilarity` outside 0.0..1.0 |
| `404` | Customer does not exist, or has no active embedding for the configured model |

Only customer 1 currently has a real embedding, so the endpoint returns an
empty `results` array in the current database.

### Swagger UI

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Actuator: `http://localhost:8080/actuator/health`

## Tests

```bash
# database-independent suite (same selection as CI)
cd backend
./mvnw test \
  -Dtest='!*IntegrationTest,!*RepositoryTest,!Phase644GapAnalysisTest,!ExternalValidationPacketGenerationTest' \
  -Dsurefire.failIfNoSpecifiedTests=false

# additional database-dependent tests
docker compose up -d db
./mvnw test
```

The database-independent suite runs **194 tests** (0 failures). The repository
and integration tests listed below require a live, pre-seeded PostgreSQL/pgvector
database. The live Ollama check is opt-in. To run it:

```bash
OLLAMA_INTEGRATION_TEST=true \
OLLAMA_BASE_URL=http://localhost:11434 \
./mvnw -Dtest=OllamaEmbeddingIntegrationTest test
```

Test slices:

| Test | Kind | What it verifies |
| --- | --- | --- |
| `PaginationUtilsTest` | Unit | Defaults, allow-list, direction, bounds |
| `CustomerServiceTest` | Unit | Mapping and not-found handling |
| `DuplicateServiceTest` | Unit | Batch resolution of both pair sides |
| `DuplicateReviewPolicyTest` | Unit | Review status transition matrix |
| `DuplicateReviewServiceTest` | Unit | Transactional review append, status update, not-found and history ordering |
| `TextRepresentationBuilderTest` | Unit | Canonical field order, null/blank handling, phone/address/Unicode normalisation |
| `ContentHashServiceTest` | Unit | Known SHA-256 vector, determinism, change detection |
| `EmbeddingServiceTest` | Unit | Model pinning, dimension checks, non-finite values, provider error mapping |
| `EmbeddingGenerationServiceTest` | Unit | Skip, generate, reuse, version increments, failure preservation |
| `EmbeddingBatchServiceTest` | Unit | Paging, caps, outcome counters, failure tracking |
| `CandidateRetrievalServiceTest` | Unit | Validation, missing customer/embedding, empty results, field loading, hybrid ordering and DTO mapping |
| `FieldSimilarityServiceTest` | Unit | Name/address fuzzy similarity, email/phone exact equality, normalization, null and blank handling |
| `HybridDuplicateScoringServiceTest` | Unit | Weighted formula, all-zero/all-one signals, clamping and confidence bands |
| `DuplicateScoringPropertiesTest` | Unit | Invalid weights, thresholds and threshold ordering |
| `ClassificationMetricsTest` | Unit | TP/FP/TN/FN, precision/recall/F1/accuracy/specificity, inclusive thresholds and zero denominators |
| `CalibrationDatasetBuilderTest` | Unit | `original_id` positives, deterministic negative sampling, self/same-identity/positive exclusion, invalid labels |
| `ProxyEmbeddingServiceTest` | Unit | Deterministic 768-dimensional vectors, cosine similarity, blank input |
| `CalibrationWeightsTest` | Unit | Weight-sum and non-negative validation, weighted score and clamping |
| `ScoreDistributionTest` | Unit | Min/max/mean/median/P25/P75 and interpolation |
| `CalibrationEvaluatorTest` | Unit | Threshold sweep, best F1/precision/recall, weight comparison, distributions, overlap and reproducibility |
| `CalibrationReportWriterTest` | Unit | Proxy-vs-production labelling and rendered tables |
| `CalibrationServiceIntegrationTest` | Spring integration | Real 950-customer dataset, 150 positives, deterministic negatives, read-only counts, seed reproducibility |
| `EmbeddingControllerTest` | MVC slice | JSON contract, validation, 404/502/503 problem details |
| `CustomerControllerTest` | MVC slice | JSON, pagination, 404 problem detail, validation |
| `DuplicateControllerTest` | MVC slice | Status filter, enum validation and hybrid candidate endpoint contract |
| `DuplicateReviewControllerTest` | MVC slice | Pair detail, review submission validation, 404 and history order |
| `HealthControllerTest` | MVC slice | 200/503 health contract |
| `DatabaseMappingRepositoryTest` | JPA slice | Real PostgreSQL mapping: customer, product, pgvector, pair, review; all inserted rows roll back |
| `RecordEmbeddingRepositoryTest` | JPA slice | Real DB active/hash/version queries and uniqueness constraints |
| `EmbeddingGenerationIntegrationTest` | Spring integration | Real persistence, timestamps, skip, regenerate and reuse with mocked Ollama |
| `CandidateRetrievalIntegrationTest` | Spring integration | Real pgvector cosine distance, threshold, ordering, `topK`, source/inactive/model exclusion, deduplication, field loading, hybrid score and confidence |
| `OllamaEmbeddingIntegrationTest` | Live integration | Real `nomic-embed-text` call returns a finite 768-dimensional vector |

Repository and integration tests use `@AutoConfigureTestDatabase(replace = NONE)`
where applicable: no H2, no schema recreation. They are transactional and never
leave test data behind.

## Known limitations

- The embedding pipeline currently covers customers only; the generic
  `record_embeddings` schema still has a `product_id` extension point.
- `nomic-embed-text` is a temporary local model. The long-term `bge-m3`
  (1024-dimensional) target needs a future Flyway migration.
- Candidate retrieval currently compares one source customer at a time. There is
  no all-pairs scan, clustering, duplicate-pair persistence, automatic matching
  or review-write endpoint yet.
- Hybrid weights and confidence thresholds remain initial engineering defaults.
  Phase 5.3 evaluated the architecture and field signals using deterministic
  **proxy embeddings**, not `nomic-embed-text`; it did **not** validate the
  production model, and no configuration was changed automatically.
- The proxy calibration found that the current `0.85` HIGH threshold recovers
  none of the 150 known positives under proxy scoring. The provisional
  `HIGH >= 0.60`, `REVIEW 0.55 - < 0.60`, `LOW < 0.55` recommendation must be
  re-evaluated with real embeddings before it is applied.
- Calibration negatives are assumed negatives sampled from different known
  identities, not manually adjudicated non-duplicates, and the evaluation is
  pair-level rather than an all-pairs candidate-generation measurement.
- Only one real embedding (customer 1, `nomic-embed-text`) exists in the
  development database, so candidate results are empty until other customers
  are embedded. Retrieval never generates embeddings automatically.
- No automatic backfill at startup. Batches run only when the endpoint is
  called, and a full run makes one Ollama call per changed customer.
- `products` is empty until the product phase.
- No authentication/authorization; this is a local academic project.
- The backend is not yet part of `docker-compose.yml`; run it with Maven or a
  jar as shown above.
