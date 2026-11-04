-- Database bootstrap only.
--
-- This file is executed by the Postgres entrypoint exactly once, when the data
-- directory is created. It is NOT the schema source of truth: tables, indexes,
-- constraints and seed/dataset-adjacent objects are managed exclusively by
-- versioned Flyway migrations in database/migrations/.
--
-- The extension is provisioned here because CREATE EXTENSION normally requires
-- a superuser and must happen before the first migration. V1 repeats it with
-- IF NOT EXISTS so Flyway remains self-contained for non-Docker databases.

CREATE EXTENSION IF NOT EXISTS vector;
