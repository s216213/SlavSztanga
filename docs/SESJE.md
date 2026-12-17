# Sesje i miejsce treningu (Etap A, 1.1.0)

Każde przypisanie planu jest sesją z miejscem, godziną i typem — scenariusz
3× klub + 3× siłownia publiczna działa w backendzie, webie i obu aplikacjach.

## Model

- `plan_assignments`: `location_type` (`club` / `public_gym` / `home` /
  `other` + `location_name`), `session_type` (`club` / `additional` /
  `own` / `recovery`), `starts_at_time` (HH:MM), `source`
  (`coach` / `athlete` / `template` / `program`), `confirmation_status`
  (`confirmed` / `pending` / `rejected`), `created_by`.
- `workout_logs`: snapshot miejsca/typu/godziny + `title` (domyślnie
  z sesji planu, można nadpisać przy zapisie wpisu).
- `week_template_days`: kilka sesji tego samego dnia, każda z własnym
  miejscem/typem/godziną. `week_template_applications` rejestruje
  zastosowanie szablonu (anty-duplikat tygodnia).
- `attendance`: oznaczenie per sesja (`assignment_id` + snapshot miejsca)
  albo dzienne jak dotychczas (`assignment_id = null`) — wstecznie zgodne.
- Migracja `011_sessions.sql` (PostgreSQL + SQLite).

## API

- `POST /plans/{id}/assign` — opcjonalnie `location_type`, `location_name`,
  `session_type`, `starts_at_time` (brak = klub 15:00-style domyślnie klub).
- `POST /week-templates/{id}/preview` `{week_start, weeks}` — podgląd dat
  1–16 tygodni bez zapisu.
- `POST /week-templates/{id}/assign` `{week_start, weeks: 1–16, ...}` —
  anty-duplikat per tydzień, odpowiedź `{assigned, weeks, skipped_weeks}`,
  **jedno** powiadomienie zbiorcze per zawodnik.
- `POST /sessions/own` — zawodnik dodaje własny trening (data, tytuł,
  miejsce, typ, godzina, ćwiczenia ze słownika). Pozaklubowy →
  `confirmation_status = pending` + powiadomienie personalne do trenera.
- `GET /sessions/pending` — trener: sesje do potwierdzenia.
- `PATCH /assignments/{id}/confirm` `{status: confirmed|rejected}` —
  powiadomienie personalne do zawodnika, audyt.
- `GET /sessions?from&to&location_type&session_type&athlete_id` — lista
  sesji z filtrami; zawodnik widzi plany trenera tylko w zakresie
  widoczności, własne sesje zawsze.
- `GET /stats/by-location?from&to&athlete_id` — frekwencja (zaplanowane /
  wykonane / obecność) i objętość kg osobno dla każdego miejsca.
- `GET /schedule` zwraca wszystkie sesje dnia z polami miejsca/typu/
  godziny/statusu, posortowane po godzinie.
- `PUT /attendance` — marka może mieć `assignment_id` (obecność per sesja).

## Klienci

- Web: wybór miejsca przy przypisywaniu planu i w szablonie tygodnia
  (wiersze sesji), przypisanie szablonu na N tygodni z podglądem dat,
  kalendarz sesji kolorami miejsca + filtry, frekwencja/objętość wg
  miejsca, potwierdzenia pozaklubowe (Plany + Pulpit), ekran Dziś ze
  wszystkimi sesjami dnia i „Dodaj własny trening".
- Android zawodnik: Dziś pokazuje wszystkie sesje dnia z badge
  miejsca/godziny, wybór wykonywanej sesji, „Dodaj własny trening"
  (miejsce + ćwiczenia ze słownika).
- Android trener: sesje pozaklubowe do potwierdzenia (Potwierdź/Odrzuć)
  i frekwencja/objętość wg miejsca na ekranie Dzień.
