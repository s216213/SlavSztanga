#!/bin/sh
# Staging na maszynie produkcyjnej (ten sam compose, profil staging).
#   sh scripts/staging-vm.sh status   # kontenery stagingu
#   sh scripts/staging-vm.sh logs     # logi backendu stagingu
#   sh scripts/staging-vm.sh reset    # świeża baza stagingu + konta TEST
# Reset dotyka WYŁĄCZNIE usług staging-* i wolumenu staging_pgdata —
# produkcja (db/backend/web/caddy) działa dalej.
set -eu
cd "$(dirname "$0")/.."

if [ ! -f .env ] || [ ! -f .env.staging ]; then
  echo "Brak .env albo .env.staging — najpierw uruchom bash infra/deploy.sh." >&2
  exit 1
fi

STAGING_POSTGRES_PASSWORD=$(grep '^STAGING_POSTGRES_PASSWORD=' .env.staging | head -n 1 | cut -d= -f2- | tr -d '\r')
export STAGING_POSTGRES_PASSWORD
COMPOSE="docker compose -f infra/docker-compose.yml --env-file .env --profile staging"

case "${1:-status}" in
  status)
    $COMPOSE ps staging-db staging-redis staging-backend staging-web
    ;;
  logs)
    $COMPOSE logs -f staging-backend
    ;;
  reset)
    echo "Kasuję bazę stagingu (tylko staging, produkcja nietknięta)…"
    $COMPOSE stop staging-web staging-backend staging-redis staging-db
    $COMPOSE rm -f staging-web staging-backend staging-redis staging-db
    project=$(basename "$(pwd)" | tr '[:upper:]' '[:lower:]' | sed 's/[^a-z0-9_-]/-/g')
    docker volume rm "${project}_staging_pgdata" 2>/dev/null || \
      docker volume ls -q --filter 'name=staging_pgdata' | xargs -r docker volume rm
    $COMPOSE up -d staging-db staging-redis staging-backend staging-web
    echo "Staging zresetowany: świeża baza i konta TEST (hasła w .env.staging)."
    ;;
  *)
    echo "Użycie: sh scripts/staging-vm.sh [status|logs|reset]" >&2
    exit 1
    ;;
esac
