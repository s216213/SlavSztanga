# SlavSztanga 2.0 — web (One UI x M3 Expressive)

Zakres wdrożony wyłącznie w `frontend-web` (+ tokeny i ta dokumentacja).
Bez zmian backendu, Androida i infra; funkcje i nazwy zachowane (parytet).

## Co jest nowe

- **Tokeny `--ss-*`** — `frontend-web/design/tokens.css`, opis w
  `frontend-web/design/README.md`. Legacy zmienne są aliasami tokenów.
- **Motyw jasny/ciemny/systemowy (26)** — ustawienia konta i przełącznik
  w nagłówku; systemowy przez `prefers-color-scheme`, bez migotania przy starcie.
- **Karty tylko gdzie trzeba, listy grupowane (22)** — `GroupedList`/`GroupRow`;
  zastosowane m.in. w ustawieniach, rekordach, wynikach wyszukiwania i zawodach.
- **Ikony jeden styl 24 (24)** — siatka 24×24, obrys 1,8 dla całego zestawu.
- **Czcionka dynamiczna (27)** — Mała/Standardowa/Duża/Bardzo duża w ustawieniach.
- **Puste stany premium (29) z akcją (7)** — wspólny `Empty` z ikoną i CTA;
  uzupełnione akcje w pustych stanach, które ich nie miały.
- **Szkielety (30)** — `Pending` w kształcie listy grupowanej,
  `SkeletonList`/`SkeletonCards` w `components/premium.tsx`.
- **Onboarding 60 s (1)** — trzy kroki przy pierwszym wejściu na konto
  (osobno trener/zawodnik), pomijalny, do ponownego pokazania z ustawień.
- **Szybkie wyszukiwanie (9)** — paleta ⌘K istniała; wyniki `/search`
  pokazywane teraz jako listy grupowane.
- **Szablony tygodni Pn/Śr/Pt (11)** — backend `/week-templates` już wspierał;
  dodany szybki układ Pn/Śr/Pt 15:00 jednym kliknięciem w hubie planów.
- **Tryb zawodów — dzień startu bez talerzy (12)** — w planie startu:
  automatycznie w dniu zawodów (Europe/Warsaw), przełączalny ręcznie;
  tylko kolejność i ciężary podejść dużym drukiem, bez wizualizacji talerzy.
- **Wygląd wybrany 4–10:**
  - 4 plany hub — istniał (dzień/biblioteka/szablony/kopiowanie), bez regresji;
  - 5 zawodnicy karty — istniały, dostrojone do tokenów;
  - 6 ranking podium + przełącznik — podium istniało, dodany przełącznik
    miary Sinclair / Dwubój (kg) dla podium i listy;
  - 7 zawody zakładki — nowe: Nadchodzące / Kalendarz / Minione;
  - 8 powiadomienia grupowane — istniały (grupy po dniach), bez regresji;
  - 9 profil oficjalne rekordy — rekordy podzielone na oficjalne boje
    (rwanie/podrzut/dwubój + Sinclair) i treningowe, jako listy grupowane.
    Uwaga: backend nie ma flagi „oficjalny/zweryfikowany”, więc sekcja
    oznacza boje dwuboju, nie weryfikację sędziowską;
  - 10 ustawienia One UI — Konto i ustawienia jako listy grupowane,
    zmiana hasła w modalu.

## Świadomie bez zmian

Backend, Android, infra, wersja platformy i changelog wydania — podbicie
wersji należy do finału wydania, nie do tego pakietu wyglądu.
