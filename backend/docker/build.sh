#!/usr/bin/env bash
# Builds the backend inside the Docker image (ADR 0012). jOOQ codegen needs a database and a Railway
# build has no Docker for Testcontainers, so this starts Postgres 16 in the build container and points
# the codegen at it (JOOQ_DB_HOST); the plugin runs the Flyway migrations there.
# Usage (from backend/, as root in the build container):  docker/build.sh
set -euo pipefail

PG_BIN="${PG_BIN:-/usr/lib/postgresql/16/bin}"
PG_DATA="$(mktemp -d)"

chown postgres "$PG_DATA"
as_postgres() { su postgres -s /bin/bash -c "$*"; }

as_postgres "$PG_BIN/initdb -D $PG_DATA -A trust -U postgres" >/dev/null
as_postgres "$PG_BIN/pg_ctl -D $PG_DATA -o '-k /tmp -c listen_addresses=localhost' -w start" >/dev/null
trap 'as_postgres "$PG_BIN/pg_ctl -D $PG_DATA -m fast stop" >/dev/null' EXIT

psql -h localhost -U postgres -d postgres -v ON_ERROR_STOP=1 -q -c "CREATE DATABASE multisport"

JOOQ_DB_HOST=localhost ./gradlew --no-daemon quarkusBuild -x test
