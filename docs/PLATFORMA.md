# Platforma: powiadomienia, backup, uptime, crash reporting

## Powiadomienia

Każde powiadomienie ląduje w skrzynce konta; web dostaje je na żywo
przez WebSocket, a aplikacje Android dodatkowo pushem FCM
(z `notify::deliver`, personalnie, z deep linkiem). Web Push
w przeglądarce został usunięty decyzją właściciela (migracja
`013_remove_web_push.sql` kasuje tabelę subskrypcji) — w webie
powiadomienia widać po otwarciu strony i na żywo przy otwartej karcie.
Test pusha: Dev tools → „Test powiadomienia” → tylko aplikacje Android
(zawodnik / trener).

## Backup lokalny (pozycja 13)

`scripts/backup.sh` robi dump bazy (PostgreSQL przez kontener `db`,
SQLite przez `.backup`), sumę SHA-256, zapisuje kopię lokalnie
w `BACKUP_LOCAL_DIR` (domyślnie `./backups`), czyści kopie starsze niż
`BACKUP_RETENTION_DAYS` (domyślnie 30) i raportuje wynik do platformy
(`POST /api/v1/system/backup-report`, nagłówek `x-report-token`,
destination `local`). Panel: Dev tools → Platforma.
Gdy raportowanie jest włączone, a ostatni udany backup ma ponad 26 h,
superadmin dostaje alert w platformie (maks. raz na dobę).
Uwaga: kopia jest tylko na tej maszynie — nie chroni przed utratą VM.

Konfiguracja (env na VM, sekrety tylko tam):

```bash
BACKUP_LOCAL_DIR=backups
BACKUP_RETENTION_DAYS=30
BACKUP_REPORT_URL=https://slav-sztanga.duckdns.org/api/v1/system/backup-report
BACKUP_REPORT_TOKEN=...
```

Cron na VM: `17 3 * * * cd ~/slavsztanga && sh scripts/backup.sh >> backups/backup.log 2>&1`

Odtwarzanie: `scripts/restore.sh <plik-lokalny> <DATABASE_URL-celu>`
z `RESTORE_CONFIRM=yes`, weryfikuje sumę kontrolną z pliku `.sha256`
obok backupu. Test odtwarzania bez produkcji:
`sh scripts/backup-test.sh` (SQLite: backup → restore →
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
`min_client` i `latest_client`. Przy starcie aplikacja sama to sprawdza:
starsza niż `min_*` pokazuje wymagane okienko, a nowszy `latest_client`
okienko z akcjami „Zaktualizuj” i „Później” (wariant GitHub — istniejący
updater APK). Wariant Play otwiera kartę aplikacji w Google Play.
