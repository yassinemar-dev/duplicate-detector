#!/usr/bin/env bash
#
# Apply all versioned Flyway migrations to the Compose-managed database.
# Safe to run repeatedly: Flyway only executes pending versions.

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

cd "$ROOT_DIR"

echo "Starting database..."
docker compose up -d db

echo "Waiting for Postgres to be ready..."
until docker compose exec -T db pg_isready -U "$DB_USER" -d "$DB_NAME" >/dev/null 2>&1; do
  sleep 1
done

echo "Applying Flyway migrations..."
docker compose run --rm flyway migrate

echo "Flyway migration status:"
docker compose run --rm flyway info
