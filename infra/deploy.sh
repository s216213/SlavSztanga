#!/bin/bash
# Deploy produkcji + stagingu na tej samej maszynie OCI (bez płatnych
# zasobów): staging to profil "staging" w tym samym compose — osobna
# baza, Redis, backend i web, publiczne tylko przez Caddy pod
# https://staging.slav-sztanga.duckdns.org (bez basic auth — decyzja
# właściciela 2026-12-17; logowanie kontami TEST).
#
# Użycie: bash infra/deploy.sh [SHA]
#   SHA (7-40 znaków hex) albo env DEPLOY_SHA: wdrażany jest dokładnie ten
#   commit, nie bieżący HEAD main. Bez SHA wdraża się bieżący HEAD
#   (tryb ręczny) i skrypt wypisuje ostrzeżenie. Rollback = deploy
#   poprzedniego dobrego SHA z pliku .last-good-sha (patrz docs/OPERACJE.md).
#   SKIP_PRE_DEPLOY_BACKUP=1 pomija backup przed migracją (tylko awaryjnie).
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "Brak pliku .env. Skopiuj .env.example do .env i uzupełnij sekrety na serwerze." >&2
  exit 1
fi

if ! docker info >/dev/null 2>&1; then
  echo "Brak dostępu do Dockera. Dodaj użytkownika do grupy docker i zaloguj się ponownie." >&2
  exit 1
fi

# --- Wdrażany commit: SHA, nie HEAD -------------------------------------
DEPLOY_SHA="${1:-${DEPLOY_SHA:-}}"
if [ -n "$DEPLOY_SHA" ]; then
  case "$DEPLOY_SHA" in
    *[!0-9a-fA-F]*)
      echo "DEPLOY_SHA musi być hex (7-40 znaków): $DEPLOY_SHA" >&2; exit 1 ;;
  esac
  if [ "${#DEPLOY_SHA}" -lt 7 ] || [ "${#DEPLOY_SHA}" -gt 40 ]; then
    echo "DEPLOY_SHA musi mieć 7-40 znaków hex: $DEPLOY_SHA" >&2; exit 1
  fi
  if [ -d .git ]; then
    if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
      echo "Drzewo robocze ma niezatwierdzone zmiany — nie przełączam na $DEPLOY_SHA." >&2
      exit 1
    fi
    git fetch --quiet origin 2>/dev/null || true
    git checkout --quiet --detach "$DEPLOY_SHA" || {
      echo "Nie mogę przełączyć na commit $DEPLOY_SHA (fetch/checkout)." >&2; exit 1; }
  fi
else
  echo "UWAGA: brak SHA — wdrażam bieżący HEAD. Workflow ma podawać SHA z CI." >&2
fi
if [ -d .git ]; then
  DEPLOY_SHA="$(git rev-parse HEAD)"
else
  DEPLOY_SHA="${DEPLOY_SHA:-unknown}"
fi
IMAGE_TAG="$(printf '%s' "$DEPLOY_SHA" | cut -c1-12)"
export IMAGE_TAG
echo "Wdrażam commit: $DEPLOY_SHA (tag obrazów: $IMAGE_TAG)"
PREVIOUS_GOOD_SHA=""
if [ -f .last-good-sha ]; then PREVIOUS_GOOD_SHA="$(cat .last-good-sha)"; fi

env_value() {
  # env_value PLIK KLUCZ — wartość bez cudzysłowów, pusta gdy brak klucza.
  grep "^$2=" "$1" 2>/dev/null | head -n 1 | cut -d= -f2- | tr -d '\r' | sed 's/^"//; s/"$//' || true
}

random_hex() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -hex 24
  else
    head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n'
  fi
}

STAGING_DOMAIN=$(env_value .env STAGING_DOMAIN)
STAGING_DOMAIN=${STAGING_DOMAIN:-staging.slav-sztanga.duckdns.org}

# Sekrety stagingu generowane raz na maszynie, nigdy w repo i nigdy
# współdzielone z produkcją.
if [ ! -f .env.staging ]; then
  echo "Generuję .env.staging z losowymi sekretami stagingu…"
  umask 077
  cat > .env.staging <<EOF
# Staging na tej samej maszynie co produkcja (profil staging w compose).
# Wygenerowane automatycznie przez infra/deploy.sh — nie commitować.
STAGING_POSTGRES_PASSWORD=$(random_hex)
STAGING_BACKEND_PORT=18080
STAGING_WEB_PORT=13000
JWT_SECRET=$(random_hex)
TEMP_PASSWORD_KEY=$(random_hex)
BIND=0.0.0.0:8080
CORS_ORIGINS=https://${STAGING_DOMAIN}
COOKIE_SECURE=true
TRUST_PROXY=true
SUPERADMIN_LOGIN=admin
SUPERADMIN_PASSWORD=$(random_hex)
SUPERADMIN_NAME=Właściciel STAGING
SUPERADMIN_SEX=male
SEED_TEST_PASSWORD=$(random_hex)
FCM_PROJECT_ID=
FCM_CLIENT_EMAIL=
FCM_PRIVATE_KEY=
BACKUP_REPORT_TOKEN=
MONITOR_TOKEN=
EOF
  chmod 600 .env.staging
fi

STAGING_POSTGRES_PASSWORD=$(env_value .env.staging STAGING_POSTGRES_PASSWORD)
if [ -z "$STAGING_POSTGRES_PASSWORD" ]; then
  echo "Brak sekretów stagingu w .env.staging." >&2
  exit 1
fi
export STAGING_DOMAIN STAGING_POSTGRES_PASSWORD

# Domena stagingu w .env (compose/Caddy); stare zmienne basic auth
# sprzątane przy okazji (basic auth wyłączony 2026-12-17).
tmp_env=$(mktemp)
grep -v -E '^(STAGING_DOMAIN|STAGING_BASIC_AUTH_USER|STAGING_BASIC_AUTH_HASH)=' .env > "$tmp_env" || true
printf 'STAGING_DOMAIN=%s\n' "$STAGING_DOMAIN" >> "$tmp_env"
cat "$tmp_env" > .env
rm -f "$tmp_env"
chmod 600 .env

# --- Dysk: build na zapchanym dysku kończy się połowicznym deployem -----
DISK_USED="$(df -P . | awk 'NR==2 {gsub(/%/, "", $5); print $5}')"
echo "Zajętość dysku: ${DISK_USED}%"
if [ "${DISK_USED:-0}" -ge 95 ]; then
  echo "Dysk zajęty w ${DISK_USED}% — sprzątam cache builda i wiszące obrazy…" >&2
  docker builder prune -f --filter until=168h >/dev/null 2>&1 || true
  docker image prune -f >/dev/null 2>&1 || true
  DISK_USED="$(df -P . | awk 'NR==2 {gsub(/%/, "", $5); print $5}')"
  if [ "${DISK_USED:-0}" -ge 95 ]; then
    echo "Dysk nadal zajęty w ${DISK_USED}% — przerywam deploy." >&2; exit 1
  fi
elif [ "${DISK_USED:-0}" -ge 85 ]; then
  echo "UWAGA: dysk zajęty w ${DISK_USED}% (rotacja: docs/OPERACJE.md)." >&2
fi

# --- Backup przed migracją ----------------------------------------------
# Migracje odpala backend przy starcie, więc kopia musi powstać PRZED
# przebudową/uruchomieniem nowej wersji. Pierwszy deploy (brak kontenera
# db) pomija backup. Błąd backupu przerywa deploy.
DB_RUNNING="$(docker compose -f infra/docker-compose.yml --env-file .env \
  ps --status running -q db 2>/dev/null || true)"
if [ -n "$DB_RUNNING" ]; then
  if [ "${SKIP_PRE_DEPLOY_BACKUP:-}" = "1" ]; then
    echo "UWAGA: SKIP_PRE_DEPLOY_BACKUP=1 — deploy BEZ backupu przed migracją." >&2
  else
    echo "Backup przed migracją (scripts/backup.sh)…"
    bash scripts/backup.sh || {
      echo "Backup przed migracją nie wyszedł — przerywam deploy." >&2; exit 1; }
  fi
  # Tagi rollbacku: bieżące obrazy zachowane pod poprzednim dobrym SHA.
  if [ -n "$PREVIOUS_GOOD_SHA" ]; then
    PREV_TAG="$(printf '%s' "$PREVIOUS_GOOD_SHA" | cut -c1-12)"
    docker tag "slavsztanga-backend:latest" "slavsztanga-backend:$PREV_TAG" 2>/dev/null || true
    docker tag "slavsztanga-web:latest" "slavsztanga-web:$PREV_TAG" 2>/dev/null || true
  fi
else
  echo "Kontener db nie działa (pierwszy deploy?) — pomijam backup przed migracją."
fi

# Obrazy budowane raz (tylko usługi produkcyjne), potem up bez builda:
# staging używa tych samych obrazów. `up --build` z profilem staging
# budował backend i staging-backend równolegle pod ten sam tag i eksport
# obrazów ścigał się ("image ... already exists", Deploy #198).
export DOCKER_BUILDKIT=1 COMPOSE_DOCKER_CLI_BUILD=1
docker compose -f infra/docker-compose.yml --env-file .env build backend web
docker compose -f infra/docker-compose.yml --env-file .env --profile staging \
  up -d --no-build --remove-orphans

# Tag latest obok tagu SHA (rollback i diagnostyka: docker images slavsztanga-*)
docker tag "slavsztanga-backend:$IMAGE_TAG" "slavsztanga-backend:latest" 2>/dev/null || true
docker tag "slavsztanga-web:$IMAGE_TAG" "slavsztanga-web:latest" 2>/dev/null || true

domain=$(env_value .env DOMAIN)
domain=${domain:-localhost}

echo "Czekam na https://${domain}/health"
if ! curl -fsS --retry 24 --retry-delay 5 --retry-all-errors \
  --resolve "${domain}:443:127.0.0.1" \
  "https://${domain}/health"; then
  echo "HTTPS nie odpowiedział, sprawdzam http://127.0.0.1/health" >&2
  curl -fsS --retry 5 --retry-delay 3 --retry-all-errors \
    -H "Host: ${domain}" \
    "http://127.0.0.1/health"
fi
echo

echo "Czekam na staging https://${STAGING_DOMAIN}/health"
curl -fsS --retry 24 --retry-delay 5 --retry-all-errors \
  --resolve "${STAGING_DOMAIN}:443:127.0.0.1" \
  "https://${STAGING_DOMAIN}/health"
echo
# Health produkcji i stagingu przeszedł: zapamiętaj dobry commit.
printf '%s\n' "$DEPLOY_SHA" > .deployed-sha
printf '%s\n' "$DEPLOY_SHA" > .last-good-sha
echo "Wdrożono $DEPLOY_SHA. Poprzedni dobry: ${PREVIOUS_GOOD_SHA:-brak}"
echo "Rollback: bash infra/deploy.sh ${PREVIOUS_GOOD_SHA:-<poprzednie-SHA>} (docs/OPERACJE.md)"
# Rotacja: wiszące obrazy i cache builda starszy niż 14 dni.
# Obrazy otagowane SHA (rollback) zostają.
docker image prune -f >/dev/null 2>&1 || true
docker builder prune -f --filter until=336h >/dev/null 2>&1 || true
echo "Staging działa: https://${STAGING_DOMAIN} (bez basic auth,"
echo "hasła kont TEST: .env.staging na tej maszynie)."
