#!/bin/sh
# Deploy produkcji + stagingu na tej samej maszynie OCI (bez płatnych
# zasobów): staging to profil "staging" w tym samym compose — osobna
# baza, Redis, backend i web, publiczne tylko przez Caddy pod
# https://staging.slav-sztanga.duckdns.org za basic auth.
set -eu
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "Brak pliku .env. Skopiuj .env.example do .env i uzupełnij sekrety na serwerze." >&2
  exit 1
fi

if ! docker info >/dev/null 2>&1; then
  echo "Brak dostępu do Dockera. Dodaj użytkownika do grupy docker i zaloguj się ponownie." >&2
  exit 1
fi

env_value() {
  # env_value PLIK KLUCZ — wartość bez cudzysłowów, pusta gdy brak klucza.
  grep "^$2=" "$1" 2>/dev/null | head -n 1 | cut -d= -f2- | tr -d '\r' | sed 's/^"//; s/"$//'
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
STAGING_BASIC_AUTH_USER=$(env_value .env STAGING_BASIC_AUTH_USER)
STAGING_BASIC_AUTH_USER=${STAGING_BASIC_AUTH_USER:-staging}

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
STAGING_BASIC_AUTH_PASSWORD=$(random_hex)
FCM_PROJECT_ID=
FCM_CLIENT_EMAIL=
FCM_PRIVATE_KEY=
BACKUP_REPORT_TOKEN=
MONITOR_TOKEN=
EOF
  chmod 600 .env.staging
fi

if [ -z "$(env_value .env.staging STAGING_BASIC_AUTH_PASSWORD)" ]; then
  umask 077
  printf 'STAGING_BASIC_AUTH_PASSWORD=%s\n' "$(random_hex)" >> .env.staging
fi

STAGING_POSTGRES_PASSWORD=$(env_value .env.staging STAGING_POSTGRES_PASSWORD)
STAGING_BASIC_AUTH_PASSWORD=$(env_value .env.staging STAGING_BASIC_AUTH_PASSWORD)
if [ -z "$STAGING_POSTGRES_PASSWORD" ] || [ -z "$STAGING_BASIC_AUTH_PASSWORD" ]; then
  echo "Brak sekretów stagingu w .env.staging." >&2
  exit 1
fi
export STAGING_DOMAIN STAGING_BASIC_AUTH_USER STAGING_POSTGRES_PASSWORD

# Hash basic auth do Caddy liczony przy każdym deployu z hasła w
# .env.staging; w .env zapisywany z podwojonymi $ (interpolacja compose).
STAGING_BASIC_AUTH_HASH=$(docker run --rm caddy:2 caddy hash-password --plaintext "$STAGING_BASIC_AUTH_PASSWORD")
escaped_hash=$(printf '%s' "$STAGING_BASIC_AUTH_HASH" | sed 's/\$/$$/g')
tmp_env=$(mktemp)
grep -v -E '^(STAGING_DOMAIN|STAGING_BASIC_AUTH_USER|STAGING_BASIC_AUTH_HASH)=' .env > "$tmp_env" || true
{
  printf 'STAGING_DOMAIN=%s\n' "$STAGING_DOMAIN"
  printf 'STAGING_BASIC_AUTH_USER=%s\n' "$STAGING_BASIC_AUTH_USER"
  printf 'STAGING_BASIC_AUTH_HASH=%s\n' "$escaped_hash"
} >> "$tmp_env"
cat "$tmp_env" > .env
rm -f "$tmp_env"
chmod 600 .env

docker compose -f infra/docker-compose.yml --env-file .env --profile staging \
  up -d --build --remove-orphans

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

echo "Czekam na staging https://${STAGING_DOMAIN}/health (basic auth)"
curl -fsS --retry 24 --retry-delay 5 --retry-all-errors \
  -u "${STAGING_BASIC_AUTH_USER}:${STAGING_BASIC_AUTH_PASSWORD}" \
  --resolve "${STAGING_DOMAIN}:443:127.0.0.1" \
  "https://${STAGING_DOMAIN}/health"
echo
echo "Staging działa: https://${STAGING_DOMAIN} (login basic auth: ${STAGING_BASIC_AUTH_USER},"
echo "hasła stagingu i kont TEST: .env.staging na tej maszynie)."
