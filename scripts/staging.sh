#!/bin/sh
# Obsługa stagingu (osobna baza i dane TEST, porty tylko na localhost).
#   sh scripts/staging.sh up      # build + start + health
#   sh scripts/staging.sh down    # stop (dane zostają)
#   sh scripts/staging.sh reset   # stop + kasowanie bazy stagingu (świeże TEST)
#   sh scripts/staging.sh logs    # logi backendu
set -eu
cd "$(dirname "$0")/.."
COMPOSE="docker compose -f infra/docker-compose.staging.yml --env-file .env.staging"
case "${1:-up}" in
  up)
    if [ ! -f .env.staging ]; then
      echo "Brak .env.staging — skopiuj .env.staging.example i uzupełnij." >&2
      exit 1
    fi
    $COMPOSE up -d --build --remove-orphans
    PORT="$(grep '^STAGING_BACKEND_PORT=' .env.staging | cut -d= -f2- || true)"
    PORT="${PORT:-18080}"
    echo "Czekam na http://127.0.0.1:$PORT/health"
    curl -fsS --retry 24 --retry-delay 5 --retry-all-errors "http://127.0.0.1:$PORT/health"
    echo
    WEB_PORT="$(grep '^STAGING_WEB_PORT=' .env.staging | cut -d= -f2- || true)"
    echo "Staging działa. Web: http://localhost:${WEB_PORT:-13000} (przez tunel SSH, jeśli zdalnie)."
    echo "Konta TEST: test-trener / test-zawodnik (hasło SEED_TEST_PASSWORD z .env.staging)."
    ;;
  down) $COMPOSE down ;;
  reset)
    echo "Kasuję bazę stagingu (tylko staging, produkcja nietknięta)…"
    $COMPOSE down -v
    sh scripts/staging.sh up
    ;;
  logs) $COMPOSE logs -f backend ;;
  *) echo "Użycie: sh scripts/staging.sh [up|down|reset|logs]" >&2; exit 1 ;;
esac
