#!/bin/sh
# Test odtwarzania backupu na danych tymczasowych (nie rusza produkcji):
# tworzy bazę SQLite z danymi, robi backup skryptem produkcyjnym,
# odtwarza do nowego pliku i sprawdza integralność oraz zawartość.
# Użycie: sh scripts/backup-test.sh
set -eu
cd "$(dirname "$0")/.."
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
command -v sqlite3 >/dev/null || { echo "Test wymaga sqlite3" >&2; exit 1; }

sqlite3 "$WORK/zrodlo.sqlite" \
  "create table users (id integer primary key, login text);
   insert into users values (1, 'test-zawodnik'), (2, 'test-trener');
   create table logs (id integer primary key, kg real);
   insert into logs values (1, 84.0), (2, 98.0);"

DATABASE_URL="sqlite:$WORK/zrodlo.sqlite" \
BACKUP_LOCAL_DIR="$WORK/backups" \
BACKUP_S3_BUCKET="" \
  sh scripts/backup.sh

BACKUP_FILE="$(ls "$WORK"/backups/slavsztanga-*.sqlite.gz | head -n 1)"
[ -n "$BACKUP_FILE" ] || { echo "Brak pliku backupu" >&2; exit 1; }

RESTORE_CONFIRM=yes sh scripts/restore.sh "$BACKUP_FILE" "sqlite:$WORK/odtworzona.sqlite"

USERS="$(sqlite3 "$WORK/odtworzona.sqlite" 'select count(*) from users;')"
TOTAL="$(sqlite3 "$WORK/odtworzona.sqlite" 'select sum(kg) from logs;')"
[ "$USERS" = "2" ] || { echo "Odtworzono złą liczbę użytkowników: $USERS" >&2; exit 1; }
[ "$TOTAL" = "182.0" ] || { echo "Odtworzono złą sumę dwuboju: $TOTAL" >&2; exit 1; }
echo "OK test odtwarzania: użytkownicy=$USERS, dwubój=${TOTAL} kg, integralność sprawdzona"
