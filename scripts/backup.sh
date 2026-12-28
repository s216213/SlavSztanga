#!/bin/bash
# Jedyna procedura backupu bazy SlavSztanga (patrz docs/OPERACJE.md).
# Lokalny backup z walidacją dumpu, retencją i raportem do platformy.
# Konfiguracja wyłącznie przez env (sekrety nie w repo):
#
#   DATABASE_URL            postgres://… albo sqlite:ścieżka
#   BACKUP_RETENTION_DAYS   domyślnie 30
#   BACKUP_LOCAL_DIR        katalog kopii (domyślnie ./backups)
#   BACKUP_REPORT_URL       np. https://slav-sztanga.duckdns.org/api/v1/system/backup-report
#   BACKUP_REPORT_TOKEN     ten sam co w .env backendu
#
# Cron na VM (codziennie 03:17, bash — pipefail jest wymagany):
#   17 3 * * * cd ~/slavsztanga && bash scripts/backup.sh >> backups/backup.log 2>&1
# Kopia zostaje tylko na tej maszynie — nie chroni przed utratą VM.
set -euo pipefail
# Backup zawiera pełne dane — pliki tylko dla właściciela.
umask 077
cd "$(dirname "$0")/.."
# Zmienne podane wprost (test, deploy) mają pierwszeństwo przed .env.
_PRESET_DATABASE_URL="${DATABASE_URL:-}"
_PRESET_BACKUP_DIR="${BACKUP_LOCAL_DIR:-}"
# .env NIE jest skryptem shella (wartości mogą mieć spacje/znaki specjalne,
# np. SUPERADMIN_NAME) — parsujemy tylko potrzebne klucze, bez source.
if [ -f .env ]; then
  for _k in DATABASE_URL BACKUP_RETENTION_DAYS BACKUP_LOCAL_DIR BACKUP_REPORT_URL BACKUP_REPORT_TOKEN; do
    if [ -z "${!_k:-}" ]; then
      _v="$(grep "^${_k}=" .env 2>/dev/null | head -n 1 | cut -d= -f2- | tr -d '\r' | sed 's/^"//; s/"$//' || true)"
      if [ -n "$_v" ]; then export "${_k}=${_v}"; fi
    fi
  done
fi
if [ -n "$_PRESET_DATABASE_URL" ]; then DATABASE_URL="$_PRESET_DATABASE_URL"; fi
if [ -n "$_PRESET_BACKUP_DIR" ]; then BACKUP_LOCAL_DIR="$_PRESET_BACKUP_DIR"; fi
RETENTION="${BACKUP_RETENTION_DAYS:-30}"
case "$RETENTION" in
  ''|*[!0-9]*) echo "BŁĄD: BACKUP_RETENTION_DAYS musi być liczbą całkowitą >= 0" >&2; exit 1 ;;
esac
LOCAL_DIR="${BACKUP_LOCAL_DIR:-backups}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$LOCAL_DIR"

report() {
  local status="$1" key="$2" size="$3" detail="$4"
  if [ -n "${BACKUP_REPORT_URL:-}" ] && [ -n "${BACKUP_REPORT_TOKEN:-}" ]; then
    python3 - "$status" "$key" "$size" "$detail" <<'PY' || true
import json, os, sys, urllib.request
status, key, size, detail = sys.argv[1:5]
payload = json.dumps({
    "status": status,
    "destination": "local",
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

TMP_FILE=""
cleanup_tmp() {
  if [ -n "$TMP_FILE" ]; then rm -f "$TMP_FILE"; fi
}
trap cleanup_tmp EXIT

fail() {
  echo "BŁĄD BACKUPU: $1" >&2
  cleanup_tmp
  report error "" 0 "$1"
  exit 1
}

# Walidacja: gzip -t zawsze; dump PostgreSQL dodatkowo pg_restore --list
# (czy format custom da się odczytać, bez odtwarzania danych).
validate_pg_dump() {
  local file="$1"
  gzip -t "$file" || fail "gzip -t nie przeszedł: $file"
  if [ -n "${DB_CONTAINER:-}" ]; then
    gunzip -c "$file" | docker compose -f infra/docker-compose.yml --env-file .env \
      exec -T db pg_restore --list >/dev/null \
      || fail "pg_restore --list (kontener db) odrzucił dump"
  elif command -v pg_restore >/dev/null; then
    gunzip -c "$file" | pg_restore --list >/dev/null \
      || fail "pg_restore --list odrzucił dump"
  else
    fail "brak pg_restore (kontener db ani lokalny) — nie mogę zwalidować dumpu"
  fi
}

case "${DATABASE_URL:-}" in
  postgres://*|postgresql://*)
    FILE="$LOCAL_DIR/slavsztanga-$STAMP.dump.gz"
    TMP_FILE="$LOCAL_DIR/.tmp-$STAMP.dump.gz"
    DB_CONTAINER=""
    if command -v docker >/dev/null && [ -f .env ]; then
      DB_CONTAINER="$(docker compose -f infra/docker-compose.yml --env-file .env \
        ps --status running -q db 2>/dev/null || true)"
    fi
    # pipefail: błąd pg_dump nie może zostać ukryty przez sukces gzip.
    if [ -n "$DB_CONTAINER" ]; then
      docker compose -f infra/docker-compose.yml --env-file .env exec -T db \
        pg_dump -U slavsztanga -Fc slavsztanga | gzip > "$TMP_FILE" \
        || fail "pg_dump w kontenerze nie wyszedł"
    else
      command -v pg_dump >/dev/null || fail "brak pg_dump i działającego kontenera db"
      pg_dump -Fc "$DATABASE_URL" | gzip > "$TMP_FILE" || fail "pg_dump nie wyszedł"
    fi
    validate_pg_dump "$TMP_FILE"
    ;;
  sqlite:*)
    SRC="${DATABASE_URL#sqlite:}"
    SRC="${SRC%%\?*}"
    [ -f "$SRC" ] || fail "brak pliku SQLite: $SRC"
    FILE="$LOCAL_DIR/slavsztanga-$STAMP.sqlite.gz"
    TMP_FILE="$LOCAL_DIR/.tmp-$STAMP.sqlite.gz"
    if command -v sqlite3 >/dev/null; then
      TMP_DB="$LOCAL_DIR/.tmp-$STAMP.sqlite"
      # Apostrof w ścieżce nie może wyłamać się z komendy .backup.
      TMP_DB_SQL=${TMP_DB//\'/\'\'}
      sqlite3 "$SRC" ".backup '$TMP_DB_SQL'" || fail "sqlite3 .backup nie wyszedł"
      RESULT="$(sqlite3 "$TMP_DB" 'pragma integrity_check;')"
      if [ "$RESULT" != "ok" ]; then
        rm -f "$TMP_DB"
        fail "integrity_check kopii SQLite: $RESULT"
      fi
      gzip -c "$TMP_DB" > "$TMP_FILE"
      rm -f "$TMP_DB"
    else
      # Bez sqlite3 gzip żywego pliku może pominąć WAL i dać
      # niespójną kopię — lepiej głośny błąd niż cichy zły backup.
      fail "brak sqlite3 — nie mogę wykonać spójnej kopii SQLite (WAL)"
    fi
    gzip -t "$TMP_FILE" || fail "gzip -t nie przeszedł: $TMP_FILE"
    ;;
  *)
    fail "DATABASE_URL musi zaczynać się od postgres:// albo sqlite:"
    ;;
esac

SIZE="$(wc -c < "$TMP_FILE" | tr -d ' ')"
[ "$SIZE" -gt 100 ] || fail "backup podejrzanie mały ($SIZE B)"
# Dopiero zwalidowany plik dostaje docelową nazwę (atomowy rename).
mv "$TMP_FILE" "$FILE"
TMP_FILE=""
sha256sum "$FILE" > "$FILE.sha256" 2>/dev/null || shasum -a 256 "$FILE" > "$FILE.sha256"
echo "Backup lokalny (zwalidowany): $FILE ($SIZE B)"
find "$LOCAL_DIR" -maxdepth 1 -type f -mtime "+$RETENTION" \
  \( -name 'slavsztanga-*.dump.gz' -o -name 'slavsztanga-*.sqlite.gz' \
     -o -name 'slavsztanga-*.dump.gz.sha256' -o -name 'slavsztanga-*.sqlite.gz.sha256' \) \
  -delete 2>/dev/null || true
report ok "$FILE" "$SIZE" ""
echo "OK backup $FILE"
