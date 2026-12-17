#!/bin/sh
# Backup bazy SlavSztanga poza OCI (S3-compatible) z retencją i raportem
# do platformy. Konfiguracja wyłącznie przez env (sekrety nie w repo):
#
#   DATABASE_URL            postgres://... (produkcja) albo sqlite:/ścieżka
#   BACKUP_S3_ENDPOINT      np. https://<konto>.r2.cloudflarestorage.com
#   BACKUP_S3_BUCKET / BACKUP_S3_REGION / BACKUP_S3_ACCESS_KEY / BACKUP_S3_SECRET_KEY
#   BACKUP_PREFIX           domyślnie slavsztanga/
#   BACKUP_RETENTION_DAYS   domyślnie 30
#   BACKUP_LOCAL_DIR        kopie lokalne (domyślnie ./backups), też z retencją
#   BACKUP_REPORT_URL       np. https://slav-sztanga.duckdns.org/api/v1/system/backup-report
#   BACKUP_REPORT_TOKEN     ten sam co w .env backendu
#
# Cron na VM (codziennie 03:17):  17 3 * * * cd ~/slavsztanga && sh scripts/backup.sh >> backups/backup.log 2>&1
# Bez zmiennych S3 robi tylko kopię lokalną (przydatne do testu odtwarzania).
set -eu
cd "$(dirname "$0")/.."
# Wczytaj .env serwera, jeśli istnieje (DATABASE_URL, token raportu).
if [ -f .env ]; then
  set -a
  # shellcheck disable=SC1091
  . ./.env
  set +a
fi
PREFIX="${BACKUP_PREFIX:-slavsztanga/}"
RETENTION="${BACKUP_RETENTION_DAYS:-30}"
LOCAL_DIR="${BACKUP_LOCAL_DIR:-backups}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$LOCAL_DIR"

report() {
  status="$1"; key="$2"; size="$3"; detail="$4"
  if [ -n "${BACKUP_REPORT_URL:-}" ] && [ -n "${BACKUP_REPORT_TOKEN:-}" ]; then
    python3 - "$status" "$key" "$size" "$detail" <<'PY' || true
import json, os, sys, urllib.request
status, key, size, detail = sys.argv[1:5]
payload = json.dumps({
    "status": status,
    "destination": os.environ.get("BACKUP_S3_BUCKET", "local"),
    "object_key": key,
    "size_bytes": int(size or 0),
    "detail": detail,
}).encode()
req = urllib.request.Request(
    os.environ["BACKUP_REPORT_URL"], data=payload, method="POST",
    headers={"Content-Type": "application/json",
             "x-report-token": os.environ["BACKUP_REPORT_TOKEN"]},
)
urllib.request.urlopen(req, timeout=30).read()
PY
  fi
}

fail() {
  echo "BŁĄD BACKUPU: $1" >&2
  report error "" 0 "$1"
  exit 1
}

case "${DATABASE_URL:-}" in
  postgres://*|postgresql://*)
    FILE="$LOCAL_DIR/slavsztanga-$STAMP.dump.gz"
    # pg_dump z kontenera bazy, jeśli działa compose; inaczej lokalny pg_dump.
    if docker compose -f infra/docker-compose.yml ps db >/dev/null 2>&1; then
      docker compose -f infra/docker-compose.yml exec -T db \
        pg_dump -U slavsztanga -Fc slavsztanga | gzip > "$FILE" \
        || fail "pg_dump w kontenerze nie wyszedł"
    else
      command -v pg_dump >/dev/null || fail "brak pg_dump i kontenera db"
      pg_dump -Fc "$DATABASE_URL" | gzip > "$FILE" || fail "pg_dump nie wyszedł"
    fi
    ;;
  sqlite:*)
    SRC="${DATABASE_URL#sqlite:}"
    SRC="${SRC%%\?*}"
    [ -f "$SRC" ] || fail "brak pliku SQLite: $SRC"
    FILE="$LOCAL_DIR/slavsztanga-$STAMP.sqlite.gz"
    # Kopia przez sqlite3 .backup (spójna przy WAL), awaryjnie cp.
    if command -v sqlite3 >/dev/null; then
      TMP="$LOCAL_DIR/.tmp-$STAMP.sqlite"
      sqlite3 "$SRC" ".backup '$TMP'" || fail "sqlite3 .backup nie wyszedł"
      gzip -c "$TMP" > "$FILE"
      rm -f "$TMP"
    else
      gzip -c "$SRC" > "$FILE"
    fi
    ;;
  *)
    fail "DATABASE_URL musi zaczynać się od postgres:// albo sqlite:"
    ;;
esac

SIZE="$(wc -c < "$FILE" | tr -d ' ')"
[ "$SIZE" -gt 100 ] || fail "backup podejrzanie mały ($SIZE B): $FILE"
sha256sum "$FILE" > "$FILE.sha256" 2>/dev/null || shasum -a 256 "$FILE" > "$FILE.sha256"
KEY="$PREFIX$(basename "$FILE")"
echo "Backup lokalny: $FILE ($SIZE B)"

if [ -n "${BACKUP_S3_BUCKET:-}" ]; then
  python3 scripts/s3.py put "$FILE" "$KEY" || fail "wysyłka do S3 nie wyszła"
  python3 scripts/s3.py put "$FILE.sha256" "$KEY.sha256" || fail "wysyłka sumy kontrolnej nie wyszła"
  python3 scripts/s3.py prune "$PREFIX" "$RETENTION" || echo "Uwaga: retencja S3 nie wyszła" >&2
else
  echo "Brak BACKUP_S3_BUCKET — tylko kopia lokalna (ustaw env, aby wysyłać poza OCI)."
fi

# Retencja lokalna.
find "$LOCAL_DIR" -name 'slavsztanga-*' -type f -mtime "+$RETENTION" -delete 2>/dev/null || true
report ok "$KEY" "$SIZE" ""
echo "OK backup $KEY"
