# API

Kontrakt jest w [openapi.yaml](openapi.yaml). Prefiks: `/api/v1`. Błędy: `{ "error": "...", "code": "..." }`.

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
- dziennik: `/schedule`, `/logs`, `/sync`
- rekordy: `/records`, `/records/confirm`, `/body-weight`
- ranking Sinclaira: `/ranking`
- obecność: `/attendance`, `/attendance/me`
- dashboard trenera: `/dashboard`
- wykresy: `/progress`
- odznaki: `/achievements`, `/athletes/{id}/achievements`
- powiadomienia: `/notifications`, `/notifications/read`, WebSocket `/ws`
- komunikacja trener–zawodnik: `POST /messages/plan-request|presence|wellbeing|question` (zawodnik do trenera, limity dzienne), `POST /messages/reminder|announcement` (trener do zawodników/grupy); wszystko ląduje w skrzynce powiadomień i pushu FCM, wysyłki są audytowane
- urządzenia: `/devices`
- superadmin: `/admin/users`, `/admin/audit`, `/admin/stats`, `/admin/settings`, `/admin/achievements`, `/admin/export`, `/admin/devices`, `/admin/notifications/test`
- zdrowie procesu: `GET /health` (poza prefiksem)

Harmonogram zawodnika przycina daty po stronie serwera. Trener widzi pełny zakres, chyba że wyśle `as_athlete=true`.
