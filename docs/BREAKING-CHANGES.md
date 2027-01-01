# Polityka breaking changes SlavSztangi

Przy ogromnych zmianach obowiązuje polityka jak w poważnych projektach:
zmiana łamiąca zgodność jest jawnie oznaczona, opisana i wersjonowana,
a nie przemycana w zwykłym wydaniu.

## Co jest breaking change

- usunięcie funkcji, ekranu, endpointu API albo pola w odpowiedziach API,
- zmiana znaczenia istniejących danych lub formatu (np. linków),
- migracja bazy usuwająca tabele/kolumny lub dane,
- zmiana wymagająca nowej wersji aplikacji mobilnej (min version code),
- zmiana zachowania, na którym polegają użytkownicy (np. powiadomienia).

## Zasady

1. Wydanie z breaking changes dostaje sekcję **BREAKING CHANGES**
   w `CHANGELOG.md` (trafia do GitHub Release i aplikacji), z listą:
   co znika/zmienia się, migracje, co użytkownik ma zrobić.
2. Numer wersji rośnie wyraźnie (minor lub major), nie jako patch.
3. Migracje bazy są jednokierunkowe i opisane; dane usuwane przez
   migrację są nazwane wprost.
4. Stare linki i deep linki zachowują kompatybilność tam, gdzie to
   możliwe (np. UUID zawodnika obok sluga); jeśli nie, jest to
   wymienione w sekcji BREAKING CHANGES.
5. Nowe funkcje wdrażane są flagami funkcji (feature flags) zamiast
   wymuszać aktualizację Androida — poza przypadkami, gdy kod
   aplikacji musi się zmienić (nowy ekran, uprawnienie, format danych).
   Flagi opisuje `docs/FLAGI.md`.
6. Minimalizm interfejsu: mało elementów na stronie/ekranie, funkcje
   rozszerzane przez modale, arkusze i dodatkowe menu, nie przez
   dokładanie kolejnych sekcji.

## 1.10.0 — breaking changes

- Usunięte RIR i RPE: pola znikają z dziennika, planów, eksportu i odpowiedzi API. Migracja 040 kasuje kolumny `rir` i `rpe` z `log_sets`. Stare wartości nie są zachowywane.

## 1.8.5 — breaking changes

- Usunięta gotowość na dziś i check-iny: endpointy `/readiness/*`
  i `POST /messages/wellbeing` znikają, tabela `readiness_checkins`
  jest kasowana migracją 020, powiadomienia `readiness_alert`
  i `wellbeing` są usuwane.
- Migracje 020–024: usunięcie gotowości, slug zawodnika, harmonogram
  i automatyczne nieobecności, ukryte konto, flagi funkcji.
- Linki zawodników mają slug (`/athletes/jakub-gawron`); stare linki
  z UUID działają i przekierowują.
- Archiwum samo usuwa pozycje po 30 dniach.
- System flag funkcji steruje zachowaniem klientów z serwera.

## Checklista wydania breaking

1. Sekcja **BREAKING CHANGES** w `CHANGELOG.md`, sedno w pierwszych
   ~450 znakach (limit notatek Google Play: 500 znaków).
2. Minor/major w górę, kody Androida z wzoru wersji; `min_*` podnieś
   tylko, gdy stare aplikacje faktycznie przestają działać — starsza
   aplikacja dostaje komunikat wymaganej aktualizacji z `/health`.
3. Migracje jednokierunkowe, usuwane dane nazwane wprost; deploy robi
   backup przed migracją (`docs/OPERACJE.md`), a rollback kodu nie
   cofa schematu — przy niezgodności wstecznej planem jest restore
   z backupu, nie sam stary SHA.
4. Usunięte funkcje znikają też z dokumentacji sklepowej i API
   w tym samym wydaniu (przykład: gotowość/check-iny w 1.8.5,
   rozgrzewka planu startu w 1.8.8) — opis w Google Play nie może
   obiecywać funkcji, której nie ma.
5. Do Google Play idzie tylko aplikacja zawodnika; breaking change
   w aplikacji trenera ogłaszaj w GitHub Release, nie w Play.
