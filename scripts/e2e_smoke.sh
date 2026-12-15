#!/usr/bin/env bash
#
# End-to-end API smoke test for the Smart Duplicate Detection backend.
#
# Starts its own local backend (default port 8091) three times to exercise:
#   1. persist disabled (default)  -> PERSIST must return 409
#   2. persist enabled             -> PERSIST twice (idempotency), reviews
#   3. API_KEY set                 -> mutating call 401 without key, 200 with key
#
# Prerequisites: PostgreSQL reachable at $DB_URL with the synthetic dataset
# (950 customers, 950 active nomic-embed-text embeddings) and a built jar
# (the script runs `./mvnw -DskipTests package` if none exists).
#
# Usage:
#   ./scripts/e2e_smoke.sh            # from repository root
#   DB_URL=jdbc:postgresql://127.0.0.1:5433/dupdb ./scripts/e2e_smoke.sh
#
# This script writes duplicate_pairs/duplicate_reviews demo rows. Reset them
# afterwards with the SQL documented in docs/DEMO.md.

set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(dirname "$SCRIPT_DIR")"
cd "$ROOT_DIR"

API_PORT="${API_PORT:-8091}"
API="http://127.0.0.1:${API_PORT}"
DB_URL="${DB_URL:-jdbc:postgresql://127.0.0.1:5433/dupdb}"
DB_USERNAME="${DB_USERNAME:-dup}"
DB_PASSWORD="${DB_PASSWORD:-dup}"
JAR="$(ls backend/target/smartdup-backend-*.jar 2>/dev/null | grep -v original | head -1 || true)"
BACKEND_LOG="$(mktemp -t e2e-backend.XXXXXX.log)"
TMP_BODY="$(mktemp -t e2e-body.XXXXXX.json)"
BACKEND_PID=""

PASS=0
FAIL=0
STATUS=""
BODY=""

pass() { PASS=$((PASS + 1)); printf 'PASS  %-62s [%s]\n' "$1" "${2:-}"; }
fail() { FAIL=$((FAIL + 1)); printf 'FAIL  %-62s [%s] %s\n' "$1" "${2:-}" "${3:-}"; }

cleanup() {
  if [[ -n "$BACKEND_PID" ]] && kill -0 "$BACKEND_PID" 2>/dev/null; then
    kill "$BACKEND_PID" 2>/dev/null || true
    wait "$BACKEND_PID" 2>/dev/null || true
  fi
  rm -f "$TMP_BODY"
}
trap cleanup EXIT

stop_backend() {
  if [[ -n "$BACKEND_PID" ]] && kill -0 "$BACKEND_PID" 2>/dev/null; then
    kill "$BACKEND_PID" 2>/dev/null || true
    wait "$BACKEND_PID" 2>/dev/null || true
  fi
  BACKEND_PID=""
}

start_backend() {
  stop_backend
  env DB_URL="$DB_URL" DB_USERNAME="$DB_USERNAME" DB_PASSWORD="$DB_PASSWORD" "$@" \
    java -jar "$JAR" --server.port="$API_PORT" --spring.profiles.active=local \
    >"$BACKEND_LOG" 2>&1 &
  BACKEND_PID=$!
  for _ in $(seq 1 60); do
    if curl -fsS "$API/api/health" >/dev/null 2>&1; then
      return 0
    fi
    if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
      echo "Backend exited during startup. Log tail:"
      tail -30 "$BACKEND_LOG"
      return 1
    fi
    sleep 1
  done
  echo "Backend did not become healthy in 60s. Log tail:"
  tail -30 "$BACKEND_LOG"
  return 1
}

# http METHOD PATH [JSON_BODY] [EXTRA curl args...]
http() {
  local method="$1" path="$2" data="${3:-}"
  shift 2
  [[ $# -gt 0 ]] && shift
  local args=(-sS -o "$TMP_BODY" -w '%{http_code}' -X "$method" "$API$path")
  if [[ -n "$data" ]]; then
    args+=(-H 'Content-Type: application/json' -d "$data")
  fi
  args+=("$@")
  STATUS="$(curl "${args[@]}")" || STATUS="000"
  BODY="$(cat "$TMP_BODY" 2>/dev/null || true)"
}

expect_status() {
  local name="$1" expected="$2"
  if [[ "$STATUS" == "$expected" ]]; then
    pass "$name" "HTTP $STATUS"
  else
    fail "$name" "expected $expected, got $STATUS" "$(echo "$BODY" | head -c 300)"
  fi
}

expect_json() {
  local name="$1" filter="$2"
  if echo "$BODY" | jq -e "$filter" >/dev/null 2>&1; then
    pass "$name" "HTTP $STATUS"
  else
    fail "$name" "JSON assertion failed: $filter" "$(echo "$BODY" | head -c 300)"
  fi
}

expect_body_contains() {
  local name="$1" needle="$2"
  if echo "$BODY" | grep -q -- "$needle"; then
    pass "$name" "HTTP $STATUS"
  else
    fail "$name" "body does not contain '$needle'" "$(echo "$BODY" | head -c 300)"
  fi
}

section() { printf '\n===== %s =====\n' "$1"; }

echo "E2E smoke: API=$API DB_URL=$DB_URL"
echo "Endpoint mappings in code: $(grep -Rho '@\(Get\|Post\|Put\|Delete\)Mapping' backend/src/main/java/com/smartdup/controller | wc -l | tr -d ' ')"
echo "Backend log: $BACKEND_LOG"

if [[ -z "$JAR" ]]; then
  echo "No backend jar found; building (this can take a minute)..."
  (cd backend && ./mvnw -B -q -DskipTests package) || { echo "BUILD FAILED"; exit 1; }
  JAR="$(ls backend/target/smartdup-backend-*.jar | grep -v original | head -1)"
fi
echo "Jar: $JAR"

# ---------------------------------------------------------------------------
section "Session 1: persist disabled (default), no API key, local profile"
# ---------------------------------------------------------------------------
start_backend || exit 1

http GET /api/health; expect_status "GET /api/health" 200; expect_json "health UP" '.status=="UP" and .database=="UP"'

http GET "/api/dashboard/stats"; expect_status "GET /api/dashboard/stats" 200; expect_json "dashboard has counters" '.totalCustomers>=0'

http GET "/api/customers?page=0&size=5&sort=fullName,asc"; expect_status "GET /api/customers" 200; expect_json "customers page" '.content|length>=1'

http GET /api/customers/1; expect_status "GET /api/customers/1" 200; expect_json "customer detail" '.id==1'

http GET /api/customers/999999; expect_status "GET /api/customers/999999 (404)" 404

http GET "/api/products?page=0&size=5"; expect_status "GET /api/products" 200; expect_json "products page" 'has("content")'

http GET /api/products/1; expect_status "GET /api/products/1 (404, empty table)" 404

http GET /api/embeddings/stats; expect_status "GET /api/embeddings/stats" 200; expect_json "embedding stats" '.customersWithActiveEmbedding>=0 and .customersWithoutActiveEmbedding>=0'

# One seeded duplicate (801, original 1) plus two ordinary customers.
for cid in 1 801 802; do
  http GET "/api/duplicates/candidates/${cid}?topK=5&minSimilarity=0.50"
  expect_status "GET /api/duplicates/candidates/${cid}" 200
  expect_json "candidates ${cid} shape" '.sourceCustomerId=='"$cid"' and (.results|type=="array")'
done

http GET "/api/duplicates?page=0&size=5"; expect_status "GET /api/duplicates" 200

http POST "/api/duplicates/detect?mode=DRY_RUN&page=0&size=20"; expect_status "POST detect DRY_RUN" 200
expect_json "dry-run writes nothing" '.mode=="DRY_RUN" and .inserted==0 and .thresholdUsed==0.76'

http POST "/api/duplicates/detect?mode=PERSIST&page=0&size=20"; expect_status "POST detect PERSIST (guard disabled -> 409)" 409
expect_body_contains "409 cites synthetic-only" "synthetic-only"
expect_body_contains "409 cites not production-authorized" "NOT production-authorized"

http POST "/api/embeddings/customers/1"; expect_status "POST /api/embeddings/customers/1" 200
http POST "/api/embeddings/customers/generate-all?batchSize=1&maxCustomers=1"; expect_status "POST /api/embeddings/customers/generate-all" 200

# ---------------------------------------------------------------------------
section "Session 2: persist enabled, no API key"
# ---------------------------------------------------------------------------
start_backend DUPLICATE_DETECT_PERSIST_ENABLED=true || exit 1

http POST "/api/duplicates/detect?mode=PERSIST&page=0&size=20"; expect_status "POST detect PERSIST #1" 200
expect_json "persist #1 inserted>=0" '.mode=="PERSIST"'

http POST "/api/duplicates/detect?mode=PERSIST&page=0&size=20"; expect_status "POST detect PERSIST #2 (idempotent)" 200
expect_json "persist #2 inserted==0" '.inserted==0 and .alreadyExisting>=1'

http GET "/api/duplicates?status=PENDING&page=0&size=3&sort=id,asc"; expect_status "GET /api/duplicates?status=PENDING" 200
PAIR_IDS=($(echo "$BODY" | jq -r '.content[].id'))
if [[ ${#PAIR_IDS[@]} -eq 0 ]]; then
  fail "persisted pairs available for review" "no PENDING pair found after PERSIST"
  PAIR_ID=1
else
  pass "persisted pairs available for review" "count=${#PAIR_IDS[@]}"
  PAIR_ID="${PAIR_IDS[0]}"
fi
PAIR2_ID="${PAIR_IDS[1]:-$PAIR_ID}"

http GET "/api/duplicates/${PAIR_ID}"; expect_status "GET /api/duplicates/${PAIR_ID}" 200; expect_json "pair detail" '.id=='"$PAIR_ID"''

http GET "/api/duplicates/${PAIR_ID}/reviews"; expect_status "GET reviews (empty history)" 200

http POST "/api/duplicates/${PAIR_ID}/reviews" '{"decision":"CONFIRMED","reviewer":"e2e.reviewer","comment":"e2e confirm"}'
expect_status "POST review CONFIRMED" 201; expect_json "pair now CONFIRMED" '.pair.status=="CONFIRMED" and .review.decision=="CONFIRMED"'

http POST "/api/duplicates/${PAIR2_ID}/reviews" '{"decision":"REJECTED","reviewer":"e2e.reviewer","comment":"e2e reject"}'
expect_status "POST review REJECTED" 201; expect_json "pair now REJECTED" '.pair.status=="REJECTED"'

http POST "/api/duplicates/${PAIR2_ID}/reviews" '{"decision":"SKIPPED","reviewer":"e2e.reviewer"}'
expect_status "POST review SKIPPED" 201; expect_json "pair now SKIPPED" '.pair.status=="SKIPPED"'

http POST "/api/duplicates/${PAIR_ID}/reviews" '{"decision":"REJECTED","reviewer":"e2e.reviewer","comment":"re-review of confirmed pair"}'
expect_status "POST re-review of CONFIRMED pair" 201; expect_json "re-review updated status" '.pair.status=="REJECTED"'

http GET "/api/duplicates/${PAIR_ID}/reviews?page=0&size=10&sort=createdAt,desc"
expect_status "GET review history" 200
expect_json "history keeps all rows (>=2) and newest first" '.totalElements>=2 and .content[0].decision=="REJECTED"'

http POST "/api/duplicates/${PAIR_ID}/reviews" '{"decision":"MAYBE","reviewer":"e2e.reviewer"}'
expect_status "POST invalid decision -> 400" 400

http POST "/api/duplicates/${PAIR_ID}/reviews" '{"decision":"CONFIRMED","reviewer":"  "}'
expect_status "POST missing reviewer -> 400" 400

http POST "/api/duplicates/999999/reviews" '{"decision":"CONFIRMED","reviewer":"e2e.reviewer"}'
expect_status "POST review unknown pair -> 404" 404

# ---------------------------------------------------------------------------
section "Session 3: API_KEY set"
# ---------------------------------------------------------------------------
start_backend API_KEY=smoke-secret || exit 1

http POST "/api/duplicates/detect?mode=DRY_RUN&page=0&size=5"; expect_status "mutating without key -> 401" 401
http POST "/api/duplicates/detect?mode=DRY_RUN&page=0&size=5" "" -H 'X-API-Key: wrong'; expect_status "mutating wrong key -> 401" 401
http POST "/api/duplicates/detect?mode=DRY_RUN&page=0&size=5" "" -H 'X-API-Key: smoke-secret'; expect_status "mutating with key -> 200" 200

http GET /api/health; expect_status "GET health stays open with API_KEY" 200
http GET "/api/duplicates?page=0&size=1"; expect_status "GET duplicates stays open with API_KEY" 200

# ---------------------------------------------------------------------------
printf '\n===== SUMMARY =====\n'
printf 'PASS=%d FAIL=%d\n' "$PASS" "$FAIL"
if [[ "$FAIL" -gt 0 ]]; then
  echo "RESULT: FAIL"
  exit 1
fi
echo "RESULT: PASS"
