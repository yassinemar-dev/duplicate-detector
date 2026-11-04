#!/usr/bin/env bash
#
# Non-destructive loader for datasets/customers.csv.
#
# - Applies pending Flyway migrations first.
# - Loads the CSV into a temporary table (the dataset folder is mounted at
#   /datasets inside the db container).
# - Inserts only rows whose id does not already exist. Existing customers are
#   never truncated, deleted or overwritten.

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
CSV="$ROOT_DIR/datasets/customers.csv"

if [[ ! -f "$CSV" ]]; then
  echo "ERROR: $CSV not found." >&2
  echo "Generate it first: python3 scripts/generate_data.py" >&2
  exit 1
fi

cd "$ROOT_DIR"

"$SCRIPT_DIR/migrate.sh"

before="$(
  docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -tAc \
    "SELECT COUNT(*) FROM customers;" | tr -d '[:space:]'
)"

echo "Loading $CSV without replacing existing rows..."
docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1 <<'SQL'
CREATE TEMP TABLE customers_import (
    id                BIGINT,
    full_name         TEXT,
    email             TEXT,
    phone             TEXT,
    address           TEXT,
    city              TEXT,
    is_seed_duplicate BOOLEAN,
    original_id       BIGINT
);

\copy customers_import (id, full_name, email, phone, address, city, is_seed_duplicate, original_id) FROM '/datasets/customers.csv' WITH (FORMAT csv, HEADER true)

INSERT INTO customers
    (id, full_name, email, phone, address, city, is_seed_duplicate, original_id)
SELECT
    id, full_name, email, phone, address, city,
    COALESCE(is_seed_duplicate, false), original_id
FROM customers_import
ON CONFLICT (id) DO NOTHING;

SELECT setval(
    pg_get_serial_sequence('customers', 'id'),
    COALESCE((SELECT MAX(id) FROM customers), 1),
    true
);
SQL

after="$(
  docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -tAc \
    "SELECT COUNT(*) FROM customers;" | tr -d '[:space:]'
)"

echo "Inserted $((after - before)) new customer(s); existing rows were preserved."
echo "Done. Row counts:"
docker compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -c \
  "SELECT COUNT(*) AS total,
          COUNT(*) FILTER (WHERE is_seed_duplicate) AS duplicates,
          COUNT(*) FILTER (WHERE NOT is_seed_duplicate) AS originals,
          COUNT(*) FILTER (WHERE NOT is_seed_duplicate AND id <= 800) AS expected_originals
   FROM customers;"
