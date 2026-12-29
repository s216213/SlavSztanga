# API

Kontrakt jest w [openapi.yaml](openapi.yaml) (wersja 1.9.49, zakresowy — główne ścieżki). Prefiks: `/api/v1`. Błędy: `{ "error": "...", "code": "..." }`.

`code` pojawia się przy blokadzie (`blocked`) i wymuszonej zmianie hasła (`password_change_required`).

## Uwierzytelnianie

| Metoda | Ścieżka | Znaczenie |
| --- | --- | --- |
| POST | `/auth/login` | login i hasło, zwraca access, refresh i użytkownika |
| POST | `/auth/refresh` | puste ciało albo `{ "refresh_token" }` |
| POST | `/auth/logout` | unieważnia refresh |
| POST | `/auth/change-password` | dozwolone także przed zmianą hasła tymczasowego |
| GET | `/me` | użytkownik, profil zawodnika, dostępne widoki |

Nagłówek: `Authorization: Bearer <access>`. Web wysyła ciasteczko (`credentials: include`).

## Reszta

- słownik: `/exercises`, `/tags` (archiwizacja zamiast kasowania użytego ćwiczenia)
- plany: `/plans`, `/plans/{id}/items`, `/copy`, `/assign`
- szablony pon/śr/pt: `/week-templates`
- grupy i zawodnicy: `/groups`, `/athletes`
- panel klubu (1.3.0): `GET /clubs` (kluby konta; superadmin wszystkie), `POST /clubs` (tylko superadmin), `GET /clubs/{id}` (trenerzy, grupy, zawodnicy — trener tylko swoich, admin klubu cały klub), `PATCH /clubs/{id}` (admin klubu), `POST /clubs/{id}/coaches` (konto trenerskie z hasłem tymczasowym), `POST /clubs/{id}/athletes` (zawodnik pod trenera klubu), `POST /clubs/{id}/members` (zaproszenie istniejącego konta po loginie), `PATCH|DELETE /clubs/{id}/members/{user_id}` (rola klubowa / usunięcie z klubu; ostatniego admina i trenera z zawodnikami nie da się usunąć). Role klubowe: `club_admin` (widzi i zarządza całym klubem), `coach` (tylko swoi zawodnicy i grupy), `athlete` (bez panelu). `/me` zwraca też `clubs` z rolami — kontekst klubu przełącza klient. Istniejące konta migracja 014 przypisała do klubu CKS Slavia Ruda Śląska (superadmin = admin klubu)
- dziennik: `/schedule`, `/logs`, `/sync` (od 1.9.0 listy przyjmują addytywnie `limit` i `cursor`; bez tych pól kształt odpowiedzi zostaje jak w 1.8.x)
- powiadomienia: `/notifications` (addytywnie `limit`, `cursor`, pole `next_cursor`)
- tryb offline pełny (1.4.0): `POST /sync` zwraca wynik per wpis (`status`, `code`: `assignment_gone` = przypisanie zniknęło, klient dosyła jako trening wolny; `validation`/`conflict`); zapis logu per ćwiczenie scala serie (web wysyła `replace_all_sets: true` dla całego treningu), `client_id` aktualizuje ten sam wpis zamiast dublować. Kolejka trenera: `POST /plans` i `POST /plans/{id}/assign` przyjmują `client_id` (idempotencja, migracja 015), `PATCH /plans/{id}` i `PUT /plans/{id}/items` przyjmują `base_updated_at` — nowsza wersja na serwerze = 409 `conflict` (serwer wygrywa, szkic zostaje na telefonie); plany zwracają `updated_at`
- rekordy: `/records`, `/records/confirm`, `/body-weight`
- ranking Sinclaira: `/ranking`
- obecność: `/attendance`, `/attendance/me`
- dashboard trenera: `/dashboard`
- wykresy: `/progress`
- odznaki: `/achievements`, `/athletes/{id}/achievements`
- powiadomienia: `/notifications`, `/notifications/read`, WebSocket `/ws`
- komunikacja trener–zawodnik: `POST /messages/plan-request|presence|question` (zawodnik do trenera, limity dzienne), `POST /messages/reminder|announcement` (trener do zawodników/grupy); wszystko ląduje w skrzynce powiadomień i pushu FCM, wysyłki są audytowane
- urządzenia: `/devices`
- role konta (multi-role, 1.9.51): konto ma zestaw `roles` (`superadmin`/`coach`/`athlete`), `role` to rola główna, `/me` zwraca `roles` i `modes` z zestawu. Superadmin działa też jak trener (apka trenera). `POST /admin/users` i `PATCH /admin/users/{id}` przyjmują `roles: [...]` (nadanie/edycja/usunięcie ról; co najmniej jedna, własnego superadmina nie można odebrać, superadmin zawsze z `coach`); legacy pojedyncza `role` nadal działa. Filtr `GET /admin/users?role=` dopasowuje dowolną rolę z zestawu.
- superadmin: `/admin/users`, `/admin/audit`, `/admin/stats`, `/admin/settings`, `/admin/achievements`, `/admin/export`, `/admin/devices`, `/admin/notifications/test`
- zawody i wydarzenia: `/events`, `/events/mine`, `/events/{id}/entries`, `/events/{id}/confirm`
- plan startu (etap 2): `GET /events/{id}/start-plans` (trener: wszyscy zgłoszeni; zawodnik: tylko własny, z podpowiedziami prób z rekordów i formy), `PUT /events/{id}/entries/{athlete_id}/start-plan` (tylko trener; maks. 3 próby na bój (bez planu rozgrzewki — usunięty w 1.8.8), gryf 15/20 kg, zaciski; pierwsza próba aktualizuje deklarację, zawodnik dostaje powiadomienie personalne)
- automatyczna progresja (etap 2): `POST /progression/generate` (trener; propozycje z zaliczonych/nieudanych serii dziennika z 14 dni, bez zmiany planu), `GET /progression/proposals?status=pending|accepted|rejected|all`, `POST /progression/proposals/{id}/accept` (stosuje ciężar w przypisaniach zawodnika na najbliższe 7 dni przez klonowanie planu), `POST /progression/proposals/{id}/reject`
- raport miesięczny (pozycja 8): `GET /athletes/{id}/monthly-report/summary?month=RRRR-MM` (podgląd: frekwencja, rekordy, Sinclair, objętość tygodniowa, top ćwiczenia) i `GET /athletes/{id}/monthly-report?month=RRRR-MM` (PDF generowany na backendzie, `application/pdf` jako załącznik, pobranie audytowane); dostęp: zawodnik, jego trener albo superadmin, miesiąc przyszły odrzucany
- zgłoszenia rekordów: `/record-submissions` (zawodnik zgłasza, trener akceptuje/odrzuca)
- treningi dodatkowe poza planami: `/sessions/extra`, własne sesje: `/sessions/own`
- wyszukiwanie: `GET /search`; historia startów: `GET /athletes/{id}/starts`
- trener: `GET /coach/weekly-summary`, `GET /coach/team-sinclair`, wyciszanie powiadomień zawodnika: `/coach/muted-athletes`
- raporty systemowe (nagłówek `x-report-token`): `POST /system/backup-report`, `POST /system/uptime-alert`
- zdrowie procesu: `GET /health` (poza prefiksem)
- usunięte i nieobecne w kontrakcie: gotowość/check-iny (`/readiness/*`, `POST /messages/wellbeing`), rozgrzewka w planie startu, kalkulator talerzy, timer przerwy i styl Glass jako endpointy API

Harmonogram zawodnika przycina daty po stronie serwera. Trener widzi pełny zakres, chyba że wyśle `as_athlete=true`.
