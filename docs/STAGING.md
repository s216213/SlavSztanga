# Staging SlavSztanga

Osobne środowisko do testów przed produkcją: **osobna baza PostgreSQL,
osobne wolumeny, osobny `.env.staging`, dane TEST oddzielone od
produkcji**. Porty tylko na `127.0.0.1` — dostęp zdalny przez tunel SSH,
bez wystawiania stagingu do internetu i bez płatnych zasobów OCI.
Jeśli staging ma działać na osobnej maszynie OCI (płatnej), to osobna
decyzja właściciela — ten zestaw działa też na tej samej VM obok
produkcji albo lokalnie.

## Start

```bash
cp .env.staging.example .env.staging   # uzupełnij sekrety stagingu
sh scripts/staging.sh up               # build + start + health
sh scripts/staging.sh down             # stop, dane zostają
sh scripts/staging.sh reset            # świeża baza + konta TEST od zera
sh scripts/staging.sh logs             # logi backendu
```

- Backend: `http://127.0.0.1:18080/health` (`environment: "staging"`)
- Web: `http://127.0.0.1:13000` (zdalnie: `ssh -L 13000:127.0.0.1:13000 -L 18080:127.0.0.1:18080 <vm>`)
- Konta TEST seedowane automatycznie (`ENVIRONMENT=staging` +
  `SEED_TEST_DATA=true`): `test-trener`, `test-zawodnik`,
  `test-zawodniczka` — hasło z `SEED_TEST_PASSWORD`. Na produkcji
  seed TEST jest ignorowany z ostrzeżeniem w logach.
- Push (FCM/Web Push) na stagingu domyślnie wyłączony; osobne klucze
  tylko jeśli testujesz powiadomienia — nigdy produkcyjne.

## Zasady

- Nigdy nie podpinaj stagingu do produkcyjnej bazy ani produkcyjnych
  sekretów (JWT, FCM, VAPID, tokeny raportów).
- Migracje testuj najpierw tutaj: `reset`, potem scenariusz E2E
  (logowanie TEST → plan → powiadomienie → zawody).
- Backup stagingu nie jest potrzebny — `reset` odtwarza czysty stan.
