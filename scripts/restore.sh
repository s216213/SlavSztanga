#!/bin/sh
# Odtwarzanie backupu SlavSztanga. ZAWSZE najpierw test na osobnej bazie
# (scripts/backup-test.sh), produkcję odtwarzaj świadomie.
#
# Użycie:
#   sh scripts/restore.sh <klucz-s3|plik-lokalny> <DATABASE_URL-celu>
# Przykłady:
#   sh scripts/restore.sh slavsztanga/slavsztanga-20261217T031700Z.dump.gz \
#       postgres://slavsztanga:haslo@localhost:5432/slavsztanga_restore_test
#   sh scripts/restore.sh backups/slavsztanga-20261217T031700Z.sqlite.gz \
#       sqlite:/tmp/odtworzona.sqlite
# Wymaga potwierdzenia: RESTORE_CONFIRM=yes (ochrona przed pomyłką celu).
set -eu
cd "$(dirname "$0")/.."
if [ -f .env ]; then
  set -a
  # shellcheck disable=SC1091
  . ./.env
  set +a
fi
SOURCE="${1:?podaj klucz S3 albo plik lokalny}"
TARGET="${2:?podaj DATABASE_URL celu}"
if [ "${RESTORE_CONFIRM:-}" != "yes" ]; then
  echo "Odtworzenie nadpisze dane w: $TARGET" >&2
  echo "Jeśli to świadoma decyzja, uruchom z RESTORE_CONFIRM=yes" >&2
  exit 1
fi
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
FILE="$WORK/$(basename "$SOURCE")"
if [ -f "$SOURCE" ]; then
  cp "$SOURCE" "$FILE"
else
  python3 scripts/s3.py get "$SOURCE" "$FILE"
fi
# Weryfikacja sumy kontrolnej, jeśli jest obok.
if [ -f "$SOURCE.sha256" ]; then
  EXPECTED="$(awk '{print $1}' "$SOURCE.sha256")"
  ACTUAL="$(sha256sum "$FILE" | awk '{print $1}')"
  [ "$EXPECTED" = "$ACTUAL" ] || { echo "Suma kontrolna się nie zgadza — przerywam." >&2; exit 1; }
  echo "Suma kontrolna OK"
elif python3 scripts/s3.py get "$SOURCE.sha256" "$FILE.sha256" 2>/dev/null; then
  EXPECTED="$(awk '{print $1}' "$FILE.sha256")"
  ACTUAL="$(sha256sum "$FILE" | awk '{print $1}')"
  [ "$EXPECTED" = "$ACTUAL" ] || { echo "Suma kontrolna się nie zgadza — przerywam." >&2; exit 1; }
  echo "Suma kontrolna OK"
fi
gunzip -c "$FILE" > "$WORK/restore.bin"

case "$TARGET" in
  postgres://*|postgresql://*)
    command -v pg_restore >/dev/null || { echo "brak pg_restore" >&2; exit 1; }
    # --clean --if-exists: odtwarza schemat i dane na istniejącą bazę celu.
    pg_restore --clean --if-exists --no-owner -d "$TARGET" "$WORK/restore.bin"
    echo "OK odtworzono PostgreSQL: $TARGET"
    ;;
  sqlite:*)
    DEST="${TARGET#sqlite:}"
    DEST="${DEST%%\?*}"
    mkdir -p "$(dirname "$DEST")"
    cp "$WORK/restore.bin" "$DEST"
    if command -v sqlite3 >/dev/null; then
      RESULT="$(sqlite3 "$DEST" 'pragma integrity_check;')"
      [ "$RESULT" = "ok" ] || { echo "integrity_check: $RESULT" >&2; exit 1; }
      echo "OK odtworzono SQLite: $DEST (integrity_check ok)"
    else
      echo "OK odtworzono SQLite: $DEST (bez integrity_check — brak sqlite3)"
    fi
    ;;
  *)
    echo "Cel musi zaczynać się od postgres:// albo sqlite:" >&2
    exit 1
    ;;
esac
