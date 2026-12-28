# SlavSztanga

Dziennik treningowy dwuboju olimpijskiego dla CKS Slavia Ruda Śląska. Jeden trener i jego zawodnicy. Bez publicznej rejestracji.

Trener pracuje w przeglądarce. Zawodnik korzysta z Androida albo z tej samej strony na telefonie. Właściciel platformy ma rolę superadmina i jest jednocześnie trenerem oraz zawodnikiem.

## Skład

- `backend/` — Rust nightly, Axum, PostgreSQL 16, opcjonalny Redis
- `frontend-web/` — Next.js, React, TypeScript, Tailwind, **pnpm**
- `android-app/` — Kotlin, Jetpack Compose, Room, WorkManager, FCM
- `infra/` — Docker Compose i Caddy
- `docs/` — architektura, API, wdrożenie na Oracle Cloud

## Szybki start

Dev nie używa Dockera ani PostgreSQL. Dane siedzą w pliku `.local/slavsztanga.sqlite`. Potrzebne są Rust (rustup), pnpm i Node. Na serwerze OCI zostaje PostgreSQL w Dockerze.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev.ps1
```

Strona: http://localhost:3000. API: http://127.0.0.1:8080. Przy pierwszym uruchomieniu login to `admin` / `AdminHaslo123` (zapisane w `.env`). Redis nie jest potrzebny.

Zatrzymanie:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev.ps1 -Stop
```

Wdrożenie na serwer robi GitHub Actions po zielonym CI na `main`. Opis sekretów i pierwszego przygotowania VM jest w [docs/deploy.md](docs/deploy.md).

## Testy

```bash
cd backend && cargo fmt --check && cargo clippy --all-targets -- -D warnings && cargo test
cd frontend-web && pnpm test && pnpm lint && pnpm build
cd android-app && gradle :app:testFcmDebugUnitTest :trainer-app:testFcmDebugUnitTest :shared:testFcmDebugUnitTest
```

Test integracyjny API uruchamia się tylko wtedy, gdy `DATABASE_URL` zawiera słowo `test`.

## Wersja

Jedyna wersja platformy jest w [`VERSION.toml`](VERSION.toml). Po jej podniesieniu na `main` Actions robi tag `vX.Y.Z` i GitHub Release z podpisanym APK. Szczegóły: [docs/VERSIONING.md](docs/VERSIONING.md).

## Dokumentacja

- [Architektura](docs/ARCHITEKTURA.md)
- [API](docs/API.md)
- [Wdrożenie na OCI](docs/deploy.md)
- [Wersjonowanie i updater](docs/VERSIONING.md)
- [Operacje VM: backup, cron, deploy po SHA, rollback](docs/OPERACJE.md)
- [Google Play (tylko aplikacja zawodnika)](docs/google-play/README.md)
- [Breaking changes](docs/BREAKING-CHANGES.md)
