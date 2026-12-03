#!/usr/bin/env bash
# Sync the last week of Garmin activities and daily recovery into Postgres (schema v2).
#
# Idempotent: ingest.py upserts, so re-running never duplicates — it refreshes the window.
# Runs on this Mac (Garmin tokens live in ~/.garminconnect; DB creds in pipeline/.env).
#
# Usage:  ./sync.sh [DAYS]        # DAYS defaults to 7
set -euo pipefail

DAYS="${1:-7}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# Resolve uv by absolute path too, so this works under cron/launchd's minimal PATH.
UV="$(command -v uv || echo /opt/homebrew/bin/uv)"

# N days ago as YYYY-MM-DD — BSD date (macOS) first, then GNU date (Linux).
since="$(date -v-"${DAYS}"d +%F 2>/dev/null || date -d "${DAYS} days ago" +%F)"

echo "[$(date '+%F %T')] multisport: syncing activities and recovery since ${since}"
exec "$UV" run \
  --with "garminconnect==0.3.2" \
  --with "psycopg[binary]" \
  --with python-dotenv \
  python "${SCRIPT_DIR}/ingest.py" --since "${since}" --recovery-since "${since}"
