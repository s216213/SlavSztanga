# E2E w CI — stan

Stan wdrożony (1.9.49): job `e2e` istnieje w workflow CI, więc E2E
backendu blokuje Release i Deploy przy każdym pushu na `main`
(oba czekają na zielone CI). Instrukcja wklejenia została wykonana
i usunięta z dokumentacji; fragmenty jeszcze niewklejone trzyma
[WORKFLOW-DO-WKLEJENIA.md](WORKFLOW-DO-WKLEJENIA.md).

## Co działa

- **Backend E2E** `backend/tests/e2e_flow.rs` — samowystarczalny
  (SQLite w katalogu tymczasowym, bez env): health + min. wersje,
  logowanie admina i kont TEST, plan na dziś, powiadomienie
  w skrzynce, zawody (publikacja → zgłoszenie → potwierdzenie),
  crash reporting z deduplikacją, raport backupu, status/logi
  admina. Uruchamia go job **backend** i job **e2e** w workflow
  **CI**, workflow **Backend check** (nocny + ręczny) oraz lokalnie
  `cargo test --test e2e_flow`.
- **Web smoke** w jobie web CI (`pnpm test`): powłoka PWA/service
  worker, zgodność wersji, osobne kody aplikacji.
- **Android** — testy jednostkowe w jobie CI
  (`:app:testFcmDebugUnitTest`, `:trainer-app:testFcmDebugUnitTest`,
  `:shared:testFcmDebugUnitTest` oraz warianty `play`), w tym
  logika minimalnej wersji i widgetu.
