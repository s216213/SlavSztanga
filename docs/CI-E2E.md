# E2E w CI (pozycja 18) — stan i zmiana workflow do wklejenia

## Co już działa bez zmiany workflowów

- **Backend E2E** `backend/tests/e2e_flow.rs` — samowystarczalny
  (SQLite w katalogu tymczasowym, bez env): health + min. wersje,
  logowanie admina i kont TEST, plan na dziś,
  powiadomienie w skrzynce,
  zawody (publikacja → zgłoszenie → potwierdzenie), crash reporting
  z deduplikacją, raport backupu, status/logi admina.
  Uruchamia go job **backend** w workflow **CI** (`cargo test` na PR
  i push), job **e2e**, workflow **Backend check** (`cargo test`,
  nocny + ręczny) oraz lokalnie `cargo test`.
- **Web smoke** `frontend-web/lib/platform-smoke.test.ts` +
  `lib/pwa.test.ts` — w istniejącym jobie web CI (`pnpm test`):
  powłoka PWA/service worker, zgodność wersji, osobne kody aplikacji.
- **Android** — testy jednostkowe w istniejącym jobie CI
  (`:app:testFcmDebugUnitTest`, `:trainer-app:testFcmDebugUnitTest`,
  `:shared:testFcmDebugUnitTest` oraz warianty `play`), w tym logika
  minimalnej wersji i widgetu.

## Do wklejenia przez właściciela (integracja nie edytuje workflowów)

Aby E2E backendu blokowało release przy każdym pushu na `main`,
dodaj do `.github/workflows/ci.yml` job `e2e` (Release i Deploy już
czekają na sukces CI, więc to wystarczy jako bramka przed release):

```yaml
  e2e:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
      - uses: dtolnay/rust-toolchain@nightly
      - name: E2E przepływu (logowanie, plan, powiadomienie, zawody)
        working-directory: backend
        run: cargo test --test e2e_flow
```

Opcjonalnie w `release.yml` notatka release może pokazywać osobne kody:
zamień `CODE=$(node scripts/read-version.mjs code)` na

```bash
CODE=$(node scripts/read-version.mjs athlete-code)
TRAINER_CODE=$(node scripts/read-version.mjs trainer-code)
echo "trainer_code=$TRAINER_CODE" >> "$GITHUB_OUTPUT"
```

i w `--notes` użyj
`android_version_code zawodnik=${{ steps.ver.outputs.code }}, trener=${{ steps.ver.outputs.trainer_code }}`.
Bez tej zmiany release działa jak dotąd (kod zawodnika w notatce),
APK i tak mają własne kody z `VERSION.toml`.
