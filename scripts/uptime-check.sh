#!/bin/bash
# Zewnętrzny monitoring uptime: sprawdza /health i przy zmianie stanu
# zgłasza alert do platformy (superadmin dostaje powiadomienie).
# Uruchamiaj z INNEGO hosta niż produkcja (cron co 5 min), bo gdy VM
# leży, skrypt na niej też nie zadziała. Równolegle backend sam zgłasza
# długość przerwy po powrocie (heartbeat).
#
# Env: UPTIME_URL (domyślnie https://slav-sztanga.duckdns.org/health)
#      MONITOR_REPORT_URL, MONITOR_TOKEN (jak w .env backendu)
#      UPTIME_STATE_FILE (domyślnie /tmp/slavsztanga-uptime.state)
set -euo pipefail
URL="${UPTIME_URL:-https://slav-sztanga.duckdns.org/health}"
STATE="${UPTIME_STATE_FILE:-/tmp/slavsztanga-uptime.state}"
PREVIOUS="$(cat "$STATE" 2>/dev/null || echo up)"
if curl -fsS -m 15 "$URL" >/dev/null 2>&1; then
  CURRENT=up
else
  CURRENT=down
fi
echo "$CURRENT" > "$STATE"
echo "$(date -u +%FT%TZ) $URL -> $CURRENT (poprzednio $PREVIOUS)"
if [ "$CURRENT" != "$PREVIOUS" ] && [ -n "${MONITOR_REPORT_URL:-}" ] && [ -n "${MONITOR_TOKEN:-}" ]; then
  # Alert "down" nie dotrze do leżącego backendu — dotrze "up" po powrocie,
  # a szczegóły przerwy dopisze heartbeat. Do alertów w czasie awarii
  # podepnij usługę zewnętrzną (np. UptimeRobot) na ten sam /health.
  curl -fsS -m 15 -X POST "$MONITOR_REPORT_URL" \
    -H 'Content-Type: application/json' \
    -H "x-report-token: $MONITOR_TOKEN" \
    -d "{\"status\":\"$CURRENT\",\"detail\":\"Monitoring zewnętrzny: $URL zmienił stan na $CURRENT\"}" \
    >/dev/null || echo "Nie udało się zgłosić alertu do platformy" >&2
fi
[ "$CURRENT" = "up" ]
