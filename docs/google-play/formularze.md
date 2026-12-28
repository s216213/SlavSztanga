# Odpowiedzi do formularzy Play Console — aplikacja zawodnika

Zgodne z faktycznym działaniem aplikacji (stan 1.9.49). Dotyczy
tylko aplikacji zawodnika; aplikacja trenera nie jest publikowana
w Google Play.

## Zawartość aplikacji — deklaracje

- **Polityka prywatności:** `https://slav-sztanga.duckdns.org/privacy`
- **Reklamy:** aplikacja nie zawiera reklam.
- **Zakupy w aplikacji:** brak.
- **Dostęp do aplikacji:** wszystkie funkcje wymagają logowania
  kontem założonym przez trenera/administratora — podaj konto
  recenzenta (patrz `recenzenci.md`).
- **Kategoria wiekowa (kwestionariusz IARC):** brak przemocy,
  treści seksualnych, hazardu i substancji; komunikacja między
  użytkownikami tylko w obrębie klubu (trener–zawodnik), bez treści
  publicznych. Oczekiwany wynik: dla wszystkich / 3+.
- **Grupa docelowa:** dorośli i młodzież trenująca w klubie;
  aplikacja nie jest kierowana do dzieci poniżej 13 lat.
- **Aplikacja informacyjna/rządowa/finansowa/zdrowotna:** nie.
  Aplikacja nie zbiera samooceny samopoczucia ani nie udziela
  porad medycznych — to dziennik treningowy.

## Bezpieczeństwo danych (Data safety)

Czy aplikacja zbiera lub udostępnia dane użytkowników? **Tak —
zbiera, nie udostępnia podmiotom trzecim** (poza tokenem FCM do
Google w celu wysyłki powiadomień).

Zbierane typy danych (wszystkie: zbierane, nieudostępniane,
wymagane do działania, szyfrowane w transporcie HTTPS):

| Typ | Co dokładnie | Cel |
|---|---|---|
| Dane osobowe — imię i nazwisko | nazwa wyświetlana konta | funkcjonowanie aplikacji, zarządzanie kontem |
| Dane osobowe — identyfikatory użytkownika | login konta | funkcjonowanie aplikacji |
| Zdrowie i fitness — aktywność fizyczna | plany, serie, obciążenia, rekordy, obecność, wyniki zawodów | funkcjonowanie aplikacji |
| Zdrowie i fitness — inne dane zdrowotne | masa ciała | funkcjonowanie aplikacji |
| Wiadomości — inne wiadomości w aplikacji | zgłoszenia i komunikaty trener–zawodnik | funkcjonowanie aplikacji |
| Identyfikatory urządzenia | token powiadomień FCM | powiadomienia push |
| Diagnostyka — dzienniki awarii | raporty błędów aplikacji | stabilność usługi |

- Dane nie są sprzedawane ani używane do reklam ani śledzenia.
- Użytkownik może zażądać usunięcia konta i danych (przez trenera)
  — zaznacz „użytkownicy mogą poprosić o usunięcie danych" i podaj
  adres polityki prywatności.

## Uprawnienia

- `INTERNET`, `ACCESS_NETWORK_STATE` — komunikacja z serwerem, offline.
- `POST_NOTIFICATIONS`, `VIBRATE` — powiadomienia o planach i zawodach.
- `REQUEST_INSTALL_PACKAGES` — **nie występuje w wariancie Play**
  (`.aab` do sklepu buduje się z wariantu `play` bez tego
  uprawnienia i bez aktualizacji spoza sklepu; CI weryfikuje
  manifest wariantu Play). Uprawnienie ma tylko wariant GitHub
  (APK spoza Play), który nie trafia do sklepu — w formularzach
  Play go nie deklaruj.
