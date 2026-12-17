# Platforma: Web Push/PWA, backup, uptime, crash reporting

## Web Push + PWA (pozycja 11)

Web jest instalowalną PWA: manifest (`frontend-web/app/manifest.ts`),
service worker (`frontend-web/public/sw.js`) z powłoką offline
(`/offline.html`, API nigdy nie jest cache'owane) i handlerem push.
Subskrypcje są **per konto** (`web_push_subscriptions`), wysyłka idzie
obok FCM z tego samego `notify::deliver` — personalnie, z deep linkiem.
Ładunek jest szyfrowany (RFC 8291 aes128gcm), autoryzacja VAPID (RFC 8292).
Użytkownik włącza powiadomienia w zakładce **Powiadomienia**
(karta „Powiadomienia w przeglądarce”); wylogowanie usuwa subskrypcję
tej przeglądarki z konta.

### Włączenie na produkcji (właściciel, jednorazowo)

```bash
node scripts/generate-vapid.mjs mailto:twoj@email
# wklej trzy linie VAPID_* do .env na VM OCI, potem:
docker compose -f infra/docker-compose.yml --env-file .env up -d backend
curl -s https://slav-sztanga.duckdns.org/health   # web_push_configured: true
```

Kluczy nie commitujemy. Zmiana kluczy unieważnia istniejące subskrypcje
(użytkownicy włączają powiadomienia jeszcze raz). Test: Dev tools →
„Test powiadomienia” → aplikacja „Tylko przeglądarka (Web Push)”.

## Backup poza OCI (pozycja 13)

`scripts/backup.sh` robi dump bazy (PostgreSQL przez kontener `db`,
SQLite przez `.backup`), sumę SHA-256, wysyła do storage
S3-compatible (`scripts/s3.py`, SigV4, tylko stdlib — AWS S3,
Cloudflare R2, Backblaze B2, MinIO, Oracle Object Storage w trybie S3),
czyści obiekty starsze niż `BACKUP_RETENTION_DAYS` (domyślnie 30)
i raportuje wynik do platformy (`POST /api/v1/system/backup-report`,
nagłówek `x-report-token`). Panel: Dev tools → Platforma.
Gdy raportowanie jest włączone, a ostatni udany backup ma ponad 26 h,
superadmin dostaje alert w platformie (maks. raz na dobę).

Konfiguracja (env na VM, sekrety tylko tam):

```bash
BACKUP_S3_ENDPOINT=https://<konto>.r2.cloudflarestorage.com
BACKUP_S3_BUCKET=slavsztanga-backup
BACKUP_S3_REGION=auto
BACKUP_S3_ACCESS_KEY=...
BACKUP_S3_SECRET_KEY=...
BACKUP_RETENTION_DAYS=30
BACKUP_REPORT_URL=https://slav-sztanga.duckdns.org/api/v1/system/backup-report
BACKUP_REPORT_TOKEN=<ten sam co w .env backendu>
```

Cron na VM: `17 3 * * * cd ~/slavsztanga && sh scripts/backup.sh >> backups/backup.log 2>&1`

Odtwarzanie: `scripts/restore.sh <klucz|plik> <DATABASE_URL-celu>`
z `RESTORE_CONFIRM=yes`, weryfikuje sumę kontrolną. Test odtwarzania
bez produkcji: `sh scripts/backup-test.sh` (SQLite: backup → restore →
integrity_check + zawartość). Dla PostgreSQL testuj restore na osobnej
bazie, np. `slavsztanga_restore_test`, nigdy od razu na produkcji.

## Monitoring uptime (pozycja 13)

- Backend zapisuje heartbeat co 30 s; po przerwie dłuższej niż 10 min
  superadmin dostaje w platformie alert z długością przerwy, a wpis
  ląduje w logach (Dev tools → Platforma → Logi backendu).
- Zewnętrzny monitoring: `scripts/uptime-check.sh` z innego hosta
  (cron co 5 min) albo usługa typu UptimeRobot na `GET /health`.
  Zmiana stanu zgłaszana jest na `POST /api/v1/system/uptime-alert`
  z `MONITOR_TOKEN`. Uwaga: alert „down” nie dotrze do leżącego
  backendu — od tego jest usługa zewnętrzna; platforma zgłasza powrót
  i długość przerwy.

## Crash reporting i logi (pozycja 17)

Aplikacje Android zapisują crash do pliku i wysyłają przy następnym
starcie (`POST /api/v1/crash-reports`, bez logowania, z limitami
i deduplikacją po odcisku); web zgłasza błędy JS na bieżąco.
Lista, stack trace i oznaczanie jako rozwiązany: Dev tools →
„Błędy aplikacji”. Logi backendu (starty, błędy API 5xx, backupy,
alerty uptime, crashe; retencja 30 dni): Dev tools → „Logi backendu”.

## Kompatybilność API (pozycja 15)

Osobne `versionCode` per aplikacja w `VERSION.toml`, `/health` zwraca
`min_client` i `latest_client`. Aplikacja starsza niż `min_*` pokazuje
ekran wymaganej aktualizacji z przyciskiem „Sprawdź aktualizację”
(istniejący updater, bez zmian w podpisywaniu).
