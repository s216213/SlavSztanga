# Instrukcja dla recenzentów Google Play

Wklej w Play Console: Zawartość aplikacji → Dostęp do aplikacji →
dodaj instrukcje logowania. Haseł nie wpisujemy do repo — wpisz je
bezpośrednio w Konsoli.

## Konto recenzenta — jak utworzyć

Aplikacje nie mają publicznej rejestracji, więc recenzent potrzebuje
gotowego konta na produkcji:

1. W panelu klubu (web) utwórz konto zawodnika `recenzent-play`
   z hasłem tymczasowym i przypisz mu przykładowy plan na dziś.
2. Dla aplikacji trenera utwórz konto trenera `recenzent-trener`
   z jednym zawodnikiem testowym i planem.
3. Zaloguj się raz na każde konto i ustaw stałe hasło (pierwsze
   logowanie wymusza zmianę hasła tymczasowego — recenzent nie może
   utknąć na tym ekranie).
4. Login i hasło wpisz tylko w formularzu Play Console.

Kont TEST ze stagingu nie używaj — recenzent instaluje aplikację
produkcyjną, która łączy się z serwerem produkcyjnym.

## Tekst instrukcji (angielski, do wklejenia)

```
SlavSztanga is a closed training diary for a weightlifting club.
There is no public sign-up: accounts are created by the coach.

Athlete app login: recenzent-play
Password: <wpisz w Konsoli>
After login you will see today's training plan. You can log sets,
view personal records, the competition calendar and notifications.

Trainer app login: recenzent-trener
Password: <wpisz w Konsoli>
After login you will see the coach day view, athlete list, plan
creator and competition calendar.

Privacy policy: https://slav-sztanga.duckdns.org/privacy
```
