# ADR-002: Specyfikacja klubu — reguły w module domenowym, zgłoszenia rekordów

Status: przyjęty.

## Kontekst

Reguły klubu (obciążenia %/kg, obecność, Sinclair, ranking, zawody,
ważenia, programowanie) były rozproszone po trasach. Rekord zawodnik
mógł wpisać od razu, bez akceptacji trenera.

## Decyzja

- Czyste reguły żyją w `backend/src/club_spec.rs` i są testowane
  jednostkowo; trasy/ticki tylko je wołają:
  - plan % bez rekordu bazowego pokazuje sam procent, nigdy 0 kg;
    procent z rekordem = pełne kg w górę; kg bez zmian,
  - obecność: spóźnienie tylko przy obecności, usprawiedliwienie
    tylko przy nieobecności („wszyscy obecni” czyści oba),
  - Sinclair: współczynniki cyklu 2025–2028, brak masy/płci/dwuboju
    = brak wyniku (nie zero),
  - ranking sortowany `?sort=sinclair|total` (domyślnie Sinclair),
  - przypomnienia wyjazdu codziennie T-7..T-1, ważenia 14/7/1,
  - programowanie: bezpieczny zakres 1–12 tygodni; backend nadal
    przyjmuje legacy do 52 (brak breaking change dla istniejących
    programów i starszych klientów).
- Dziewięć oficjalnych bojów: rwanie, podrzut, dwubój (pochodny),
  przysiad tylny, przysiad przedni, martwy ciąg, zarzut, wybicie
  podrzutowe, rwanie siłowe. Migracja 033 rozszerza check
  `personal_records.lift` (PG i SQLite).
- Zgłoszenia rekordów (`record_submissions`, migracja 033): zawodnik
  zgłasza, trener akceptuje/odrzuca; dopiero akceptacja wpisuje
  `personal_records` w tej samej transakcji co decyzję. Powiadomienia
  do trenera i zawodnika. Flaga `record_submissions`.
- Wyjazd na zawody: ustawienie w oknie T-7..dzień zawodów jak dotąd,
  plus codzienny tick przypomnień T-7..T-1 z dedupem
  `departure_reminder_sent`; flaga `departure_reminders`.

## Konsekwencje

- Stare aplikacje (min 108005) działają bez zmian: nowe endpointy i
  pola są addytywne, ranking bez parametru zachowuje kolejność.
- Web nie był ruszany; zgłoszenia rekordów i sortowanie rankingu
  wymagają osobnego podpięcia UI weba dla pełnego parytetu.
