#!/bin/sh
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

docker compose -f infra/docker-compose.yml --env-file .env up -d --build --remove-orphans

domain=$(grep '^DOMAIN=' .env | head -n 1 | cut -d= -f2- | tr -d '\r"'"'"' ')
if [ -z "$domain" ]; then
  domain=localhost
fi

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
