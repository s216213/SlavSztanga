# Brief: Dziennik treningowy dwuboju olimpijskiego (web + Android)

> Zadanie startowe dla Cursora. Zbuduj kompletny system od zera według tej specyfikacji.
> Pracuj równolegle nad backendem, webem i Androidem, ale utrzymuj jeden kontrakt API
> (OpenAPI) jako źródło prawdy. Po każdym etapie uruchamiaj testy i buildy.

## 1. Kontekst i użytkownicy

- Aplikacja dziennika treningowego do dwuboju olimpijskiego dla **jednego trenera
  i jego zawodników** (mała, zamknięta grupa, klub CKS Slavia Ruda Śląska,
  treningi pon/śr/pt 15:00–18:00).
- **Brak publicznej rejestracji.** Konta zawodników zakłada trener
  (login + hasło tymczasowe, wymuszona zmiana przy pierwszym logowaniu).
- Trener ma **podwójną rolę: trener + zawodnik**. Loguje też własne treningi
  i przełącza widok między panelem trenera a dziennikiem zawodnika.
- Zawodnicy korzystają głównie z **aplikacji Android**; trener głównie z **weba**.
  iPhone jest wspierany wyłącznie przez wersję webową (responsywną).
- Integracja ze stroną klubu (cksslavia.vercel.app) jest **lekka**: wspólna
  identyfikacja wizualna i link. Żadnych zależności od Vercel/Hugging Face Spaces.

## 2. Stack technologiczny (obowiązkowy)

- **Backend:** Rust (latest nightly, edition 2024) + latest crates.
  Axum + Tokio, SQLx + PostgreSQL 16, Redis 7 (cache/sesje, opcjonalnie),
  JWT (access 15 min + refresh z rotacją), Argon2id, WebSocket do powiadomień
  realtime, migracje uruchamiane przy starcie, endpoint `/health`, API `/api/v1`.
- **Web:** Next.js (16 lub nowszy), React 19, TypeScript, Tailwind CSS.
  Panel trenera + widok zawodnika (dla iPhone'a i jako fallback).
- **Android:** Kotlin + Jetpack Compose (Material 3), MVVM, Hilt, Retrofit,
  Room (cache offline + kolejka synchronizacji), WorkManager, FCM push.
- **Hosting:** Oracle Cloud (OCI) VM free tier (Ampere A1, docelowo 2 OCPU /
  12 GB RAM / 200 GB dysk), Docker Compose, **Caddy** jako reverse proxy
  z automatycznym HTTPS (Let's Encrypt). Porty publiczne: 22, 80, 443.
- **CI:** GitHub Actions — testy i build backendu (fmt, clippy -D warnings,
  testy), build weba, testy Androida + APK jako artefakt.

## 3. Role i uprawnienia

- `superadmin` — zarządzanie całą platformą: konta użytkowników (tworzenie,
  edycja, blokowanie, reset hasła, zmiana roli), trenerzy i ich grupy,
  globalny słownik ćwiczeń i tagów, definicje osiągnięć, ustawienia
  platformy (widoczność planów, powiadomienia), podgląd audytu i statystyk,
  backup/eksport danych. Panel superadmina w webie, osobna sekcja po
  zalogowaniu. Pierwsze konto superadmina zakładane seedem z `.env`
  przy pierwszym uruchomieniu. Superadmin może też pełnić role trenera
  i zawodnika (właściciel platformy jest jednocześnie trenerem i zawodnikiem).
- `coach` — pełny dostęp do swoich zawodników, planów, słownika ćwiczeń.
- `athlete` — dostęp wyłącznie do własnych danych.
- Konto trenera może mieć jednocześnie profil zawodnika (podwójna rola).
- RBAC egzekwowany w backendzie; cudzy zasób zwraca 404 (nie 403).
  Operacje superadmina logowane w `audit_log`.
- Widoczność planu: domyślnie zawodnik widzi **plan na dziś + plan na jutro
  od 18:00** (Europe/Warsaw); brak planu = komunikat „Brak zajęć".
  Trener może zmienić widoczność per zawodnik (np. cały tydzień).
  Reguła egzekwowana w backendzie, nie tylko w UI.

## 4. Funkcje MVP

### 4.1 Słownik ćwiczeń (trener, web)
- CRUD ćwiczeń: nazwa, opis/notatka, kategoria (rwanie, podrzut, przysiad,
  ciąg, akcesoria...), opcjonalnie link do wideo.
- **Tagi partii mięśniowych** (np. barki, plecy, nogi, pośladki, mięśnie tułowia):
  pełne zarządzanie tagami (CRUD), ćwiczenie może mieć wiele tagów,
  filtrowanie słownika po tagach i kategorii, wyszukiwarka po nazwie.
- Ćwiczenie użyte w planach/dziennikach nie może zostać twardo usunięte —
  archiwizacja (soft delete), historia zostaje czytelna.
- Zestaw ćwiczeń startowych (seed): rwanie, rwanie z zawieszenia, ciąg
  rwaniowy, zarzut, podrzut, zarzut+podrzut, przysiad tylny/przedni,
  martwy ciąg, rumuński martwy ciąg, wyciskanie z wybicia nóg,
  wyciskanie żołnierskie itd. z tagami — pełna lista w załączniku
  `slownik-cwiczen-seed.md`. **Nazwy ćwiczeń wyłącznie po polsku**, bez
  angielskich odpowiedników.

### 4.2 Plany treningowe (trener, web)
- Edytor planu dnia: ćwiczenia ze słownika, serie × powtórzenia × obciążenie
  (kg albo % rekordu zawodnika), przerwy, notatki. Drag & drop kolejności.
- Przypisywanie planu zawodnikowi lub grupie; kopiowanie dnia/tygodnia;
  szablony tygodni (np. tydzień A/B/C pod pon/śr/pt).
- Obciążenie procentowe przeliczane per zawodnik z jego aktualnego rekordu.

### 4.3 Dziennik zawodnika (Android + web)
- Plan na dziś (i jutro od 18:00 wg ustawień), „Brak zajęć", gdy planu brak.
- Logowanie wykonania: serie × powtórzenia × kg (prefill z planu),
  RPE, notatka, samopoczucie (skala 1–5), oznaczenie ćwiczenia jako pominięte.
- Działanie offline (Room + synchronizacja po odzyskaniu sieci).
- Historia treningów, kalendarz, wykresy postępów.

### 4.4 Rekordy, masa ciała, Sinclair
- Rekordy życiowe: rwanie, podrzut, dwubój (liczony), przysiad tylny/przedni,
  martwy ciąg; historia rekordów z datami, automatyczna aktualizacja po
  zalogowaniu cięższego podejścia (z potwierdzeniem zawodnika).
- Masa ciała (wpisy z datą), kategoria wagowa, **punkty Sinclair** liczone
  automatycznie (współczynniki IWF 2025–2028, osobne dla płci).
- Ranking grupy wg Sinclair (widoczny dla trenera i zawodników grupy).

### 4.5 Obecność
- Trener oznacza obecność na treningach (pon/śr/pt); zawodnik widzi swoją
  frekwencję i serię treningów bez opuszczenia (streak).

### 4.6 System osiągnięć
- Odznaki przyznawane automatycznie, widoczne na profilu zawodnika;
  trener widzi osiągnięcia podopiecznych, powiadomienie o nowym osiągnięciu.
- Kategorie startowe:
  - **Rekordy:** pierwsze 60/70/80/90/100 kg w rwaniu i podrzucie,
    kamienie milowe dwuboju co 10 kg (np. 150/160/.../200 kg).
  - **Regularność:** 10/25/50 treningów z rzędu bez opuszczenia,
    100 zalogowanych treningów.
  - **Sinclair:** progi co 25 pkt (200/225/250/275/300).
  - **Pierwsze kroki:** pierwszy zalogowany trening, pierwszy rekord,
    pierwszy pełny tydzień (pon+śr+pt).
- Definicje osiągnięć w bazie (nie hardcode w klientach), silnik reguł
  w backendzie sprawdzany po zapisie treningu/rekordu/obecności.

### 4.7 Powiadomienia
- Realtime (WebSocket) + push FCM na Androida: nowy plan, zmiana planu,
  nowe osiągnięcie, przypomnienie o braku wpisu po treningu (wieczorem,
  konfigurowalne przez trenera).

## 5. UI / UX (twardy wymóg)

- **Nowoczesne, ładne i proste.** Ciemny motyw jako domyślny, jeden mocny
  akcent kolorystyczny, duża czytelna typografia, karty zamiast tabel
  tam, gdzie się da, zero zbędnych ekranów.
- Web trenera: dashboard dnia (kto trenuje, kto zalogował, kto nie),
  zawodnicy, plany/edytor, słownik ćwiczeń, ranking, osiągnięcia.
- Android zawodnika: ekran „Dziś" jako główny, logowanie serii w maks.
  2–3 stuknięciach, duże przyciski +/- 2,5 kg, tryb offline niewidoczny
  dla użytkownika (synchronizacja w tle).
- Język interfejsu: polski. Wszystkie teksty w jednym miejscu (i18n-ready).

## 6. Model danych (szkic)

`users` (rola, profil zawodnika opcjonalnie), `athletes` (trener, kategoria,
widoczność planu), `exercises`, `tags`, `exercise_tags`, `plans`,
`plan_items`, `plan_assignments`, `workout_logs`, `log_sets`,
`personal_records`, `body_weight_entries`, `attendance`,
`achievements`, `athlete_achievements`, `notifications`, `refresh_tokens`,
`audit_log`.

## 7. Bezpieczeństwo i jakość

- Argon2id, JWT z rotacją refresh tokenów, rate limiting logowania,
  walidacja wejścia po stronie backendu, CORS tylko dla własnej domeny,
  nagłówki bezpieczeństwa w Caddy, sekrety wyłącznie w `.env` poza repo.
- Testy: jednostkowe reguł (widoczność planu, Sinclair, osiągnięcia),
  integracyjne API, testy UI krytycznych przepływów.
- Dokumentacja w repo: `README.md`, `docs/ARCHITEKTURA.md`, `docs/API.md`
  (OpenAPI), `docs/deploy.md` (wdrożenie na OCI od zera: VM, sieć, Docker,
  Caddy, domena, backup bazy).

## 8. Kolejność prac (równolegle, ale w etapach weryfikowalnych)

1. Monorepo: `backend/`, `frontend-web/`, `android-app/`, `infra/`
   (docker-compose + Caddyfile), CI w GitHub Actions.
2. Backend: auth + role, słownik ćwiczeń i tagi, plany, dziennik, rekordy.
3. Web trenera: logowanie, słownik, edytor planów, zawodnicy, dashboard.
4. Android zawodnika: logowanie, plan na dziś, logowanie, rekordy, offline.
5. Sinclair + ranking, obecność, osiągnięcia, powiadomienia (WS + FCM).
6. Deploy na OCI + dokumentacja; test end-to-end na żywej VM.

## 9. Poza zakresem MVP (v2)

Kalendarz zawodów i zgłoszenia, wideo z prób, czat trener–zawodnik,
eksport PDF, publiczna strona klubu w tym systemie, aplikacja iOS.

## 10. Kryteria akceptacji MVP

- Trener zakłada konto zawodnika, układa plan ze słownika (z tagami),
  przypisuje go; zawodnik widzi plan na Androidzie zgodnie z regułą
  widoczności, loguje trening offline i online, trener widzi wpis na webie.
- Rekord i Sinclair aktualizują się automatycznie; ranking grupy działa.
- Osiągnięcie przyznaje się i pokazuje zawodnikowi oraz trenerowi.
- Całość działa na OCI VM za Caddy z HTTPS; CI zielone, APK w artefaktach.
- Superadmin zarządza kontami, rolami, słownikiem globalnym, definicjami
  osiągnięć i ustawieniami platformy z panelu web; operacje widać w audycie.
