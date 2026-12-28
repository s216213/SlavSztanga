# Wdrożenie na Oracle Cloud

Cel: jedna maszyna Ampere A1 (2 OCPU, 12 GB RAM, 200 GB dysku), Ubuntu, Docker Compose, Caddy i HTTPS. Z internetu otwarte są tylko porty 22, 80 i 443.

## 1. Sieć w OCI

1. Utwórz VCN z podsiecią publiczną.
2. W liście bezpieczeństwa ingress zostaw TCP 22, 80 i 443 ze źródła `0.0.0.0/0`.
3. Nie dodawaj 5432 ani 6379.
4. Utwórz instancję VM.Standard.A1.Flex, obraz Ubuntu 24.04 aarch64, klucz SSH.

## 2. Maszyna

```bash
sudo apt update && sudo apt install -y docker.io docker-compose-v2 git curl
sudo usermod -aG docker "$USER"
sudo ufw allow 22/tcp
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
```

Wyloguj się i wejdź ponownie, żeby grupa `docker` zadziałała.

## 3. Aplikacja

Pierwszy workflow Deploy sam klonuje repozytorium do `$HOME/slavsztanga`, gdy tego katalogu nie ma. `.env` i tak trzeba założyć ręcznie, zanim kontenery wystartują. Ręczny klon wygląda tak:

```bash
git clone <adres-repozytorium> slavsztanga
cd slavsztanga
cp .env.example .env
```

W `.env` ustaw:

- `POSTGRES_PASSWORD` i to samo hasło w `DATABASE_URL` (`@db:5432`)
- `JWT_SECRET` o długości co najmniej 32 znaków
- `SUPERADMIN_PASSWORD` (litera i cyfra, min. 10 znaków)
- `DOMAIN=slav-sztanga.duckdns.org`
- `CORS_ORIGINS=https://slav-sztanga.duckdns.org`
- `COOKIE_SECURE=true`
- `TRUST_PROXY=true`
- `REDIS_URL=redis://redis:6379`

`NEXT_PUBLIC_API_URL` zostaw puste. Przeglądarka woła API pod tą samą domeną.

```bash
docker compose -f infra/docker-compose.yml --env-file .env up -d --build
```

W DuckDNS subdomena to `slav-sztanga`, a adres IPv4 to publiczny adres VM. Caddy serwuje `slav-sztanga.duckdns.org` i sam bierze certyfikat Let's Encrypt, gdy port 80 jest osiągalny z internetu.

Po zmianie `.env` na serwerze:

```bash
docker compose -f infra/docker-compose.yml --env-file .env up -d
```

## 4. Kopia bazy, cron i rollback

Jedyna procedura: [OPERACJE.md](OPERACJE.md) — backup
(`bash scripts/backup.sh` z walidacją dumpu), cron na VM
z healthcheckiem, deploy po SHA, rollback i rotacja logów/cache.
Nie zakładaj osobnego `/etc/cron.daily` z własnym `pg_dump`.

## 5. Wdrożenie z GitHuba

Po pierwszym przygotowaniu VM kolejne wersje wdraża workflow `Deploy`. Uruchamia się sam, gdy workflow `CI` na gałęzi `main` zakończy się sukcesem. To samo wdrożenie można odpalić ręcznie: Actions → Deploy → Run workflow.

**Backend kompiluje się na OCI**. CI na Actions sprawdza zgodność wersji, `cargo fmt`, `cargo clippy --all-targets -- -D warnings` i pełne `cargo test` (w tym `api_flow`, `club_permissions`, `offline_sync` i `e2e_flow`). `docker compose … --build` w `infra/deploy.sh` buduje obraz Rusta na VM. Workflow `Backend check` powtarza clippy i testy w nocy albo ręcznie. Deploy startuje tylko po zielonym CI na `main`.

Na maszynie, gdy brakuje katalogu, workflow klonuje repozytorium. Właściwy deploy ma iść po SHA commita z zielonego CI, nie po bieżącym HEAD `main`: `bash infra/deploy.sh <SHA>` (backup przed migracją, tagi obrazów po SHA, sprawdzenie `/health`). Fragment workflow do wklejenia: [WORKFLOW-DO-WKLEJENIA.md](WORKFLOW-DO-WKLEJENIA.md). Plik `.env` jest tylko na serwerze i nie jest nadpisywany. Bez niego wdrożenie kończy się błędem zanim wstanie Docker.

W repozytorium GitHub ustaw sekrety (Settings → Secrets and variables → Actions):

| Sekret | Wartość |
| --- | --- |
| `DEPLOY_HOST` | publiczny adres VM |
| `DEPLOY_USER` | użytkownik SSH, na przykład `ubuntu` |
| `DEPLOY_SSH_KEY` | prywatny klucz SSH, cały plik razem z liniami BEGIN i END |
| `DEPLOY_PATH` | opcjonalnie katalog klonu; domyślnie `$HOME/slavsztanga` |
| `DEPLOY_PORT` | opcjonalnie port SSH; domyślnie 22 |

`git fetch` na VM musi przejść bez pytania o hasło. Repozytorium publiczne wystarcza. Przy prywatnym zapisz na maszynie klucz deploy albo inny dostęp tylko do odczytu.

Ręczne wdrożenie z katalogu na serwerze, gdy Actions nie jest jeszcze podpięty:

```bash
git fetch origin
bash infra/deploy.sh <SHA-z-zielonego-CI>
```

Migracje wykonują się przy starcie backendu, dlatego deploy robi
backup bazy przed przebudową (patrz [OPERACJE.md](OPERACJE.md)).

## 6. Android

Pakiet Androida to `pl.cksslavia.slavsztanga`. Plik `google-services.json` nie wchodzi do gita. Wklej go jako sekret Actions `GOOGLE_SERVICES_JSON` — CI i Release budują wariant `fcm` i bez tego sekretu padają.

Na VM w `.env` ustaw `FCM_PROJECT_ID`, `FCM_CLIENT_EMAIL` i `FCM_PRIVATE_KEY` z klucza konta serwisowego Firebase (Firebase Admin). W haśle klucza zostaw znaki `\n` zamiast prawdziwych końców linii.

Wersja platformy i wbudowany updater APK: [VERSIONING.md](VERSIONING.md). Release wymaga sekretów keystore (`ANDROID_KEYSTORE_*`), inaczej aktualizacje w aplikacji będą odrzucane przez Androida jako konflikt podpisu.
