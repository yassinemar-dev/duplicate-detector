#!/usr/bin/env bash
# Idempotent, non-destructive demo setup for the Smart Duplicate Detection System.
# - Starts PostgreSQL (Docker Compose)
# - Applies Flyway migrations
# - Loads the synthetic dataset (only missing rows)
# - Checks embedding coverage and prints next steps
#
# Does NOT drop tables, delete rows, regenerate embeddings automatically, or
# enable PERSIST mode.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(dirname "$SCRIPT_DIR")"

if [[ -f "$ROOT_DIR/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT_DIR/.env"
  set +a
fi

DB_NAME="${POSTGRES_DB:-dupdb}"
DB_USER="${POSTGRES_USER:-dup}"
MODEL="${OLLAMA_EMBEDDING_MODEL:-nomic-embed-text}"
API_URL="${API_URL:-http://localhost:${BACKEND_PORT:-8080}}"

cd "$ROOT_DIR"

echo "==> Checking Docker..."
docker info >/dev/null 2>&1 || { echo "ERROR: Docker is not running." >&2; exit 1; }

echo "==> Starting database and applying migrations..."
docker compose up -d db
"$SCRIPT_DIR/migrate.sh"

echo "==> Loading synthetic dataset (non-destructive)..."
"$SCRIPT_DIR/load_data.sh"

echo "==> Checking data state..."
CUSTOMERS=$(docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -tAc "SELECT COUNT(*) FROM customers;" | tr -d '[:space:]')
EMBEDDINGS=$(docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -tAc "SELECT COUNT(DISTINCT customer_id) FROM record_embeddings WHERE model='${MODEL}' AND is_active=TRUE;" | tr -d '[:space:]')
PAIRS=$(docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -tAc "SELECT COUNT(*) FROM duplicate_pairs;" | tr -d '[:space:]')
REVIEWS=$(docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -tAc "SELECT COUNT(*) FROM duplicate_reviews;" | tr -d '[:space:]')

echo ""
echo "State:"
echo "  customers:         ${CUSTOMERS} (expected 950)"
echo "  active embeddings: ${EMBEDDINGS} (expected 950, model=${MODEL})"
echo "  duplicate_pairs:   ${PAIRS}"
echo "  duplicate_reviews: ${REVIEWS}"

if [[ "${EMBEDDINGS}" -lt 950 ]]; then
  echo ""
  echo "WARNING: embeddings are incomplete (${EMBEDDINGS}/950)."
  echo "Generate the missing ones before running detection:"
  echo "  1. Start Ollama and pull the model:"
  echo "       ollama pull ${MODEL}"
  echo "  2. Start the backend (local profile for no API key):"
  echo "       cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local"
  echo "  3. Generate embeddings (idempotent; skips existing):"
  echo "       curl -X POST '${API_URL}/api/embeddings/customers/generate-all?batchSize=25'"
fi

echo ""
echo "Next steps:"
echo "  Backend (local):  cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local"
echo "  Backend (Docker): docker compose up -d --build backend   # uses API_KEY / DB env from .env"
echo "  Frontend:         cd frontend && npm install && npm run dev"
echo "  Health:           curl -s ${API_URL}/api/health | jq"
echo "  Dry-run detect:   curl -s -X POST '${API_URL}/api/duplicates/detect?mode=DRY_RUN' | jq"
echo ""
echo "Demo setup complete (no destructive changes made)."
