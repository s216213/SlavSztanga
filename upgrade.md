# Upgrade — poprawki jakości kodu SlavSztanga 1.5.4

Tekst do wklejenia agentowi AI. Ocena z przeglądu: **6,7/10**.

Zadanie: popraw jakość kodu w monorepo SlavSztanga 1.5.4 (backend Rust/Axum, frontend Next.js, dwie aplikacje Android/Kotlin Compose). Nie zmieniaj zachowania produktu poza wymienionymi poprawkami. Zachowaj istniejące API, uprawnienia klubowe i offline sync. Po każdej grupie zmian uruchom odpowiednie testy.

## Kontekst

- Auth jest ogólnie dobry: Argon2id, JWT 15 min, refresh jako SHA-256, rotacja i unieważnienie rodziny, `session_version` po zmianie hasła.
- Cudzy zawodnik dostaje 404. Refresh na webie jest w cookie HttpOnly.
- Główny dług: CI nie blokuje merge pełnymi testami backendu, N+1 na listach, tokeny Androida, sekrety w APK, ogromne pliki.

## Kolejność prac

Rób w tej kolejności.

### 1) WYSOKIE — CI backendu

Plik: `.github/workflows/ci.yml`

Problem: job backend na push/PR sprawdza tylko `cargo fmt` i zgodność wersji. Pełne clippy i `cargo test` są w Backend check (noc / ręcznie) i nie blokują Deploy. Na PR zostaje `e2e_flow`, ale `api_flow`, `club_permissions` i `offline_sync` nie są bramką.

Zrób: na PR i push do main odpal `cargo clippy` oraz pełne `cargo test` backendu, w tym `api_flow`, `club_permissions` i `offline_sync`. Merge i Deploy mają padać, gdy te testy padną.

Kryterium: zielony CI na main oznacza, że clippy i pełny zestaw testów Rusta przeszły.

### 2) WYSOKIE — N+1 w rankingu i dashboardzie

Plik: `backend/src/routes/training.rs` (ok. linie 1135–1172)

Problem: dla każdego wiersza rankingu handler woła `require_athlete`, `current_prs` i `latest_body`. Dashboard trenera dociąga `latest_body` i attendance per zawodnik.

Zrób: zbatchuj PR / masę / obecność / `require_athlete` do zapytań zbiorczych (`IN` / `JOIN`), bez zapytania per zawodnik. Zachowaj te same odpowiedzi API i te same reguły uprawnień.

Kryterium: ranking i dashboard nie robią N+1; istniejące testy przechodzą.

### 3) WYSOKIE — JWT Androida w zwykłym SharedPreferences

Plik: `shared/.../data/SessionStore.kt` (linie 12–48)

Problem: access i refresh leżą w `MODE_PRIVATE` bez EncryptedSharedPreferences / Keystore. `allowBackup=false` nie chroni przed lokalnym odczytem.

Zrób: przechowuj tokeny w EncryptedSharedPreferences albo Android Keystore. Zachowaj migrację istniejącej sesji, żeby użytkownik nie był wylogowany bez potrzeby. Nie loguj tokenów.

Kryterium: tokeny nie są zwykłym plaintextem w SharedPreferences; login/refresh/logout działają.

### 4) WYSOKIE — GITHUB_UPDATE_TOKEN w APK

Pliki: `app/build.gradle.kts` (ok. linia 46), `release.yml`

Problem: opcjonalny PAT do prywatnych release jest wstrzykiwany do BuildConfig APK GitHub. Każdy, kto rozpakuje aplikację, może go odczytać. Wariant Play ustawia pusty token — to zostaw.

Zrób: nie pakuj PAT do APK. Aktualizacje GitHub mają iść bez sekretu w kliencie (publiczny endpoint / osobny mechanizm bez tokena w aplikacji). Jeśli prywatne release wymagają auth, rób to poza APK.

Kryterium: w zbudowanym APK nie da się odczytać `GITHUB_UPDATE_TOKEN`.

### 5) ŚREDNIE — timing oracle przy logowaniu

Plik: `backend/src/routes/auth.rs` (linie 78–86)

Problem: gdy login nie istnieje, handler wraca od razu bez Argon2. Przy istniejącym koncie liczy hash. Komunikat jest ten sam, ale czas odpowiedzi zdradza istnienie konta.

Zrób: przy nieistniejącym loginie też wykonaj porównanie Argon2 na atrapie hasha, żeby czas był zbliżony. Komunikat błędu zostaw ogólny.

Kryterium: brak konta i złe hasło nie różnią się ścieżką bez hashowania.

### 6) ŚREDNIE — nieatomowy rate-limit Redis

Plik: `backend/src/state.rs` (linie 268–274)

Problem: `INCR` i `EXPIRE` idą osobno. Jeśli `EXPIRE` padnie, klucz może zostać bez TTL i konto albo IP zostanie zablokowane na stałe.

Zrób: ustaw limit atomowo (pipeline/MULTI albo Lua: `INCR` + `EXPIRE` przy pierwszym trafieniu, albo `SET` z TTL). Klucz bez TTL ma być niemożliwy.

Kryterium: po nieudanym logowaniu klucz zawsze ma TTL.

### 7) ŚREDNIE — CORS bez x-view-as

Plik: `backend/src/routes/mod.rs` (linia 85)

Problem: `allow_headers` to tylko Authorization, Content-Type i Accept. Lokalny dev (`localhost:3000` → `:8080`) i klienci cross-origin z podglądem zawodnika nie przechodzą preflightu z `x-view-as`.

Zrób: dodaj `x-view-as` do `allow_headers`. Nie luzuj CORS bardziej niż trzeba.

Kryterium: preflight z `x-view-as` przechodzi; produkcja same-origin bez regresji.

### 8) ŚREDNIE — token weba w sessionStorage i query WebSocket

Plik: `frontend-web/lib/api.ts` (linie 28–39 i 134–140)

Problem: access JWT w sessionStorage pada przy XSS. `wsUrl` dokleja `access_token` do URL, więc token może trafić do logów proxy.

Zrób: nie wkładaj access tokena do query stringa WebSocket. Preferuj cookie / nagłówek / krótkotrwały ticket. Jeśli sessionStorage zostaje, ogranicz ekspozycję i nie duplikuj tokena w URL.

Kryterium: URL WS nie zawiera `access_token`; połączenie WS nadal działa po odświeżeniu sesji.

### 9) ŚREDNIE — SQLite vs Postgres w wyszukiwaniu

Plik: `backend/src/pg.rs` (linia 65)

Problem: rewrite zamienia `ilike` na `like`, a SQLite `like` jest wrażliwy na wielkość liter. Testy i lokalny dziennik mogą przejść inaczej niż produkcja na PostgreSQL 16.

Zrób: w SQLite odwzoruj case-insensitive search (np. `LIKE` z `LOWER()` po obu stronach albo kolacja `NOCASE`), zgodnie z zachowaniem `ILIKE` na Postgresie.

Kryterium: to samo zapytanie wyszukiwania zwraca te same trafienia na SQLite i Postgresie dla różnej wielkości liter.

### 10) ŚREDNIE — martwy RankingScreen i grube komponenty weba

Pliki: `frontend-web/components/admin.tsx`, `coach.tsx`, `journal.tsx`, `ranking.tsx`

Problem: `admin.tsx` ma 1146 linii. RankingScreen jest zduplikowany: `/ranking` używa `ranking.tsx`, a kopia w `journal.tsx:502` nie jest importowana. Brak testów UI.

Zrób najpierw: usuń martwą kopię RankingScreen z `journal.tsx`. Potem ewentualnie rozbij największe komponenty bez zmiany UI.

Kryterium: brak nieużywanego duplikatu; `/ranking` działa jak dotychczas.

### 11) ŚREDNIE — ogromne pliki backendu

Pliki: `backend/src/routes/training.rs` (2993 linie), `plans.rs` (2233), `admin.rs` (1698)

Problem: DTO, SQL, uprawnienia i agregacje siedzą razem. Review uprawnień klubowych jest drogi, reguły `club_admin` są powielane w SQL.

Zrób: wydziel SQL/uprawnienia/DTO do mniejszych modułów. Nie zmieniaj kontraktu API. Najpierw `training.rs`, bo tam jest też N+1.

Kryterium: te same endpointy i uprawnienia; pliki handlerów wyraźnie mniejsze.

### 12) ŚREDNIE — ogromne ekrany Androida i brak R8

Pliki: `Screens.kt` (4009), `PlanCreator.kt` (3319), `TrainerScreens.kt` (1906), `app/build.gradle.kts`

Problem: `isMinifyEnabled = false`. Brak androidTest. UI i ViewModele nie są testowane.

Zrób: rozbij największe ekrany na mniejsze composable/ViewModele. Włącz R8/minify w release, z keep rules jeśli trzeba. Nie psuj wariantów Play vs GitHub.

Kryterium: release buduje się z minify; główne ekrany nie są jednym plikiem na kilka tysięcy linii.

### 13) NISKIE — kody błędów nie wychodzą w JSON

Plik: `backend/src/error.rs` (linie 59–68 vs 141–142)

Problem: `code()` zna `validation` i `rate_limited`, ale `IntoResponse` dla Validation i RateLimited ustawia `code: None`. Klient offline rozstrzyga po polu `code`.

Zrób: zwracaj `code: "validation"` i `code: "rate_limited"` w JSON.

Kryterium: odpowiedzi 400/429 mają stabilne pole `code`.

### 14) NISKIE — crash reporter weba omija apiOrigin()

Plik: `frontend-web/lib/pwa.ts` (linia 19)

Problem: POST idzie na względne `/api/v1/crash-reports`. Lokalnie, gdy `NEXT_PUBLIC_API_URL` wskazuje `:8080`, raport nie trafia do API.

Zrób: użyj `apiOrigin()` tak jak reszta klienta API.

Kryterium: crash report trafia na ten sam origin API co pozostałe requesty.

### 15) NISKIE — eksport admina nie sprawdza response.ok

Plik: `frontend-web/components/admin.tsx` (linie 622–634)

Problem: `download()` omija `apiDownload`, nie odświeża sesji przy 401 i zapisuje blob nawet przy błędzie HTTP.

Zrób: użyj wspólnego klienta pobierania, sprawdź `response.ok`, obsłuż 401 przez refresh, nie zapisuj blobu błędu jako pliku.

Kryterium: nieudany eksport pokazuje błąd i nie pobiera śmieciowego pliku.

### 16) NISKIE — release bez keystore podpisuje się kluczem debug

Plik: `app/build.gradle.kts` (linie 86–90)

Problem: build przechodzi, ale aktualizacja in-app z podpisanego APK pada. Opisane w `VERSIONING.md`.

Zrób: release bez keystore ma padać z czytelnym błędem, zamiast cicho podpisywać kluczem debug. Debug zostaw bez zmian.

Kryterium: przypadkowy release bez keystore nie produkuje APK podpisanego debugiem.

## Czego nie ruszać bez potrzeby

- modelu sesji (refresh hash, grace 120 s, cookie HttpOnly, wymuszona zmiana hasła tymczasowego)
- izolacji klubów i 404 przy cudzym zawodniku
- offline sync (`client_id`, `assignment_gone`, konflikt wersji)
- `.env` / `google-services.json` w gitignore
- `VERSION.toml` jako źródła wersji

## Na koniec

Podaj: listę zmienionych plików, co zostało naprawione, jakie testy odpalono i czy coś świadomie odłożono.
