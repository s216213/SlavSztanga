# Program miesięczny / wielomiesięczny (Etap B, 1.2.0)

Program (np. 12 tygodni) dla zawodnika albo grupy: bloki, tygodnie
z progresją, generowanie sesji z szablonu tygodnia, publikacja etapami
i operacje zbiorcze. Sesje programu mają miejsce/typ/godzinę z szablonu
(Etap A, patrz `docs/SESJE.md`).

## Model

- `programs`: nazwa, tygodnie 1–52, start w poniedziałek, zawodnik/grupa,
  szablon bazowy, status `draft/published/archived`, widoczność zawodnika
  `14_days` (sesje do 14 dni w przód) albo `block` (cały opublikowany blok).
- `program_blocks`: `accumulation` (akumulacja) / `intensification`
  (intensyfikacja) / `deload` / `competition` (start), zakres tygodni,
  cel, status `draft/published/cancelled`. Domyślny układ dla 12 tygodni:
  1–5 akumulacja, 6–10 intensyfikacja, 11 deload, 12 start.
- `program_weeks`: cel tygodnia i progresja względem planu bazowego:
  `percent_delta` (pkt proc. do obciążeń %), `kg_delta`, `sets_delta`,
  `reps_delta`, `deload_factor` (mnożnik, np. 0,7), `is_test` (sprawdzian).
  Domyślnie +2,5 pkt proc./tydzień, deload ×0,7 i −1 seria, ostatni
  tydzień sprawdzian +5 pkt proc.
- `plan_assignments.program_id / program_block_id / program_week_no` —
  powiązanie wygenerowanych kopii planów (`source = 'program'`).
- Migracja `012_programs.sql` (PostgreSQL + SQLite).

## API

- `POST /programs` — kreator (bloki i tygodnie opcjonalne, domyślne
  z układu powyżej), `GET /programs`, `GET/PATCH/DELETE /programs/{id}`.
- `POST /programs/{id}/generate` `{template_id?, publish?}` — kopie planów
  z szablonu z progresją tygodnia; anty-duplikat per zawodnik+tydzień
  (`skipped_weeks`); przy `publish` jedno powiadomienie zbiorcze.
- `POST /programs/{id}/publish` `{block_id?}` — publikacja etapami:
  jeden blok albo cały program; powiadomienie zbiorcze do zawodników.
- `POST /programs/{id}/shift-week` `{from_week, shift_weeks}` — przesuwa
  ten i późniejsze tygodnie o −4..+4 tygodni.
- `POST /programs/{id}/cancel-block` `{block_id}` — anuluje przyszły blok
  (przyszłe sesje do archiwum, historia zostaje).
- `POST /programs/{id}/change-location` — zmienia miejsce wszystkich sesji
  danego typu w programie.
- `GET /programs/{id}/realization` — trener: wykonane / pominięte /
  dodatkowe własne per tydzień i łącznie.
- `GET /programs/me/current` — zawodnik: blok, tydzień, cel, odliczanie
  do sprawdzianu (data widoczna też przed publikacją bloku startowego).
- Widoczność egzekwowana w `GET /schedule` i `GET /sessions`: sesje
  programu tylko z opublikowanego programu i bloku, wg `14_days`/`block`;
  własne sesje zawodnika zawsze, plany trenera wg `plan_visibility`.

## Klienci

- Web `/programs`: kreator (bloki, oś tygodni z edycją progresji, podgląd
  obciążenia), generowanie, publikacja etapami, operacje zbiorcze,
  realizacja; karta bieżącego programu na ekranie Dziś zawodnika.
- Android zawodnik: karta programu na Dziś (blok/tydzień/odliczanie).
- Android trener: realizacja opublikowanych programów na ekranie Dzień
  (wykonane/pominięte/dodatkowe).
