# Fragmenty workflow do wklejenia ręcznie

Integracja nie edytuje `.github/workflows/`, więc poniższe fragmenty
wkleja właściciel repo raz, ręcznie. Po wklejeniu i zielonym CI usuń
odpowiednią sekcję z tego pliku (nie trzymaj wykonanych instrukcji).

Już wykonane i usunięte z dokumentacji: changelog w GitHub Release
(`--notes-file`), pliki AAB w release, `platforms;android-36`,
job `e2e` w CI, przycinanie notatek Play do 499 znaków.

## 1. Deploy po SHA z CI (nie HEAD main)

W `.github/workflows/deploy.yml` przekaż SHA commita, który przeszedł
CI, i przestań robić `git pull` do bieżącego HEAD. W kroku SSH dodaj
do `env:` i `envs:` zmienną `DEPLOY_SHA`, a końcówkę skryptu zamień na:

```yaml
        env:
          DEPLOY_SHA: ${{ github.event_name == 'workflow_run' && github.event.workflow_run.head_sha || github.sha }}
        with:
          envs: DEPLOY_PATH,DEPLOY_REPO,GH_TOKEN,DEPLOY_SHA
          script: |
            # …klonowanie jak dotąd, potem zamiast checkout/pull:
            cd "$DEPLOY_PATH"
            git_auth fetch origin
            bash infra/deploy.sh "$DEPLOY_SHA"
```

`infra/deploy.sh` sam przełącza drzewo na podany SHA (czyste drzewo,
detached HEAD), robi backup przed migracją i taguje obrazy SHA.
Ręczny `workflow_dispatch` wdraża `github.sha` gałęzi, z której go
odpalono.

## 2. paths-ignore: zmiany tylko w docs nie budują platformy

W `.github/workflows/ci.yml` (i ewentualnie `release.yml`, jeśli ma
osobny trigger push) dodaj do triggera `push`:

```yaml
on:
  push:
    paths-ignore:
      - "docs/**"
      - "**/*.md"
      - ".gitignore"
  pull_request:
```

Uwaga: jeśli CI jest wymaganym status checkiem dla merge, PR tylko
z dokumentacją nie dostanie checka i merge może utknąć — wtedy
zostaw `paths-ignore` tylko na `push`, nie na `pull_request`.
Deploy i Release czekają na CI, więc push dokumentacyjny nie
wdroży niczego na VM — to zamierzone.

## 3. Build obrazów Docker w CI (weryfikacja Dockerfile'i)

Dziś Dockerfile'e backendu i weba budują się dopiero na VM przy
deployu, więc błąd w nich wychodzi po zielonym CI. Dodaj do
`.github/workflows/ci.yml` job budujący oba obrazy (bez pushowania
do rejestru; kompilacja produkcyjna nadal odbywa się na VM):

```yaml
  docker:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
      - name: Build backend image
        run: docker build -f backend/Dockerfile -t slavsztanga-backend:ci .
      - name: Build web image
        run: docker build -f frontend-web/Dockerfile -t slavsztanga-web:ci .
      - name: Compose config (składnia + interpolacja)
        run: |
          cp .env.example .env
          docker compose -f infra/docker-compose.yml --env-file .env --profile staging config -q
```

Koszt: kilka minut runnera na push (cache warstw GitHub Actions
można dołożyć później przez `docker/build-push-action` z
`cache-from: type=gha`, bez publikacji obrazu).
