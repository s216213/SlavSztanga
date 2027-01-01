# Changelog SlavSztanga

Zmiany w kolejnych wydaniach platformy. Sekcja bieżącej wersji trafia
automatycznie do opisu GitHub Release (a stamtąd do aplikacji mobilnych),
jeśli workflow `release.yml` ma fragment wycinający sekcję — patrz
`docs/RELEASE-CHANGELOG.md`.

Format sekcji: `## X.Y.Z — RRRR-MM-DD`, pod nią lista zmian po polsku,
pisana dla trenerów i zawodników, nie językiem commitów.

## 1.10.0 — 2027-01-01

- Nowy, spójny wygląd weba oraz aplikacji zawodnika i trenera.
- Plan dnia zawodnika i tworzenie planów u trenera są czytelniejsze.
- Dolny pasek nie nachodzi na treść; etykiety i chipy nie ucinają się.

**BREAKING CHANGES**
- Usunięte RIR i RPE z treningu, planów, eksportu i API. Migracja 040 kasuje kolumny `rir` i `rpe` z serii.

## 1.9.52 — 2026-12-29

- Naprawiona strona Plany w aplikacji trenera: zakładki Dzień/Bloki/Szablony i przycisk „+ Plan” nie nakładają się już na siebie.
- Deploy buduje obrazy raz, staging używa tych samych obrazów — koniec wyścigu tagów przy wdrażaniu.

## 1.9.51 — 2026-12-28

- Multi-role kont: jedno konto może mieć kilka ról naraz (superadmin, trener, zawodnik). Superadmin loguje się do aplikacji trenera jak trener.
- Superadmin w webie (Użytkownicy) nadaje, edytuje i usuwa role konta checkboxami, także przy tworzeniu konta. Własnej roli superadmina nie można sobie odebrać, a superadmin zawsze ma też rolę trenera.
- Aplikacja zawodnika wymaga roli zawodnika, aplikacja trenera roli trenera albo superadmina. Migracja 039 dodaje zestaw ról kont.

## 1.9.50 — 2026-12-27

Audyt 1-9: naprawione bindy SQL i lista sesji/zgłoszeń, Dziś nie nadpisuje zapisanego treningu, rekordy i zgłoszenia domknięte, trasy weba bez martwych linków, Android: jeden nagłówek, wstecz, offline per konto, edycja rekordów, backup/deploy po SHA, dokumentacja Play i API aktualne, zwijanie sekcji jawne i błędy zamiast pustych stanów.

## 1.9.49 — 2026-12-27

- Sprzątanie układów (makiety 01–07): web trenera max 6 pozycji nawigacji z „Więcej”, pulpit z jedną kolejką „Do zrobienia”, segment Plany Dzień/Bloki, filtry zawodników Moi/Cały klub/Bez rekordu, wydarzenie w modalu, ranking bez dublowania podium, profil z wynikiem/Sinclair i motywem jasny/ciemny/systemowy + kolorem akcentu.
- Android: zawodnik 4 zakładki (Dziś/Rekordy/Zawody/Profil, powiadomienia dzwonkiem), trener kolejka „Do zrobienia”, filtry zawodników, Plany Dzień/Bloki/Szablony i jeden „+ Plan”. Serie: Udana/Nieudana/Pominięta ze stepperami.
- BREAKING: usunięty timer przerwy między seriami (web, Android, backend, flaga) — po serii od razu następna. Migracja 037 usuwa kolumnę rest_seconds; stara kolumna przerwy w imporcie jest ignorowana.

## 1.9.48 — 2026-12-27

- Usuwanie rekordów na stałe w webie oraz apkach zawodnika i trenera, z potwierdzeniem. Archiwizacja rekordu w webie zostaje bez zmian.

## 1.9.47 — 2026-12-27

- Naprawione Rekordy, Statystyki i Historia zawodnika w webie trenera — nie przekierowują już na pulpit.
- Trener edytuje stare rekordy zawodników w webie i apce trenera (ciężar i data).

## 1.9.46 — 2026-12-27

- Kalkulator Sinclair w webie i obu apkach Android: płeć, masa, rwanie/podrzut albo dwubój, scenariusze co-jeśli.
- Treningi dodatkowe zawodników poza planami, strona dodatkowych treningów dla trenera.
- Mieszane serie kg i % oraz osobne powtórzenia każdej serii.
- Usunięty kalkulator talerzy i Glass UI. Premium motywy, nawigacja i komponenty web i Android. Trener uzupełnia rekordy zawodników w webie i apce.

## 1.9.45 — 2026-12-26

- Apka trenera: osobny ciężar każdej serii w planie, w kg albo % rekordu.

## 1.9.4 — 2026-12-26

- Naprawiony przycisk Utwórz plan na /plans.
- Frekwencja: edycja wstecz i status Nieoznaczona, także gdy nie było treningu.

## 1.9.3 — 2026-12-26

- Nowy wygląd Figma 2026: krem, czerń i czerwień, duże promienie, pigułkowa nawigacja, web desktop i mobile, Android mobile.
- Onboarding 3 kroki i zgłoszenia rekordów do akceptacji trenera.
- Superadmin tylko w webie. Ukryte konto całkowicie niewidoczne dla innych.

## 1.9.1 — 2026-12-25

- Zawodnik może być w kilku grupach naraz (cały klub, kategoria wagowa, grupa wiekowa): wybór chipsami w webie i apce trenera, chipsy w profilu i rankingu.
- Plany, programy, wydarzenia, wiadomości i harmonogram obejmują każdą grupę zawodnika, bez duplikatów.
- Naprawiony kalendarz sesji w Planach: karty nie nachodzą na sąsiednie dni.
- Starsze apki od 1.8.5 widzą grupę główną.

## 1.9.0 — 2026-12-25

- Historia w apce zawodnika pokazuje serie: kg, powtórzenia, RPE i pominięcia.
- Trener oznacza obecność na Dniu, zmienia datę i ustawia wszystkich obecnych.
- Nowy zawodnik z apki trenera; szybkie przypisanie planu z Dnia i pulpitu.
- Web: konto, strażnik tras, kalendarz, hub planów, pulpit na żywo w oknie treningu.
- Timer przerwy po zgaszeniu ekranu (powiadomienie, bez nowych uprawnień). Pominięcie całego ćwiczenia.
- Paginacja addytywna — starsze apki 108005 działają bez zmian.

## 1.8.8 — 2026-12-25

- Naprawione ładowanie panelu klubu i innych stron po aktualizacji platformy: otwarta karta sama pobiera świeżą wersję zamiast pokazywać błąd ładowania.

## 1.8.7 — 2026-12-25

- Bez rekordu zawodnik widzi w planie wartości procentowe zamiast wyliczanego ciężaru (web i apka).
- Ciężar wyliczony z procentu rekordu zaokrąglany do pełnych kg, zawsze w górę.
- Program długoterminowy można utworzyć jako szkic bez przypisania do zawodnika ani grupy.
- Powiadomienia w webie (też mobile) rozdzielone na zakładki Wysyłka / Skrzynka / Historia.
- Zwijane sekcje małą strzałką do paska z tytułem (web i apki), stan zapamiętywany lokalnie.
- Listy rozwijane web premium; słownik ćwiczeń grupowany po kategoriach z wyszukiwaniem (web i apka trenera).
- Naprawione trwałe usuwanie ćwiczeń z Archiwum wraz z powiązaniami i czytelnym komunikatem.
- Przy tworzeniu programu można wybrać zawody docelowe; długość i bloki układają się pod start, z możliwością dostosowania.
- Własny premium mini-kalendarz wyboru daty w webie; w apkach Material date picker.

## 1.8.6 — 2026-12-25

- Glass UI: karta planów szklista w kolorze akcentu zamiast pełnej czerwieni.
- Glass UI: modale, arkusze i dolny pasek czytelne, treść spod spodu nie przebija.
- Osiągnięcia jako siatka odznak, szczegóły i postęp po kliknięciu.
- Trener zarządza osiągnięciami: edycja, archiwum i trwałe usunięcie (web i apka).
- Jeden wpis masy ciała: ważenie przed zawodami korzysta z tego samego wpisu.
- Czyszczenie historii treningów z potwierdzeniem (web i apka).
- Harmonogram treningów na ekranie Dziś zawodnika (web i apka).
- Pierwsze logowanie: ustawienie własnego hasła bez podawania starego (web i apka).
- Kategorie wagowe PZPC 2026 wg płci i grupy wiekowej (senior/U23/U20, U17, U15); stare kategorie przeniesione na najbliższe nowe.
- Zawody całodniowe bez godzin, mogą być kilkudniowe (data od–do); pozostałe wydarzenia z godzinami jak dotąd.
- Godzina wyjazdu na zawody: trener ustawia tydzień przed, zapis wysyła push do zgłoszonych zawodników.
- Zawody widoczne tylko dla wybranych zawodników (przed zgłoszeniem); niewybrani ich nie widzą.
- Po zgłoszeniu zawodnik widzi listę jadących, także osoby bez kont dopisane przez trenera (inna grupa/inny trener).
- Cofanie zgłoszenia: zawodnik prosi, trener zatwierdza albo odrzuca (push do obu stron); trener cofa od razu.
- Lista startujących minimalistyczna: szczegóły zawodnika i plan startu w okienku/arkuszu po kliknięciu (web i apka).

## 1.8.5 — 2026-12-24

### BREAKING CHANGES
- Usunięta gotowość/check-iny; starsze apki niż 1.8.5 wymagają aktualizacji.
- Migracje bazy 020–026.
- Linki zawodników po nazwie, archiwum usuwa po 30 dniach, flagi funkcji z serwera.
- Nowy wygląd premium i minimalizm, modale, ranking z podium.
- Historia startów, statystyki, ważenie 14/7/1 dzień przed zawodami.
- Automatyczne nieobecności, ukryte konto, słownik ćwiczeń CRUD, Dev tools.
- Glass UI naprawiony, szybsze wydania.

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
