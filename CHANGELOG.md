# Changelog SlavSztanga

Zmiany w kolejnych wydaniach platformy. Sekcja bieżącej wersji trafia
automatycznie do opisu GitHub Release (a stamtąd do aplikacji mobilnych),
jeśli workflow `release.yml` ma fragment wycinający sekcję — patrz
`docs/RELEASE-CHANGELOG.md`.

Format sekcji: `## X.Y.Z — RRRR-MM-DD`, pod nią lista zmian po polsku,
pisana dla trenerów i zawodników, nie językiem commitów.

## 1.8.5 — 2026-12-24

### BREAKING CHANGES

- Usunięta gotowość na dziś i check-iny wraz z danymi: endpointy
  gotowości i zgłoszeń samopoczucia znikają, tabela check-inów
  jest kasowana migracją, stare powiadomienia gotowości usunięte.
  Starsze aplikacje stracą te ekrany po aktualizacji.
- Migracje bazy 020–026 (gotowość, slug zawodnika, harmonogram
  i automatyczne nieobecności, ukryte konto, flagi funkcji).
- Linki zawodników mają nazwę zamiast UUID
  (stare linki z UUID nadal działają i przekierowują).
- Archiwum samo usuwa pozycje po 30 dniach.
- Zachowaniem klientów steruje system flag funkcji z serwera.

- Usunięto gotowość na dziś i codzienne check-iny (sen, ból, zmęczenie)
  z całej platformy: web, obie aplikacje i backend. Znikają też alerty
  gotowości, zgłoszenia samopoczucia do trenera i sekcja gotowości
  w podsumowaniu tygodnia oraz raporcie miesięcznym.
- Dev tools superadmina i system flag funkcji: zachowanie
  platformy sterowane z serwera bez aktualizacji aplikacji,
  tryb konserwacji, ręczne zadania i inspekcja kont.
- Historia startów zawodnika (też sprzed platformy, uzupełniana
  przez trenera), statystyki i wykresy: Sinclair, dwubój,
  obecność, objętość i rekordy.
- Ważenie przed zawodami: przypomnienia 14, 7 i 1 dzień przed,
  masa zawodnika względem kategorii u trenera.
- Minimalizm: jeden główny przycisk Trenuj, szybkie logowanie
  serii w arkuszu, puste stany z jedną akcją.
- Ranking w webie przeprojektowany: podium top 3, tabela
  Sinclair z medalami i suma ekipy. Plany długoterminowe
  czytelniejsze na telefonie, bez poziomego przewijania.
  Panel klubu odświeżony na telefon i desktop, import/eksport
  wreszcie responsywny na telefonie, osiągnięcia odświeżone.
- Szybsze i mniejsze wydania: optymalizacja kompilacji
  backendu, weba i aplikacji Android.
- Aplikacje Android z parytetem weba: ranking z podium,
  słownik i plany u trenera, szybkie logowanie serii
  i motywacja (streak, rekordy) u zawodnika.
- Motyw Glass UI w aplikacjach Android wreszcie widać:
  półprzezroczyste karty, gradient z akcentem, świetlne
  obramowania i szklany dolny pasek (nadal opcjonalny).
- Archiwum samo usuwa rzeczy po 30 dniach, a superadmin
  może usunąć wszystko z Archiwum jednym przyciskiem.
- Formularze w webie (słownik, harmonogram, ukrycie konta
  i inne) otwierają się w oknach modalnych zamiast zajmować
  miejsce na stronie.
- Superadmin może ukryć konto (np. testowe): nie widnieje
  na listach, w rankingu ani statystykach dla innych, a jego
  powiadomienia do innych są wyłączone; samo konto działa normalnie.
- Automatyczne nieobecności: trener ustala harmonogram
  treningów klubu/grupy (web i aplikacja trenera), a platforma
  sama oznacza nieobecność kilka godzin po treningu, jeśli
  zawodnik nie ma raportu obecności ani treningu. Trener może
  ją potem edytować i dostaje jedno zbiorcze powiadomienie.
- Podgląd zawodnika u trenera przeprojektowany: rekordy
  i Sinclair w nagłówku, forma, heatmapa obecności, plan,
  historia i akcje trenera w jednym miejscu.
- Linki zawodników w webie mają nazwę zamiast UUID,
  np. /athletes/jakub-gawron; stare linki z UUID nadal działają.
- Słownik ćwiczeń w webie: pełne dodawanie, edycja i usuwanie
  z tagami partii mięśniowych; ćwiczenia używanego w planach
  lub dzienniku nie da się usunąć — platforma podpowie archiwizację.
- Strona Plany w webie podzielona na dwie zakładki: Treningi
  jednodniowe (plany dnia, przypisania, kreator) i Plany
  długoterminowe (programy i bloki).
- Powiadomienia w webie przeprojektowane: grupowanie Dziś/Wczoraj/
  Wcześniejsze, ikony i kolory per typ, badge roli Zawodnik/Trener,
  filtr z licznikami, względny czas i usuwanie z Cofnij.

## 1.7.0 — 2026-12-23

- Powiadomienia rozdzielone względem roli: trenerskie trafiają tylko do
  aplikacji trenera, zawodnicze tylko do aplikacji zawodnika (skrzynka,
  licznik i push). W webie skrzynka ma filtr Wszystkie/Zawodnik/Trener.

## 1.6.9 — 2026-12-22

- Powiadomienie o nowym rekordzie Sinclair klubu dla trenera
  i zawodników klubu, gdy wpisany rekord pobija dotychczasowy.
- Podsumowanie tygodnia dla trenera w poniedziałek rano:
  treningi, opuszczenia, gotowość i nowe rekordy; widok
  w webie i aplikacji trenera.
- Trener może wyciszyć powiadomienia od wybranego zawodnika
  (web i aplikacja trenera).
- Suma punktów Sinclair całej ekipy trenera z listą wkładów
  (web i aplikacja trenera).

## 1.6.8 — 2026-12-22

- Plan startu na zawodach bez planu rozgrzewki: zostają tylko
  próby deklarowane (maks. 3 na bój) z talerzami. Rozgrzewkę
  planuje się dynamicznie na zawodach.

## 1.6.7 — 2026-12-22

- Aplikacje z Google Play (zawodnik i trener): gdy serwer zgłosi nowszą
  wersję, okno aktualizacji otwiera kartę aplikacji w Sklepie Play.
  Ręczne „Sprawdź aktualizację” też kieruje do Play albo potwierdza,
  że masz najnowszą wersję. Wariant GitHub zostaje bez zmian.

## 1.6.6 — 2026-12-22

- R8 włączony ponownie w obu aplikacjach (minify + shrink resources)
  z keep rules dla modeli Gson; aplikacje znacznie mniejsze.

## 1.6.5 — 2026-12-22

- Naprawa crasha ekranu powiadomień przy powiadomieniach starszych
  niż wczoraj (formatowanie daty z godziną).

## 1.6.4 — 2026-12-22

- Naprawa sekcji raportów awarii w Dev tools („Błąd serwera"):
  typy kolumn crash_reports zgodne z PostgreSQL.

## 1.6.3 — 2026-12-21

- Naprawa crasha aplikacji trenera przy otwieraniu powiadomień
  (dzwonek i powiadomienia systemowe): nawigacja bez wczesnych
  returnów w kompozycji ekranu głównego trenera.

## 1.6.2 — 2026-12-21

- Hotfix: R8 wyłączony w obu aplikacjach (crash ekranu powiadomień
  i błędy trenera po włączeniu minify w 1.6.0). Wróci po naprawie
  keep rules i teście na telefonie.

## 1.6.1 — 2026-12-21

- Naprawa aplikacji trenera po R8: modele danych trenera i UI chronione
  przed obfuskacją (Gson czyta je po nazwach pól) — koniec błędów
  „brak połączenia z serwerem" i crashy na ekranach trenera.

## 1.6.0 — 2026-12-21

- Pakiet użyteczności: karta aktywnego planu z przyciskiem Trenuj, plan dnia
  w sekcjach Rozgrzewka/Trening główny, tryb skupienia na jednym ćwiczeniu
  (Poprzednie/Następne, chipsy serii, RIR, poprzedni wynik), timer przerwy
  jako wielki okrąg ze stanem końca przerwy, celebracja rekordu, cel masy
  ciała z wykresem, zakresami i prognozą — apka zawodnika i web.
- Kody Androida z wersji: 1.6.0 = 106000.

## 1.5.9 — 2026-12-21

- Android: usunięty wariant nofcm (zostają GitHub fcm i Play), tokeny sesji
  w EncryptedSharedPreferences z migracją istniejącej sesji, R8 (minify +
  shrink resources) w release, release bez keystore pada czytelnym błędem,
  duplikaty material-icons-extended usunięte, ksp.incremental włączone.
- CI: concurrency z anulowaniem, job Android tylko przy zmianach Androida
  lub wersji, Release buduje równolegle z CI i publikuje po zielonym CI.

## 1.5.8 — 2026-12-21

- Ranking bez N+1: rekordy i masa ciała zawodników pobierane zapytaniami
  zbiorczymi, uprawnienia sprawdzane w pamięci na tych samych regułach.
- Logowanie: brak konta też wykonuje weryfikację Argon2 na atrapie hasha
  (koniec timing oracle), a limit logowania w Redis ustawia TTL atomowo
  skryptem Lua — klucz bez TTL jest niemożliwy.
- WebSocket weba łączy się jednorazowym ticketem (30 s) zamiast access
  tokenu w URL; CORS dopuszcza nagłówek x-view-as dla podglądu zawodnika.
- Wyszukiwanie na SQLite odwzorowuje ILIKE przez lower() po obu stronach.
- Kody błędów validation/rate_limited w JSON, crash reporter weba używa
  origin API, eksport admina przez wspólny klient pobierania, usunięta
  martwa kopia RankingScreen z journal.tsx.

## 1.5.7 — 2026-12-21

- Publiczna strona usuwania konta `/delete-account` (wymóg Google Play):
  kroki zgłoszenia prośby, zakres usuwanych danych i okresy
  przechowywania kopii zapasowych. Link dodany też do polityki
  prywatności.

## 1.5.6 — 2026-12-21

- Wydania GitHub zawierają teraz także pakiety AAB wariantu Google Play
  (zawodnik i trener) oraz prawdziwy opis zmian z tego pliku zamiast
  szablonu. Konto dewelopera Google Play zweryfikowane — przygotowanie
  do testów zamkniętych.

## 1.5.5 — 2026-12-20

- Naprawiony „Błąd serwera” w panelu planu startu na stronie zawodów:
  zawodnik bez rekordu i bez zaliczonych serii dostaje teraz podpowiedź
  „wpisz próby ręcznie” zamiast błędu 500.

## 1.5.4 — 2026-12-20

- Logi backendu w panelu admina pokazują teraz przyczynę błędów 5xx
  (np. komunikat SQL), żeby dało się diagnozować awarie bez dostępu
  do maszyny. Użytkownicy nadal widzą tylko „Błąd serwera”.

## 1.5.3 — 2026-12-20

- Szybsze wdrożenia: kompilacja backendu i weba na maszynie korzysta
  z cache zależności między deployami, kontekst budowania obrazów
  nie wysyła już całego repozytorium.

## 1.5.2 — 2026-12-20

- Naprawiony lewy pasek nawigacji w wersji webowej: na szerokim ekranie
  nie nakładają się już dwa menu, etykiety są w całości widoczne.

## 1.5.1 — 2026-12-20

- Poprawki stabilności testów backendu (bez zmian widocznych dla
  użytkowników).

## 1.5.0 — 2026-12-18

- Przygotowanie aplikacji do Google Play: osobny wariant sklepowym
  (aktualizacje przez Google Play), polityka prywatności pod adresem
  `/privacy`, target Android 36.
- Wariant GitHub bez zmian: aktualizacje z GitHub Releases działają
  jak dotychczas.
