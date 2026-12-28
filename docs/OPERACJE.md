# Operacje VM: backup, cron, deploy po SHA, rollback, rotacja

Jedyna obowiązująca procedura operacyjna produkcji (stan 1.9.49).
Inne dokumenty tylko odsyłają tutaj — nie utrzymuj drugiej kopii
procedury backupu ani crona.

## Backup (jedyna procedura)

`bash scripts/backup.sh` — dump PostgreSQL z kontenera `db`
(`pg_dump -Fc`, `pipefail`: błąd `pg_dump` nie ginie za sukcesem gzip),
walidacja `gzip -t` oraz `pg_restore --list` w kontenerze, zapis do
pliku tymczasowego i atomowy rename dopiero po walidacji, suma
SHA-256 obok pliku, retencja `BACKUP_RETENTION_DAYS` (domyślnie 30),
raport do platformy (`POST /api/v1/system/backup-report`).
Kopia leży tylko na VM (`backups/`, gitignored) — nie chroni przed
utratą maszyny; kopia poza VM jest świadomie poza zakresem.

Odtwarzanie: `bash scripts/restore.sh <plik> <DATABASE_URL-celu>`
z `RESTORE_CONFIRM=yes`; skrypt sprawdza sumę, `gzip -t`
i `pg_restore --list` przed odtworzeniem. Najpierw zawsze test na
osobnej bazie (`bash scripts/backup-test.sh` dla SQLite; dla
PostgreSQL osobna baza, np. `slavsztanga_restore_test`), nigdy od
razu na produkcji.

## Cron na VM + healthcheck

Zainstaluj raz na VM (`crontab -e`, użytkownik właściciel klonu):

```cron
# Backup codziennie 03:17 (bash — wymagany pipefail)
17 3 * * * cd ~/slavsztanga && bash scripts/backup.sh >> backups/backup.log 2>&1
# Healthcheck co 5 minut: /health + alert przy zmianie stanu
*/5 * * * * cd ~/slavsztanga && bash scripts/uptime-check.sh >> backups/uptime.log 2>&1
# Rotacja logów skryptów co tydzień (zostają 4 tygodnie)
23 4 * * 0 cd ~/slavsztanga && for f in backups/backup.log backups/uptime.log; do [ -f "$f" ] && mv "$f" "$f.$(date +\%F)"; done; find backups -name '*.log.*' -mtime +28 -delete
# Dysk co tydzień: raport zajętości do logu
31 4 * * 0 df -h / >> ~/slavsztanga/backups/dysk.log 2>&1
```

Uwagi:

- `uptime-check.sh` na tej samej VM wykryje padnięty backend/Caddy,
  ale nie padniętą VM. Do alertu o samej VM podepnij usługę
  zewnętrzną (np. UptimeRobot) na `GET /health`; platforma po
  powrocie sama zgłasza długość przerwy (heartbeat).
- Świeżość backupu pilnuje platforma: ostatni udany backup starszy
  niż 26 h = alert superadmina (maks. raz na dobę), o ile
  raportowanie jest włączone (`BACKUP_REPORT_URL`/`BACKUP_REPORT_TOKEN`).
- Po instalacji crona sprawdź ręcznie: `bash scripts/backup.sh`
  i `bash scripts/uptime-check.sh` muszą kończyć się kodem 0.

## Deploy po SHA (nie HEAD)

Workflow Deploy ma wdrażać dokładnie commit, który przeszedł CI
(`github.event.workflow_run.head_sha`), a nie bieżący HEAD `main`
w momencie wejścia na VM. Fragment workflow do wklejenia:
[WORKFLOW-DO-WKLEJENIA.md](WORKFLOW-DO-WKLEJENIA.md).

`bash infra/deploy.sh <SHA>`:

1. waliduje SHA (7–40 hex), przy czystym drzewie robi fetch
   i `git checkout --detach <SHA>` (`.env`/`.env.staging` zostają),
2. sprawdza zajętość dysku (≥95% sprząta cache/wiszące obrazy,
   potem przerywa, jeśli nadal ciasno; ≥85% ostrzega),
3. robi **backup przed migracją**, gdy kontener `db` działa —
   migracje odpala backend przy starcie, więc kopia musi być przed
   przebudową; błąd backupu przerywa deploy
   (`SKIP_PRE_DEPLOY_BACKUP=1` tylko awaryjnie, świadomie),
4. taguje bieżące obrazy poprzednim dobrym SHA i buduje nowe obrazy
   z tagiem `slavsztanga-backend:<12-znakowy-SHA>` /
   `slavsztanga-web:<12-znakowy-SHA>` (+ `latest`),
5. po zielonym `/health` produkcji i stagingu zapisuje SHA do
   `.deployed-sha` i `.last-good-sha` (gitignored) oraz sprząta
   wiszące obrazy i cache builda starszy niż 14 dni.

Bez argumentu SHA skrypt wdraża bieżący HEAD i ostrzega — to tryb
ręczny, nie ścieżka workflow.

## Rollback

1. Sprawdź poprzedni dobry commit: `cat .last-good-sha`
   (przed deployem skrypt wypisuje go też w logu) albo tagi obrazów:
   `docker images 'slavsztanga-*'`.
2. Wdróż go tą samą drogą: `bash infra/deploy.sh <poprzednie-SHA>`.
   Backup przed migracją wykona się i przy rollbacku.
3. **Migracje są jednokierunkowe.** Rollback kodu nie cofa schematu
   bazy. Jeśli nowa wersja zmieniła schemat niezgodnie wstecz,
   przywróć bazę z backupu sprzed deployu
   (`bash scripts/restore.sh …`, najpierw test na osobnej bazie)
   i dopiero potem wdróż stary SHA. Dane zapisane po backupie
   przepadną — to decyzja właściciela, nie automat.
4. Po rollbacku zweryfikuj `https://slav-sztanga.duckdns.org/health`
   (wersja i `min_client`) oraz logowanie w webie.

## Rotacja logów, cache i dysku

- Logi kontenerów: `json-file`, maks. 3 × 10 MB na usługę
  (`x-logging` w `infra/docker-compose*.yml`).
- Logi crona (`backups/*.log`): tygodniowa rotacja z crona wyżej,
  usuwanie po 28 dniach.
- Obrazy: tagi SHA zostają do rollbacku; wiszące obrazy i cache
  builda >14 dni sprząta `infra/deploy.sh` po udanym deployu.
  Ręcznie: `docker image prune -f`,
  `docker builder prune -f --filter until=336h`.
  Nie kasuj obrazów otagowanych SHA, dopóki rollback jest możliwy.
- Backupy: retencja 30 dni w `scripts/backup.sh`.
- Dysk VM ma 200 GB; przy ≥85% sprawdź `docker system df`,
  `du -sh backups` i logi, zanim deploy stanie na 95%.

## Sekrety: `.env` i `.env.deploy`

- Szablonem jest wyłącznie `.env.example` w repo. Na VM:
  `cp .env.example .env` i uzupełnij prawdziwe wartości tylko tam.
- `.env` i `.env.deploy` są w `.gitignore`; nie commituj ich, nie
  wysyłaj, nie wklejaj do czatu ani issue.
- Jeśli `.env.deploy` zawierał prawdziwe sekrety produkcyjne
  i kiedykolwiek trafił do gita lub poza VM, sama poprawka
  `.gitignore` nie wystarczy: potrzebne jest usunięcie pliku
  z indeksu/historii oraz **rotacja sekretów** (hasło PostgreSQL,
  `JWT_SECRET`, hasło superadmina, tokeny raportów, klucz FCM).
  Czy rotacja jest konieczna i kiedy — **decyzja Jakuba**; ten
  dokument jej nie wykonuje ani nie zakłada treści pliku.
