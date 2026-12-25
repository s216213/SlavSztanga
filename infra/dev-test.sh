#!/bin/sh
set -eu
cd "$(dirname "$0")"
docker compose --profile dev-test up -d --build dev-test-db dev-test-redis dev-test-backend dev-test-web caddy
docker compose --profile dev-test ps
