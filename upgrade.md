# Upgrade SlavSztanga — przegląd funkcji i wyglądu

Stan na **25 grudnia 2026**, wersja platformy **1.8.7**.

Przejrzałem backend (Rust/Axum), web (Next.js), aplikację Android zawodnika i aplikację Android trenera. Web oglądałem na żywo pod `http://localhost:3000` (logowanie, pulpit, plany, dziennik „Dziś”, ranking, skrzynka) na szerokości desktopowej i na wąskim telefonie (~300 px). Aplikacje Android oceniałem z kodu Compose, nawigacji, motywów i zasobów — bez emulatora w tej sesji.

Dokument jest listą ulepszeń. Najpierw werdykt i priorytety wspólne, potem cztery kategorie: **backend / web / android-zawodnik / android-trener**.

Priorytety:

- **P0** — psuje codzienną pracę albo zostawia martwy/mylący stan
- **P1** — duży zysk na sali albo w pracy trenera
- **P2** — jakość, spójność, dług techniczny
- **P3** — nowe możliwości, gdy fundament jest spokojny

---

## Werdykt

SlavSztanga jest już dojrzałym dziennikiem klubowym. MVP z briefu dawno zostało przekroczone: są sesje z miejscem, programy wielotygodniowe, zawody ze zgłoszeniami i planem startu, progresja, PDF, ranking okresowy, flagi funkcji, crash reporting, backup i dwie osobne aplikacje Android.

Największy dystans do „wygodnej platformy na co dzień” leży w **dopracowaniu sali i spójności klientów**:

- trener na Androidzie nadal odsyła po część rzeczy do weba (nowy zawodnik, programy, obecność z innego dnia);
- zawodnik na Androidzie loguje serie dobrze, ale historia, wideo techniki, timer w tle i samopoczucie są słabsze niż reszta dziennika;
- web wygląda nowocześnie (ciemny motyw, limonka, karty 2.0), ale część ekranów jest gęsta, daty bywają w formacie przeglądarki, a podpis „Web trenera” zostaje nawet w widoku zawodnika i superadmina;
- backend jest solidny domenowo, ale kontrakt OpenAPI, paginacja list i kilka zapytań N+1 odstają od reszty.

Dla jednego klubu to wystarczy do pracy. Żeby platforma była przyjemna przy 20–40 zawodnikach i na pomoście, warto iść w kolejności z sekcji „Kolejność wdrożenia” na końcu.

---

## Co już jest mocne

**Backend.** JWT 15 min, rotacja refresh, Argon2id, 404 na cudzy zasób, audyt superadmina, widoczność planu po stronie serwera, Sinclair IWF 2025–2028, silnik odznak, sync offline z `client_id`, flagi, ticki przypomnień, FCM, WebSocket z biletem.

**Web.** Trzy tryby (superadmin / trener / zawodnik), pulpit dnia z osią 15:00–18:00, edytor planu z drag-and-drop, szablony tygodnia, programy, zawody, obecność, ranking z podium i porównaniem do 3 osób, słownik, import/eksport, panel klubu, Dev tools. Shell ma sidebar ≥1440 px, rail na tablecie i dolny pasek na telefonie. Paleta ⌘K działa.

**Android zawodnika.** Ekran „Dziś” jako start, kroki 2,5 kg, RPE/RIR, przerwa z wibracją, rozgrzewka, pominięcie serii, offline Room + WorkManager, rekordy, masa, ranking, zawody, widget, FCM, bramka wersji.

**Android trenera.** Dzień ze statusami, plany jednodniowe i szablony, słownik, obecność dziś, zawody, klub, grupy, ranking, progresja, ogłoszenia, offline szkiców planów. To pełny klient salowy, nie pusty stub.

---

## Priorytety wspólne (wszystkie warstwy)

| Priorytet | Temat | Dlaczego |
|---|---|---|
| P0 | Martwa trasa `/readiness` w webie | Strona zwraca `null` po usunięciu gotowości w 1.8.5 |
| P0 | Historia treningu na Androidzie zawodnika | Lista pokazuje datę i notatkę; serie, kg i RPE są tylko w webie |
| P0 | Obecność na pierwszym ekranie trenera Android | Na sali trzeba iść w Więcej → Obecność albo w kartę zawodnika |
| P1 | Wideo ćwiczenia u zawodnika | `video_url` jest w słowniku, ale nie dochodzi do planu dnia |
| P1 | Samopoczucie 1–5 na Androidzie | Web pyta przy zakończeniu treningu; Android wysyła stałe `wellbeing = 3` |
| P1 | OpenAPI 0.1.0 vs kod 1.8.7 | Kontrakt nie opisuje events, programs, sessions, flags, sync, platformy |
| P1 | Podpis „Web trenera” we wszystkich trybach | Widać to na żywo przy Superadminie i Zawodniku |
| P2 | Typografia marki | Web: Inter. Android: `FontFamily.SansSerif`. Limonka weba i czerwień Androida żyją osobno |
| P2 | Dokumentacja „Poza MVP” | `docs/ARCHITEKTURA.md` nadal wymienia zawody i PDF jako przyszłość |
| P3 | Kontuzje, czat, wideo prób | Świadome braki produktowe; najpierw domknąć to, co już jest |

---

# 1. Backend

Crate `backend/` 1.8.7, Axum, dual PostgreSQL (produkcja) + SQLite (dev). Około 160 rejestracji tras w 18 grupach, 30 migracji w dwóch dialektach.

## 1.1 Funkcje — co dodać albo domknąć

### P1 — Analityka RPE / zmęczenia

Serie mają `rpe` i `rir`, a progresja z nich korzysta (`backend/src/routes/stage2/progression.rs`, `backend/src/stage2.rs`). Brakuje endpointu z agregatem: średnie RPE tygodnia per ćwiczenie, odsetek nieudanych serii, trend objętości. Trener na pulpicie widzi status dnia i alerty, ale nie widzi, czy grupa „pali się” intensywnością.

Propozycja: `GET /athletes/{id}/load?from&to` oraz `GET /coach/load?from&to` z tygodniowymi kubełkami. Klienci dostaną to samo źródło.

### P1 — Kontuzje i ograniczenia obciążenia

Nie ma tabeli ani API na kontuzję, ból, zakaz danego boju, limit procentu. Przy klubie młodzieżowym to realna potrzeba: plan z 85% rwania nie powinien iść do osoby po urazie barku bez flagi dla trenera.

Minimum: `athlete_restrictions` (od–do, ćwiczenie albo kategoria, max kg albo max %, notatka). Plan i dziennik zwracają ostrzeżenie; zapis nadal możliwy, ale oznaczony.

### P1 — Eksport danych zawodnika (RODO / paczka)

Admin ma eksport platformy. Zawodnik nie pobierze własnej paczki: dziennik, rekordy, masa, obecność, osiągnięcia. Przyda się `GET /me/export` (JSON albo ZIP) z audytem.

### P2 — Czat albo wątek przy treningu

Są typowane wiadomości (`plan-request`, `presence`, `question`, `reminder`, `announcement`) lądujące w skrzynce. Nie ma rozmowy. Na start wystarczy komentarz dwustronny przy `workout_logs` (dziś komentuje głównie trener) plus licznik nieprzeczytanych. Pełny czat można odłożyć.

### P2 — Wideo prób  

Jest tylko link HTTPS przy ćwiczeniu. Upload prób z zawodów albo z treningu wymaga storage (dysk VM albo object storage), limitów i retencji. Jeśli wchodzić, to za flagą i z limitem rozmiaru, bo VM OCI ma skończony dysk.

### P2 — Samoobsługowa zmiana hasła bez wymuszenia

`POST /auth/change-password` istnieje. Brakuje wygodnego „zmień hasło z ustawień konta” jako osobnego, oczywistego przepływu w klientach — backend jest gotowy, klienci chowają to za pierwszym logowaniem.

### P3 — iOS / publiczna strona klubu

Poza zakresem. API jest już klient-agnostyczne; iOS to osobny projekt, nie łatka backendu.

## 1.2 Jakość, wydajność, dane

### P0 — OpenAPI i dokumentacja kontraktu

`docs/openapi.yaml` ma `version: 0.1.0` i około 62 ścieżki. W kodzie są m.in. `/events*`, `/programs*`, `/sessions*`, `/training-schedule*`, `/sync`, `/ws/ticket`, progression, plate-calculator, monthly-report, flags, crash-reports, messages, alerts, ranking/period, archive, import.

`docs/API.md` jest nowszy, ale też niekompletny. `docs/ARCHITEKTURA.md` w sekcji „Poza MVP” jest nieaktualny.

Ulepszenie: wygenerować OpenAPI z routerów albo ręcznie dociągnąć brakujące grupy i podnieść wersję do 1.8.x. CI może failować, gdy nowa trasa nie ma wpisu.

### P1 — N+1 w alertach pulpitu

`compute_alerts` w `backend/src/routes/training/alerts.rs` pętli po zawodnikach i dla każdego robi osobne zapytania (planowane logi, rekordy, …). Przy jednym zawodniku tego nie widać. Przy 40 osobach pulpit i `POST /alerts/notify` będą wolne.

Ulepszenie: jedno zapytanie z listą `athlete_id`, potem grupowanie w pamięci.

### P1 — N+1 przy liście dziennika

`list_logs` w `backend/src/routes/training/logs.rs` bierze do 200 id i dla każdego woła `load_log`. Historia i eksport robią zbędne round-tripy.

Ulepszenie: jedno `WHERE log_id IN (...)` na serie i komentarze, złożenie DTO w pamięci.

### P1 — Paginacja zamiast twardego limitu

Listy mają cap bez kursora: logi 200, rekordy 200, powiadomienia 100, przypisania 400, sesje 1000, programy 100. Klient nie wie, że dane ucięto.

Ulepszenie: `limit` + `cursor` (`created_at`, `id`) i pole `has_more`. Na start: logi, powiadomienia, sesje, audyt.

### P1 — Indeks `log_sets(exercise_id)`

Jest `log_sets_log_idx (log_id, set_index)` w `backend/migrations/001_init.sql`. Progresja filtruje serie po ćwiczeniu w oknie 14 dni — bez indeksu po `exercise_id` skan rośnie z dziennikiem.

Dodać migrację PG i SQLite: `(exercise_id)` albo `(exercise_id, log_id)`.

### P2 — Indeks audytu po aktorze

Lista audytu ma czas. Filtr po `actor_id` w panelu admina skorzysta z `(actor_id, created_at DESC)`.

### P2 — Czyszczenie `refresh_tokens`

Każde odświeżenie sesji dopisuje wiersz. Nie widać joba, który kasuje wygasłe i unieważnione tokeny starsze niż N dni. Tick platformy (heartbeat co 30 s) może to robić raz na dobę.

### P2 — Grace 120 s przy reuse refresh

`auth::rotate_refresh` ma okno łaski pod Androida. Przy zgubionym telefonie utrudnia wykrycie kradzieży. Dla klubu to akceptowalne; warto logować reuse w oknie grace do `audit_log` albo `app_logs`.

### P2 — `unwrap` w imporcie planów

`backend/src/routes/transfer/import_parse.rs` (okolice linii 286–290) woła `unwrap()` na kolumnach po walidacji. Niespójna ścieżka da 500 zamiast błędu walidacji po polsku. Zamienić na `AppError`.

### P2 — Dryf migracji SQLite vs PostgreSQL

Dwa katalogi, runtime rewrite SQL w `backend/src/pg.rs`. CI powinno porównywać listę tabel/kolumn po migracji obu dialektów. `ILIKE` na polskich znakach w SQLite nie jest w 100% równoważne PG.

### P2 — Testy programów i PDF

Są testy auth, klubów, events, flag, sync, startów. Brakuje dedykowanych testów `POST /programs/{id}/generate|publish|realization` oraz ścieżki PDF. To duża powierzchnia i dual-DB.

### P2 — Pokrycie FCM

Push jest za `reqwest`. Test z mockiem HTTP złapie regresję payloadu i deep linków bez prawdziwego Firebase. Lokalnie `fcm_configured: false` — warto mieć fixture.

## 1.3 Bezpieczeństwo i operacje

Stan bazowy jest dobry: CORS z allowlisty, limity logowania, cookie HttpOnly, maintenance 503, tokeny backup/uptime.

Do poprawy:

1. **Backup tylko lokalny na VM** (`docs/PLATFORMA.md`) — kopia nie chroni przed utratą maszyny. Dodać drugi cel: drugi dysk, rclone, albo okresowy zrzut poza OCI. Alert 26 h już jest; brakuje alertu „kopia nie wyszła poza VM”.
2. **Crash reporting Androida** idzie bez logowania. Limity i deduplikacja są; warto dodać twardszy rate-limit per IP i nie przyjmować ogromnych stacków.
3. **Redis wyłączony w lokalnym health** — na produkcji Redis powinien być włączony, żeby limit logowania przeżył restart procesu.
4. **Środowisko** `production` **na lokalnym health** — mylące przy dev na SQLite. `environment` powinno mówić `development`, gdy baza to plik `.local`.

## 1.4 Wygląd odpowiedzi API (to, co widzą klienci)

Backend nie ma UI, ale kształtuje wygląd klientów:

- komunikaty błędów są po polsku — utrzymać to przy nowych endpointach;
- daty w JSON jako `RRRR-MM-DD` — klienci same formatują; web nadal pokazuje natywne `type="date"` w locale przeglądarki;
- brak `has_more` sprawia, że UI udaje pełną historię;
- `video_url` nie wchodzi do DTO planu dnia / schedule — zawodnik nie zobaczy techniki, choć trener zapisał link.

---

# 2. Web

Next.js 16, React 19, Tailwind 4, cienki klient API. Teksty częściowo w `frontend-web/lib/i18n/pl.ts`, dużo stringów w komponentach. Motyw ciemny domyślny, akcent `#d4f542`.

Ogląd na żywo: logowanie jest czyste i klubowe; pulpit ma pozdrowienie, oś czasu, słupki tygodnia i karty statusu; ranking ma podium; skrzynka ma zakładki Wysyłka / Skrzynka / Historia. Na telefonie dolny pasek superadmina to Platforma / Konta / Zawody / Skrzynka / Ustawienia / Więcej.

## 2.1 Funkcje

### P0 — Usunąć albo przekierować `/readiness`

`frontend-web/app/(panel)/readiness/page.tsx` zwraca `null`. Gotowość skasowano migracją 020. Wejście z URL albo starego linku daje pustą treść w shellu. Usunąć trasę albo zrobić redirect na `/today` / `/dashboard`.

### P0 — Strażnik tras według trybu

Nawigacja zmienia się z trybem, ale strony panelu nie sprawdzają trybu. Superadmin otworzy `/ranking` z URL (sprawdzone na żywo: ranking się ładuje, a w menu admina rankingu nie ma). Zawodnik teoretycznie wejdzie na `/plans`. Backend i tak tnie dane, ale UI pokazuje cudzy warsztat.

Ulepszenie: w shellu mapa dozwolonych ścieżek per tryb + redirect na `homePath`.

### P1 — Pulpit na żywo

`frontend-web/components/coach/dashboard.tsx` ładuje `/dashboard`, `/alerts` i weekly summary raz. WebSocket odświeża tylko nieprzeczytane. W trakcie treningu 15:00–18:00 trener musi ręcznie odświeżać, żeby zobaczyć „w trakcie / skończyło”.

Ulepszenie: poll co 20–30 s w oknie treningu albo zdarzenie WS `dashboard`. Dodać filtr grupy i statusu na liście „Zawodnicy dziś”. Z karty bez planu dać szybkie przypisanie, bez skoku w cały hub planów.

### P1 — Obecność zespołu

`frontend-web/components/coach/attendance.tsx` ma dzień, statusy i zapis. Brakuje jednego gestu „wszyscy obecni, potem popraw wyjątki” oraz widoku tygodnia grupy (% obecności). Na sali to oszczędza kilkanaście kliknięć.

### P1 — Hub planów jest za długi

Na żywo `/plans` to jeden scroll: pasek dni, przypisania, kreator, lista planów, formularz szablonu tygodnia z trzema sesjami, kopiowanie tygodnia, kalendarz sesji, statystyki miejsc. Funkcje są kompletne, ale trener szuka jednej rzeczy w ścianie formularzy.

Ulepszenie: zakładki albo kroki — **Dzień** (przypisania + kalendarz), **Biblioteka planów**, **Szablony**, **Kopiowanie**. Szablon tygodnia zwijać do kart, nie trzymać trzech pełnych bloków sesji otwartych.

### P1 — Edytor planu

`frontend-web/components/plan-editor/editor.tsx`: drag-and-drop kolejności, % rekordu, podgląd kg przy jednym zawodniku. Brakuje:

- podglądu „jak zobaczy zawodnik” (kolejność, przerwy, procenty);
- undo po usunięciu wiersza;
- biblioteki bloków (np. „rwanie 5×2 + przysiad”);
- lepszego DnD na telefonie (uchwyt, nie cały wiersz);
- sticky paska zapisu.

Przypisań na kalendarzu nie da się przeciągnąć między dniami — DnD jest tylko w edytorze.

### P1 — Ustawienia konta

Zmiana hasła jest przy wymuszeniu. Motyw jest w shellu. Brakuje strony konta: hasło, motyw, aktywny klub, wylogowanie ze wszystkich urządzeń. Superadmin z trzema trybami szczególnie tego potrzebuje.

### P1 — Wideo w dzienniku zawodnika (web)

Słownik pokazuje link (`dictionary/exercise-card.tsx`). `today/` nie szuka `video`. Dodać „Zobacz technikę” przy ćwiczeniu na `/today` i w historii.

### P2 — Analityka dłuższa niż miesiąc

Ranking ma Sinclair, progres, frekwencję, porównanie. Brakuje zakresu 3/6/12 miesięcy, eksportu rankingu i wykresu drużyny poza tygodniem z pulpitu.

### P2 — Wyszukiwanie na telefonie

Na desktopie jest ⌘K. Na wąskim ekranie widać przycisk „Szukaj”. Upewnić się, że paleta na telefonie ma pełną wysokość, fokus i zamykanie gestem — to główna droga do zawodnika, gdy dolny pasek ma tylko 5 pozycji.

### P2 — Testy UI

`frontend-web/package.json` ma testy tylko w `lib/*.test.ts`. Zero Playwright / Testing Library. Krytyczne ścieżki: logowanie → pulpit, zapis serii na `/today`, utworzenie i przypisanie planu, oznaczenie obecności, przełączenie trybu.

### P2 — Warstwa danych

Każdy ekran kopiuje `useEffect` + `api` + `Pending`. Wspólny hook z cache i `stale-while-revalidate` zmniejszy miganie i podwójne requesty (np. `plans/screen.tsx`).

### P2 — Code splitting

Duże ekrany (ranking, shell, klub, słownik, programy) wchodzą bez `next/dynamic`. Edytor planu i Dev tools mogą ładować się leniwie.

### P2 — README weba

`frontend-web/README.md` to szablon create-next-app. Podmienić na opis produktu albo usunąć, żeby nie mylił.

## 2.2 Wygląd i UX

### P0 — Hydration overlay w dev

Na logowaniu Next pokazuje „1 issue”: hydration error wskazujący `app/layout.tsx`. W `layout.tsx` jest skrypt motywu i `suppressHydrationWarning` na `<html>`. Trzeba domknąć rozjazd serwer/klient (motyw, data, locale), żeby overlay nie zasłaniał UI przy pracy.

### P1 — „Web trenera” wszędzie

W `frontend-web/components/shell/main.tsx` podpis to na sztywno „Web trenera”, także gdy na żywo widać „WEB TRENERA · SUPERADMIN” i wcześniej „WEB TRENERA · ZAWODNIK”. Zawodnik na iPhonie dostaje etykietę trenerską.

Ulepszenie: „Panel platformy” / „Panel trenera” / „Dziennik zawodnika”.

### P1 — Daty w formacie przeglądarki

Na pulpicie pole daty to `<input type="date">` (`dashboard.tsx`). W części przeglądarek widać `12/25/2026`, podczas gdy nagłówek mówi „piątek, 25 grudnia”. Ten sam wzorzec jest w planach, obecności, rekordach, zawodach, wyszukiwaniu, transferze.

W 1.8.7 wszedł `PremiumDatePicker` (`components/date-picker.tsx`). Podmienić natywne `type="date"` na ten kalendarz wszędzie, z etykietą `25.12.2026` albo `25 grudnia 2026`.

### P1 — Niespójne nagłówki 2.0 vs klasyczne

Nowsze ekrany (ranking, skrzynka, słownik, plany, karta zawodnika) mają hero `rounded-[28px]` z gradientem. Pulpit i część admina używają `PageTitle`. Wyciągnąć jeden `ScreenHero` i ujednolicić.

### P1 — Gęstość pulpitu na telefonie

Przy ~300 px szerokości pulpit działa, ale cztery liczby statusu, słupki tygodnia, Sinclair, progresja i lista zawodników to długi scroll. Na telefonie trenera: najpierw 4 statusy + lista, reszta pod „Więcej dnia”.

### P1 — Skrzynka: 20 takich samych osiągnięć

Na żywo skrzynka miała 20 nieprzeczytanych, prawie wyłącznie „Nowe osiągnięcie / Sinclair … / Dwubój …” z 14 grudnia. Filtry są, ale lista nadal jest ścianą podobnych kart.

Ulepszenie: grupowanie „12 nowych osiągnięć”, zwijanie, akcja „oznacz grupę”. Przy seedzie testowym to też zaśmieca odbiór produktu.

### P2 — Typografia

`layout.tsx` ładuje Inter. Przy limonce i klubie CKS warto dać parę display + body z polskimi znakami (latin-ext), żeby marka nie wyglądała jak domyślny szablon.

### P2 — Puste stany

`Empty` w `ui.tsx` to tekst w przerywanej ramce. Dodać ikonę i jedno CTA („Przypisz plan”, „Dodaj zawodnika”, „Wróć do treningu”). Ranking i Dziś już mają lepsze komunikaty — wyrównać resztę.

### P2 — Skeletony

`Pending` to uniwersalne paski. Pulpit, lista zawodników i plan dnia zasługują na szkielet w kształcie kart.

### P2 — Motyw jasny

Ciemny jest dopracowany. W jasnym sprawdzić kontrast `mute`/`faint`, kalendarz i limonkę na białym (`--accent-text: #3f6212` jest, ale karty i overlaye warto przejść wzrokiem).

### P2 — Dostępność

Plusy: `lang=pl`, focus ring, `aria-current`, reduced motion. Do poprawy:

- skip-link „Przejdź do treści”;
- `Banner` ma `role="status"` także dla błędów — błąd powinien być `role="alert"`;
- focus trap w arkuszu „Więcej” i w `modal.tsx`;
- rail 84 px na tablecie: same ikony, etykiety ucięte — tooltip albo `aria-label` już częściowo jest, sprawdzić czytnikiem.

### P2 — Wykresy

`components/charts.tsx` to statyczne SVG. Tooltip przy najechaniu / przytrzymaniu na telefonie bardzo pomaga przy Sinclair i objętości.

### P2 — Logowanie

Ekran jest spokojny i czytelny. Brakuje krótkiej informacji „konto zakłada trener” oraz linku do polityki prywatności (strona `/privacy` istnieje). Przy błędzie sieci komunikat jest; przy złym haśle zostawić to samo pole, bez resetu loginu.

### P2 — Admin home

Wykres 14 dni i statystyki są. Dodać skróty: ostatnie crashe, ostatni backup, konta z `must_change_password`, flagi w maintenance. Superadmin nie powinien szukać tego tylko w Dev tools.

### P3 — Nawigacja superadmina

W trybie admin brakuje pulpitu, zawodników, obecności i rankingu — trzeba przełączyć widok na trenera. To da się zostawić, ale w menu admina warto dać skrót „Otwórz panel trenera”, zamiast zmuszać do szukania selecta „Widok”.

---

# 3. Android — zawodnik

Moduły `:app` + `:shared`. Pakiet `pl.cksslavia.slavsztanga`. Start: zakładka Dziś. Dolny pasek: Dziś, Rekordy, Zawody, Powiadomienia, Profil. Flavory `fcm` i `play`.

Ocena z kodu, nie z urządzenia. Poniższe punkty wynikają z ekranów, ViewModeli i motywów.

## 3.1 Funkcje

### P0 — Historia z seriami

`HistoryScreen` w `android-app/app/.../ListViewModel.kt` pokazuje datę, notatkę i komentarz trenera. Nie ma kg × powtórzenia, RPE, pominięć, tonażu. Web w `journal/history.tsx` grupuje serie. Po treningu zawodnik na telefonie nie sprawdzi, co zapisał.

Ulepszenie: karta dnia rozwijana do ćwiczeń i serii; tap otwiera szczegóły jak w webie `/history/[id]`.

### P0 — Samopoczucie i notatka dnia

Web pyta o skalę 1–5 i notatkę w modalu „Zakończ trening” (`today/screen.tsx`). Android w `TodayViewModel` trzyma `wellbeing = 3` i wysyła to przy zapisie, bez UI. Trener na pulpicie dostaje martwą trójkę.

Ulepszenie: przed zapisem całego treningu (albo przy pierwszym zapisie dnia) pokazać 1–5 i notatkę, tak jak web.

### P1 — Wideo techniki

W module `:app` nie ma `video_url`. Trener zapisuje link w słowniku, zawodnik go nie widzi. Dociągnąć pole w schedule API i dać przycisk „Technika” przy ćwiczeniu (`TodayExerciseLog.kt` / `TodayPlanSection.kt`), Custom Tabs, tylko `https://`.

### P1 — Timer przerwy w tle

`ExerciseRestTimer.kt` żyje w Compose. Wyjście z ekranu, zgaszenie telefonu albo inna aplikacja gubi odliczanie. Na pomoście telefon często ląduje w kieszeni.

Ulepszenie: foreground service + powiadomienie z pozostałym czasem, pauza/wznów, ten sam sygnał co dziś (`signalRest`).

### P1 — Talerze przy serii

Kalkulator jest w Profilu (`plate-calculator`). Przy polu kg w `ExerciseSetCard.kt` powinna być ikona, która otwiera arkusz z talerzami na stronę (API `GET /plate-calculator` już jest).

### P1 — Pomiń całe ćwiczenie

Da się pominąć serię. Brakuje jednego tapa „Pomiń ćwiczenie”, który ustawia wszystkie serie na SKIPPED.

### P1 — Deep link przed logowaniem

`DeepLinkBus` konsumuje cel po wejściu w Home. Push otwarty na wylogowanym koncie może zgubić cel po zalogowaniu. Zapisać pending target i odtworzyć po auth.

### P2 — Widget

Plan na dziś i odliczanie do zawodów są. Dodać akcję „Zaloguj trening” z deep linkiem na Dziś.

### P2 — Mini-kalendarz treningów

Jest kalendarz obecności i kalendarz zawodów. Brakuje heatmapy dni z wpisem w dzienniku (Postępy albo Historia).

### P2 — Tempo / kompleksy z planu

Jeśli plan ma tempo albo uwagi techniczne, UI logowania pokazuje głównie serie, kg, przerwę. Wyciągnąć notatkę pozycji i tempo na kartę ćwiczenia, nie chować pod rozwinięciem.

### P2 — Konflikt offline

Komunikaty sync są pisane pod szkic planu trenera. Dla `KIND_LOG` dać tekst zawodnika: „Wpis czeka na wysłanie” / „Serwer ma nowszą wersję”.

### P2 — Race zapisu online+offline

`TodayViewModel.saveItem`: przy włączonym offline najpierw outbox, potem `createLog`. Przy szybkim retry warto mieć test i jedną ścieżkę idempotencji po `client_id`.

### P3 — Własne wideo próby

Po backendowym storage. Na razie wystarczy link.

## 3.2 Wygląd i UX na pomoście

### P1 — Profil jako ściana menu

`ProfileScreen.kt` to długa lista: historia, postępy, statystyki, starty, ważenie, osiągnięcia, ranking, zawody, raport, talerze, hasło, aktualizacja. Jedną ręką i spoconymi palcami trudno trafić.

Ulepszenie: grupy zwijane (Trening / Wyniki / Konto) przez istniejące `Collapsible`. Z Dziś dać skróty: Talerze, Historia, Obecność.

### P1 — Typografia

`ThemeSchemes.kt` ustawia `FontFamily.SansSerif` na wszystkich stylach. Aplikacja wygląda systemowo. Dodać font z latin-ext (np. jedna rodzina display do liczb kg i druga do tekstu). Liczby ciężaru powinny być największym elementem karty serii.

### P1 — Cele dotykowe

Stepery 2,5 kg są duże — dobrze. Outcome (Udana / Nieudana / Pominięta) i chipy „jak poprzednio” powinny mieć min. 48 dp i nie wymagać precyzyjnego scrolla poziomego.

### P2 — Motyw zawodnika

Domyślnie SYSTEM, trener startuje ciemno. Na sali jasny motyw z telefonu razi. Domyślnie ciemny, jasny jako wybór.

### P2 — Glass i fiolet

Styl Glass w `ThemeSchemes.kt` dokłada chłodny fiolet. Marka Slavii to czerwień (Android) / limonka (web). Poświatę Glass ograniczyć do akcentu marki.

### P2 — Puste stany

Są `MinimalEmptyState` i CTA „Wróć do treningu”. Wyrównać Ranking, Zawody, Skrzynkę do jednego wzorca.

### P2 — Dostępność

Część ikon ma `contentDescription = null`. Steppery są opisane; sync, PR i dzwonek powinny być czytelne dla TalkBack. Nie oznaczać jako dekoracji przycisków akcji.

### P2 — Feedback po serii

Po „Udana” pokazać duży wynik kg × powt. i od razu timer. Mniej szukania, czy zapis wszedł (stany IDLE/SAVING/SAVED już są — wyeksponować je).

### P2 — Dolny pasek przy klawiaturze

Pasek chowa się przy IME — dobrze. Sprawdzić, czy pole RPE nie chowa się pod klawiaturą na małych ekranach.

## 3.3 Jakość kodu zawodnika

- Stuby „Plik usunięty w 1.8.5” (`Screens.kt`, `Theme.kt`, `Auth.kt`, `Events.kt`, `Inbox.kt`, `Models.kt`, …) zaśmiecają drzewo. Usunąć.
- Martwy `shared/src/nofcm` po skasowaniu flavoru `nofcm`.
- Duże pliki: `TodayScreen`, `TodayViewModel`, `TodayPlanSection`, `ProfileScreen`. Dzielić dalej.
- Mało testów Compose; dodać test zapisu offline i deep linków.
- CrashReporter nie łapie ANR/native — na start wystarczy obecny uncaught + czytelny ekran „wyślij raport”.

---

# 4. Android — trener

Moduł `:trainer-app`, pakiet `pl.cksslavia.slavsztanga.trener`. Logowanie tylko coach/superadmin. Zakładki: Dzień, Zawodnicy, Plany, Zawody, Więcej. Brak NavHost — stan lokalny w `TrainerHome.kt`.

## 4.1 Funkcje

### P0 — Obecność na Dniu

`AttendanceActions` jest w `TrainerAthletesTab.kt` i na stronie Obecność (`TrainerMorePages.kt`). `TrainerDayTab.kt` pokazuje status i postęp, bez szybkiego oznaczenia. Na sali to pierwsza czynność po wejściu.

Ulepszenie: na karcie zawodnika dnia trzy duże stany (obecny / spóźniony / nieobecny) + „wszyscy obecni”. Deep link `ATTENDANCE` już istnieje — dodać skrót na belce Dnia.

### P0 — Obecność z innego dnia

`AttendancePage` i oznaczanie biorą `LocalDate.now(Europe/Warsaw)`. API przyjmuje datę. Trener poprawiający wczorajszą listę musi iść do weba.

### P1 — Nowy zawodnik z telefonu

Puste stany mówią wprost: „Dodaj zawodników w wersji webowej” (`TrainerDayTab.kt`, `TrainerAthletesTab.kt`). Na obozie albo przy nowej osobie na sali to blokada.

Ulepszenie: formularz jak web `/athletes/new` (imię, login, płeć, data urodzenia, kategoria, hasło tymczasowe) i pokazanie hasła raz, z możliwością skopiowania.

### P1 — Pulpit z datą i obciążeniem tygodnia

`TrainerApi.dashboard(date)` istnieje, UI zawsze bierze dziś. Web ma wybór daty i słupki `team_week_load`. Dodać pasek dni i miniwykres tygodnia na Dniu.

### P1 — Szybkie przypisanie planu z Dnia

CTA „Przypisz plan” skacze w zakładkę Plany. Na sali lepszy jest arkusz: ostatnie plany + szablon + data = dziś.

### P1 — Programy długoterminowe

Lista i realizacja są; tworzenie i publikacja są w webie (`PlanCreatorRoot.kt` mówi to wprost). Na start wystarczy na telefonie: podgląd tygodni, publikacja bloku, przesunięcie tygodnia. Pełny kreator może zostać w webie, ale copy nie powinno być jedyną drogą.

### P1 — Raport miesięczny w złym miejscu

`CoachStage2Section` w `shared/.../CoachStage2.kt` dokleja `MonthlyReportCard` i kalkulator talerzy pod progresją. W hubie Więcej pozycja nazywa się „Progresja / Propozycje ciężarów”. Raport i talerze zasługują na własne wiersze.

### P2 — Analityka okresowa

Web `/ranking` ma zakładki miesiąca, progresu, frekwencji i porównanie. Android trenera ma ranking Sinclair i sumę drużyny. Dociągnąć `/ranking/period`.

### P2 — Import / eksport i archiwum zbiorcze

Web ma `/transfer` i `/archive`. Na telefonie wystarczy eksport dziennika zawodnika i podgląd archiwum planów; pełny import CSV może zostać w webie.

### P2 — Wyszukiwanie globalne

Jest lokalny filtr zawodników i planów. Paleta jak ⌘K na webie przyspieszy skok do osoby w dniu zawodów.

### P2 — Start planu na zawodach

Zawodnik ma starty w karcie; osobnego panelu planu startu jak w web stage2 na Androidzie trenera brakuje. Przy zawodach trener i tak stoi przy pomoście — to P2 z dużym zyskiem w dniu startu.

### P2 — Tryb zawodnika

Web przełącza panel ↔ dziennik. Android trenera twardo filtruje role. Właściciel z podwójną rolą musi mieć drugą aplikację. Albo zostawić dwie apki i napisać to w profilu, albo dodać przełącznik „Mój dziennik” (większy zakres).

### P3 — Admin platformy w aplikacji trenera

Konta, flagi, audyt, Dev tools — zostawić w webie. Superadmin na telefonie potrzebuje co najwyżej maintenance off i listy crashy.

## 4.2 Wygląd i UX na sali

### P1 — Tryb „Sala” na Dniu

Dzień jest gęsty: prośby, sesje do potwierdzenia, miejsca, programy, alerty, lista. Na pomoście liczy się: ilu jest, kto nie zaczął, obecność, przypisz plan.

Ulepszenie: widok zwarty (4 liczby + lista z obecnością), reszta pod „Szczegóły dnia”. Domyślnie zwarty w godzinach treningu.

### P1 — Obecność: większe cele i kontrast

`AttendanceActions` powinny być pełnej szerokości, z kolorem success/warn/danger, nie małymi chipami. Stan „auto” z harmonogramu oznaczyć wyraźnie, żeby trener wiedział, co poprawia.

### P1 — Nested scroll osiągnięć

`TrainerMorePages.kt` linia ~186: `Box(Modifier.height(680.dp))` wewnątrz listy. To psuje przewijanie. Osiągnięcia powinny być zwykłą listą albo osobnym ekranem.

### P1 — Hub „Więcej”

Kategorie są czytelne. Poprawki:

- ikona zakładki „Więcej” nie powinna być Leaderboard (`TrainerHome.kt` importuje `Icons.Filled.Leaderboard`);
- Panel klubu i Grupy mają tę samą ikonę `Groups`;
- raport i talerze wyciągnąć z Progresji;
- „Obecność dziś” zmienić na „Obecność”, gdy dojdzie wybór daty.

### P2 — Chrome zawodów

`EventsScreen` ma inny układ niż pozostałe zakładki (bez tej samej belki). Ujednolicić TopAppBar i padding, żeby przełączanie Dzień ↔ Zawody nie zmieniało „ramy” aplikacji.

### P2 — Ciemny motyw

Domyślnie ciemny i splash `#0B0F14` — dobrze na salę. Utrzymać to; nie iść w jasny default.

### P2 — Typografia i karty

Wspólny `ThemeSchemes.kt` z SansSerif. Te same fonty co u zawodnika. Lokalne Card/Empty/Avatar w trainer-app przenieść do `:shared`, żeby obie apki nie rozjeżdżały się wizualnie.

### P2 — Widget trenera

W manifeście jest widget planu zawodnika. Dla trenera bardziej użyteczny byłby status sali: w trakcie / nieobecni / bez planu. Albo zdjąć widget z aplikacji trenera.

### P2 — Kreator planu jedną ręką

Edytor jest mocny (DnD, % rekordu, podgląd, offline). Na telefonie między seriami jest ciężki. Tryb „szybka korekta kg” z listy dnia, bez wchodzenia w pełny kreator.

### P2 — Empty states

Są i mają CTA. CTA nie powinno odsyłać do weba, gdy da się zrobić akcję na telefonie (zawodnik, obecność, plan).

## 4.3 Jakość kodu trenera

- Dwa klienty HTTP: `TrainerApi` i shared `SlavApi` — scalić modele, zostawić jedną warstwę.
- Nawigacja stanem zamiast Navigation Compose utrudnia deep linki i wstecz. Stopniowo przejść na NavHost jak w `:app`.
- Stuby `TrainerScreens.kt`, `PlanCreator.kt`.
- Duże pliki edytora (`PlanItemEditor`, `PlanEditorScreen`, ViewModel).
- Testy są dla `PlanEditorLogic` i harmonogramu; dodać test obecności z datą i przypisania offline.

---

# 5. Spójność między klientami

To nie jest piąta kategoria produktu, tylko lista rozjazdów, które użytkownik czuje jako „inna aplikacja”.

| Temat | Web | Android zawodnik | Android trener |
|---|---|---|---|
| Akcent | limonka `#d4f542` | czerwień Slavii | czerwień Slavii |
| Podpis | „Web trenera” zawsze | nazwa aplikacji | nazwa aplikacji |
| Historia serii | pełna | data + notatka | podgląd w karcie zawodnika |
| Samopoczucie | skala 1–5 przy końcu | stałe 3 | widzi to, co przyszło z API |
| Wideo ćwiczenia | w słowniku | brak | w słowniku, bez podglądu u zawodnika |
| Obecność innego dnia | tak | odczyt kalendarza | tylko dziś |
| Nowy zawodnik | tak | — | odsyła do weba |
| Programy | pełny kreator | karta programu | lista + realizacja |
| Ranking okresowy | tak | ranking bazowy | ranking bazowy |
| Raport PDF | osobna pozycja menu | Profil | schowany pod Progresją |
| Ustawienia konta | motyw w shellu | wygląd + profil | wygląd + profil |
| Offline | cache GET przy fladze | Room + kolejka | snapshot + kolejka planów |

Ulepszenie marki: jeden dokument tokenów (kolor, typografia, promienie, ruch). Web może zostać przy limonce jako „panel”, Android przy czerwieni jako „sala”, ale typografia, format dat `25.12.2026` i nazwy statusów powinny być te same.

Parity minimalna przed nowymi ficzerami:

1. Historia serii na Androidzie zawodnika = web.
2. Samopoczucie na Androidzie = web.
3. Wideo z planu na obu klientach zawodnika.
4. Obecność i data pulpitu na Androidzie trenera = web.
5. Etykiety trybu w webie zgodne z rolą.

---

# 6. Czego świadomie nie ruszać w pierwszej kolejności

- Publiczna rejestracja i billing — platforma jest zamknięta.
- iOS — web na iPhonie zostaje fallbackiem; najpierw dopracować ten fallback (Dziś, historia, daty, podpis trybu).
- Web Push — wyłączony decyzją właściciela; skrzynka + Android FCM wystarczą, o ile karta weba jest otwarta na treningu. Ewentualnie wrócić do tematu, jeśli trener pracuje tylko w przeglądarce i przegapia zgłoszenia.
- Pełny czat, analiza wideo, żywienie, sen, HRV — po domknięciu dziennika i sali.
- Przepisanie dual-DB — SQLite w dev jest wygodny; wystarczy kontrola dryfu w CI.

---

# 7. Kolejność wdrożenia

## Fala A — porządki i pomyłki (kilka dni)

1. Usunąć `/readiness`.
2. Poprawić „Web trenera” per tryb.
3. Strażnik tras per tryb.
4. `PremiumDatePicker` zamiast `type="date"`.
5. Historia serii na Androidzie zawodnika.
6. UI samopoczucia na Androidzie zawodnika.
7. Obecność na Dniu trenera + wybór daty.
8. Zaktualizować OpenAPI i `ARCHITEKTURA.md`.
9. Usunąć stuby Androida 1.8.5.

## Fala B — sala i pomost (1–2 tygodnie)

1. Timer przerwy w tle.
2. Talerze przy serii.
3. Wideo techniki u zawodnika (API schedule + oba klienty).
4. Profil zawodnika w grupach + skróty z Dziś.
5. Tryb „Sala” na Dniu trenera.
6. Nowy zawodnik z aplikacji trenera.
7. Raport i talerze poza „Progresją”.
8. Pulpit weba odświeżany w oknie treningu.
9. Obecność „wszyscy obecni” w webie i na Androidzie.
10. Grupowanie powiadomień o osiągnięciach.

## Fala C — jakość platformy

1. N+1 alertów i listy logów.
2. Paginacja kursorowa.
3. Indeksy `log_sets(exercise_id)` i audytu.
4. Job czyszczenia refresh tokenów.
5. Testy programów, PDF, E2E weba.
6. Font marki na webie i Androidzie.
7. Wspólny design system `:shared` dla obu apek.
8. Backup poza VM.

## Fala D — nowe możliwości

1. Analityka RPE / obciążenia.
2. Kontuzje i limity.
3. Eksport paczki zawodnika.
4. Plan startu na Androidzie trenera w dniu zawodów.
5. Programy: publikacja i przesunięcie tygodnia z telefonu.
6. Storage wideo prób — tylko jeśli klub tego chce.

---

# 8. Pliki, od których zacząć

**Backend:** `docs/openapi.yaml`, `backend/src/routes/training/alerts.rs`, `backend/src/routes/training/logs.rs`, `backend/src/routes/stage2/progression.rs`, `backend/src/routes/transfer/import_parse.rs`, `backend/migrations/`, `docs/ARCHITEKTURA.md`.

**Web:** `app/(panel)/readiness/page.tsx`, `components/shell/main.tsx`, `components/shell/nav.tsx`, `components/coach/dashboard.tsx`, `components/coach/attendance.tsx`, `components/plans-hub.tsx`, `components/plan-editor/editor.tsx`, `components/date-picker.tsx`, `components/today/screen.tsx`, `components/journal/notifications.tsx`, `app/globals.css`, `app/layout.tsx`.

**Android zawodnik:** `app/.../TodayViewModel.kt`, `TodayExerciseLog.kt`, `ExerciseRestTimer.kt`, `ExerciseSetCard.kt`, `ListViewModel.kt`, `ProfileScreen.kt`, `HomeScreen.kt`, `shared/.../ThemeSchemes.kt`, `shared/.../push/DeepLink.kt`, `shared/.../data/SyncWorker.kt`.

**Android trener:** `trener/TrainerDayTab.kt`, `TrainerAthletesTab.kt`, `TrainerMoreTab.kt`, `TrainerMorePages.kt`, `TrainerHome.kt`, `PlanCreatorRoot.kt`, `shared/.../CoachStage2.kt`, `trainer-app/.../AndroidManifest.xml`.

---

Koniec przeglądu. Jeśli mam wdrażać, zacząłbym od Fali A: to krótkie poprawki z natychmiast widocznym efektem na webie i na obu telefonach.
