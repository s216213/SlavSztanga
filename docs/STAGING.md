# Staging SlavSztanga

Środowisko testowe na **tej samej maszynie OCI co produkcja** (decyzja
właściciela 2026-12-17 — bez osobnej, płatnej maszyny i bez nowych
zasobów; budżet „Limit-0zl” bez zmian). Staging to profil `staging`
w głównym `infra/docker-compose.yml`: **osobna baza PostgreSQL, osobny
Redis, backend i web, osobny `.env.staging`, dane TEST oddzielone od
produkcji**. Limity pamięci usług stagingu chronią produkcję.

## Dostęp

- Adres: **https://staging.slav-sztanga.duckdns.org** (poddomena DuckDNS
  wskazuje tę samą maszynę, certyfikat HTTPS wystawia Caddy).
- **Bez basic auth** (decyzja właściciela 2026-12-17): adres otwiera
  od razu stronę logowania platformy, logowanie kontami TEST. Staging
  jest więc publiczny dla każdego znającego adres. Hasła superadmina
  stagingu i kont TEST są w `.env.staging` na maszynie
  (`SUPERADMIN_PASSWORD`, `SEED_TEST_PASSWORD`) — sekrety generuje raz
  `infra/deploy.sh`, nie ma ich w repo.
- Konta TEST seedowane automatycznie (`ENVIRONMENT=staging` +
  `SEED_TEST_DATA=true`): `test-trener`, `test-zawodnik`,
  `test-zawodniczka`. Na produkcji seed TEST jest ignorowany.
- Porty stagingu nie są wystawione na zewnątrz — ruch idzie tylko
  przez Caddy (443). Push FCM na stagingu domyślnie wyłączony.

## Deploy i obsługa na maszynie

Każdy deploy produkcji (`infra/deploy.sh`, także z GitHub Actions)
buduje i uruchamia staging obok produkcji oraz sprawdza
`https://staging.slav-sztanga.duckdns.org/health`.

```bash
sh scripts/staging-vm.sh status   # kontenery stagingu
sh scripts/staging-vm.sh logs     # logi backendu stagingu
sh scripts/staging-vm.sh reset    # świeża baza stagingu + konta TEST
```

`reset` kasuje wyłącznie wolumen bazy stagingu — produkcja działa dalej.

## Staging lokalny (opcjonalnie)

```bash
cp .env.staging.example .env.staging   # uzupełnij sekrety stagingu
sh scripts/staging.sh up               # build + start + health
sh scripts/staging.sh reset            # świeża baza + konta TEST od zera
```

- Backend: `http://127.0.0.1:18080/health` (`environment: "staging"`)
- Web: `http://localhost:13000`

## Zasady

- Nigdy nie podpinaj stagingu do produkcyjnej bazy ani produkcyjnych
  sekretów (JWT, FCM, tokeny raportów).
- Migracje testuj najpierw tutaj: `reset`, potem scenariusz E2E
  (logowanie TEST → plan → powiadomienie → zawody).
- Backup stagingu nie jest potrzebny — `reset` odtwarza czysty stan.
