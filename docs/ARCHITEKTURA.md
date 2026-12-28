# Architektura

SlavSztanga jest monorepo dla zamkniętej grupy treningowej. Publiczne porty maszyny to 22, 80 i 443. PostgreSQL i Redis nie są wystawione na zewnątrz.

```mermaid
flowchart LR
  phone[Android] --> caddy[Caddy]
  browser[Przeglądarka] --> caddy
  caddy --> web[Next.js]
  caddy --> api[Axum]
  api --> pg[(PostgreSQL 16)]
  api --> redis[(Redis 7)]
  api --> fcm[FCM]
```

## Backend

Proces przy starcie łączy się z bazą, odpala migracje z `backend/migrations` i uzupełnia słownik, odznaki oraz konto superadmina. Redis jest opcjonalny: bez niego limit logowania i cache słownika działają w pamięci procesu.

Dostęp:

- access JWT 15 minut, refresh obracany i trzymany jako skrót SHA-256
- ponowne użycie starego refresh unieważnia całą rodzinę
- web dostaje refresh w ciasteczku `HttpOnly` na ścieżce `/api/v1/auth`
- Android dostaje refresh w JSON i trzyma go w prywatnej pamięci aplikacji
- Argon2id, limit 10 prób logowania na 60 sekund
- cudzy zasób zawodnika zwraca 404
- operacje superadmina lądują w `audit_log`

Widoczność planu liczy się w Europie/Warszawie. Domyślnie zawodnik widzi dziś, a jutro dopiero od 18:00. Trener może ustawić `today_only` albo `full_week`. Brak planu w oknie to komunikat „Brak zajęć”.

Procent obciążenia bierze się z aktualnego rekordu zawodnika (`percent_basis` albo `record_lift` ćwiczenia). Rekord życiowy rośnie tylko po potwierdzeniu zawodnika i tylko gdy seria jest cięższa. Dwubój to rwanie plus podrzut. Sinclair używa współczynników IWF 2025–2028.

Po zapisie treningu, rekordu, masy albo obecności silnik odznak czyta reguły z tabeli `achievements` i dopisuje nowe.

Przypomnienie o braku wpisu sprawdza co 30 sekund godzinę z ustawień. Pomija nieobecnych, osoby z wpisem i już wysłane przypomnienia.

## Web

Next.js jest cienkim klientem API. Teksty są w `frontend-web/lib/i18n/pl.ts`. Access token siedzi w `sessionStorage`, refresh tylko w ciasteczku. Trener z profilem zawodnika przełącza widok między panelem a dziennikiem.

## Android

Moduły: `:shared` (API, sesja, motyw, logowanie, skrzynka, FCM, sync), `:app` zawodnika (`pl.cksslavia.slavsztanga`) i `:trainer-app` trenera (`pl.cksslavia.slavsztanga.trener`, logowanie tylko trener/superadmin). Ekran „Dziś” jest startowy. Zmiana ciężaru idzie co 2,5 kg. Zapis trafia najpierw do Room, a WorkManager wysyła kolejkę na `/api/v1/sync`. Wariant `nofcm` buduje się bez `google-services.json`. Wariant `fcm` rejestruje token urządzenia.

## Poza zakresem 1.9.49

Natywna aplikacja iOS (superadmin tylko web), wideo i głos prób, czat, Web Push, kopia poza VM oraz publiczna strona klubu. Gotowość/check-iny, rozgrzewka w planie startu i kalkulator talerzy zostały usunięte i nie wracają bez osobnej decyzji. Kalendarz startów, PDF raportu miesięcznego i zawody są już w platformie.
