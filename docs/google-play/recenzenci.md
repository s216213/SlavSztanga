# Instrukcja dla recenzentów Google Play — aplikacja zawodnika

Wklej w Play Console: Zawartość aplikacji → Dostęp do aplikacji →
dodaj instrukcje logowania. Haseł nie wpisujemy do repo — wpisz je
bezpośrednio w Konsoli. Dotyczy tylko aplikacji zawodnika;
aplikacja trenera nie jest publikowana w Play.

## Konto recenzenta — jak utworzyć

Aplikacja nie ma publicznej rejestracji, więc recenzent potrzebuje
gotowego konta zawodnika na produkcji:

1. W panelu klubu (web) utwórz konto zawodnika recenzenta
   z hasłem tymczasowym i przypisz mu przykładowy plan na dziś.
2. Zaloguj się raz na to konto i ustaw stałe hasło (pierwsze
   logowanie wymusza zmianę hasła tymczasowego — recenzent nie
   może utknąć na tym ekranie).
3. Login i hasło wpisz tylko w formularzu Play Console. Jeśli
   hasło trzeba zresetować, robi to właściciel w panelu admina —
   nie jest zapisane w repo.

Kont TEST ze stagingu nie używaj — recenzent instaluje aplikację
produkcyjną, która łączy się z serwerem produkcyjnym.

## Tekst instrukcji (angielski, do wklejenia)

```
SlavSztanga is a closed training diary for a weightlifting club.
There is no public sign-up: accounts are created by the coach.

Athlete app login: <login konta recenzenta>
Password: <hasło wpisane tylko w Play Console>
After login you will see today's training plan. You can log sets,
view personal records, the competition calendar and notifications.

Privacy policy: https://slav-sztanga.duckdns.org/privacy
```
