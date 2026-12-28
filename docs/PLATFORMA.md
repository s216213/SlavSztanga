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

## Backup lokalny

Jedyna procedura backupu, crona na VM, deployu po SHA, rollbacku
i rotacji: [OPERACJE.md](OPERACJE.md). W skrócie: `bash
scripts/backup.sh` (walidacja `gzip -t` + `pg_restore --list`,
retencja 30 dni, raport do platformy, alert superadmina przy
backupie starszym niż 26 h), kopia tylko na VM.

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
