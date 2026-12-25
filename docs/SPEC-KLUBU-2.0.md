# Specyfikacja klubu 2.0 (backend + Android)

Zakres tego pakietu: tylko `android-app`, `backend`, `docs/ADR`.
Bez pushu, bez zmian `frontend-web`/`infra`/workflow, bez rozwijania
updatera APK.

## Plany: %/kg

- Obciążenie `kg` pokazuje się bez zmian.
- Obciążenie `percent` z rekordem bazowym: pełne kg, zawsze w górę.
- Obciążenie `percent` **bez rekordu**: zawodnik widzi sam procent
  (np. „80%”), nigdy wyliczone 0 kg; pole ciężaru do wpisania jest
  puste. Reguła: `club_spec::resolve_plan_load`.

## Obecność

- Automatyczne nieobecności z harmonogramu (tick + flaga
  `auto_absence`), ręczna edycja trenera, akcja „wszyscy obecni”.
- Normalizacja: spóźnienie tylko przy obecności, usprawiedliwienie
  tylko przy nieobecności — „wszyscy obecni” zawsze bez spóźnień.

## Sinclair i ranking

- Współczynniki cyklu **2025–2028** (mężczyźni A=0,700767819,
  B=201,159; kobiety A=0,674107991, B=163,918).
- Ranking: `GET /ranking?sort=sinclair` (domyślnie) albo
  `?sort=total` (dwubój); odpowiedź zawiera `sort` i `sinclair_cycle`.

## Rekordy: zgłoszenia i 9 oficjalnych bojów

Oficjalne boje: rwanie, podrzut, dwubój (pochodny — bez zgłoszeń),
przysiad tylny, przysiad przedni, martwy ciąg, zarzut, wybicie
podrzutowe, rwanie siłowe.

- `POST /records/submissions` — zgłoszenie (zawodnik własne,
  personel za swojego zawodnika); duplikat oczekujący = 409.
- `GET /records/submissions?athlete_id=&status=` — lista w zakresie
  aktora + katalog `official_lifts`.
- `POST /records/submissions/{id}/decision`
  `{decision: accepted|rejected, note?}` — tylko personel zawodnika;
  akceptacja wpisuje rekord transakcyjnie, odznaki i rekord klubu
  Sinclair liczą się po akceptacji. Powiadomienia obu stron.
- Flaga `record_submissions` wyłącza zgłoszenia i decyzje (403
  `feature_disabled`); lista historyczna zostaje czytelna.

## Zawody

- Widoczność: wszyscy zawodnicy trenera / grupa / wybrani; niewybrani
  nie widzą zawodów przed zgłoszeniem. Powiadomienia tylko do
  odbiorców wydarzenia.
- Wyjazd: trener ustawia godzinę/miejsce od T-7 do dnia zawodów
  (push obowiązkowy), a tick przypomina zgłoszonym codziennie
  **T-7..T-1** (dedup per dzień; flaga `departure_reminders`).
  Brak ustawionego wyjazdu też jest przypominany.
- Ważenia: punkty 14/7/1 dzień przed zawodami, jeden wpis masy
  (ważenie = masa ciała na dziś), status vs kategoria, przypomnienia
  tickiem (flaga `weigh_in_reminders`).

## Programowanie 1–12

- Bezpieczny zakres nowego programowania: **1–12 tygodni**
  (`club_spec::PROGRAM_WEEKS_SAFE`), bloki akumulacja/intensyfikacja/
  deload/start, progresja tygodniowa z clampami obciążeń
  (% 10–200, kg 0–500, serie/powtórzenia w zakresach).
- Backend świadomie nadal przyjmuje legacy do 52 tygodni, żeby
  istniejące programy i starsi klienci nie przestały działać;
  zawężenie walidacji do 12 byłoby breaking change i wymaga decyzji
  oraz parytetu weba.

## Android 2.0

- Design system `:shared` (ADR-001): tokeny `--ss-*`, One UI x M3
  Expressive, jasny/ciemny/systemowy, dynamiczna czcionka, puste
  stany, szkielety, wyszukiwanie bez ogonków.
- Propozycja 14: długie przytrzymanie = szybkie akcje (karta
  zawodnika u trenera: profil / obecny / usprawiedliwiony).
- Propozycja 15: widżet plan + obecność/seria (flaga
  `widget_attendance`).
- Onboarding po pierwszym zalogowaniu (osobny dla ról, za flagą).
- Szablony tygodni: istniejący kreator trenera (bez zmian kontraktu).
- Tryb zawodów bez talerzy w planie startu (przełącznik za flagą
  `competition_mode`); widok z talerzami zostaje domyślny.
