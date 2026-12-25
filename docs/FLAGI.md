# Flagi funkcji (feature flags)

Flagi pozwalają zmieniać wygląd i zachowanie SlavSztangi **bez
aktualizacji aplikacji Androida** (i bez wydania nowej wersji weba):
superadmin zmienia flagę w panelu / przez API, klienci czytają ją przy
starcie z publicznego `GET /api/v1/flags` i dostosowują się od razu.
Nowa funkcja w aplikacji powinna od początku być za flagą — wtedy
wyłączenie jej po wykryciu problemu to jedna zmiana flagi, a nie
awaryjne wydanie i czekanie na przegląd Google Play.

## Zasady

- Rejestr flag (klucze, typy, zakresy, wartości domyślne) jest w kodzie
  backendu: `backend/src/flags.rs`. Baza (`feature_flags`, migracja 024)
  trzyma tylko nadpisania; brak wpisu albo wartość niezgodna z typem
  oznacza wartość domyślną.
- Klient **nie zakłada** istnienia klucza spoza rejestru i zawsze ma
  własną wartość domyślną na wypadek braku sieci / starego backendu.
- Flagi wyglądowe (`glass_default`, `new_look`, `modals`, `offline`,
  `widget`) egzekwuje klient; flagi zachowaniowe egzekwuje backend
  (tabela niżej), więc działają też na starych wersjach aplikacji.
- Zmiana flagi trafia do audytu (`entity = feature_flags`,
  `details.changes = {klucz: {from, to}}`).

## API

- `GET /api/v1/flags` — publiczne (bez logowania, działa też w trybie
  konserwacji). Odpowiedź: `{"flags": {"new_look": true, ...}}` —
  mapa klucz → wartość typowana (bool / int / string), tylko znane klucze.
- `GET /api/v1/admin/flags` — superadmin: flagi + `definitions`
  (klucz, typ, domyślna, zakres, opis) do panelu.
- `PATCH /api/v1/admin/flags` — superadmin,
  ciało `{"flags": {"new_look": false, "plan_tomorrow_hour": 17}}`.
  Walidacja całości przed zapisem: nieznany klucz, zły typ albo wartość
  poza zakresem = 422 po polsku i nic się nie zapisuje. Zwraca pełną
  aktualną mapę flag.

## Klucze

| Klucz | Typ | Domyślna | Zakres | Znaczenie / kto egzekwuje |
|---|---|---|---|---|
| `glass_default` | bool | `false` | — | Glass UI jako domyślny styl (klient) |
| `new_look` | bool | `true` | — | Nowy wygląd 2.0 (klient) |
| `modals` | bool | `true` | — | Okienka modalne zamiast ekranów (klient) |
| `auto_absence` | bool | `true` | — | Automatyczne nieobecności z harmonogramu (backend, tick) |
| `auto_absence_delay_hours` | int | `3` | 0–48 | Godziny po końcu sesji do oznaczenia nieobecności (backend) |
| `club_record_notification` | bool | `true` | — | Powiadomienie o rekordzie klubu Sinclair (backend) |
| `weekly_summary` | bool | `true` | — | Poniedziałkowe podsumowanie tygodnia trenera (backend) |
| `plan_tomorrow_hour` | int | `18` | 0–23 | Godzina Europe/Warsaw, od której zawodnik widzi plan na jutro (backend: widoczność + powiadomienie) |
| `offline` | bool | `true` | — | Tryb offline aplikacji (klient) |
| `widget` | bool | `true` | — | Widget aplikacji (klient) |
| `maintenance_mode` | bool | `false` | — | Tryb konserwacji (backend, middleware) |
| `maintenance_message` | string | `""` | ≤ 500 znaków | Komunikat trybu konserwacji (pusty = domyślny) |
| `antispam_plan_request` | int | `1` | 0–100 | Limit próśb o plan dziennie/zawodnika; 0 = blokada (backend) |
| `antispam_presence` | int | `3` | 0–100 | Limit zgłoszeń obecności dziennie/zawodnika (backend) |
| `antispam_question` | int | `5` | 0–100 | Limit pytań do trenera dziennie/zawodnika (backend) |
| `weigh_in_reminders` | bool | `true` | — | Przypomnienia o ważeniu 14/7/1 dzień przed zawodami (backend, tick) |
| `stats` | bool | `true` | — | Statystyki zawodnika `GET /athletes/{id}/stats` (backend: 403 `feature_disabled`) |
| `start_history` | bool | `true` | — | Historia startów `/athletes/{id}/starts` (backend: 403 `feature_disabled`) |
| `rest_timer_background` | bool | `true` | — | Timer przerwy zawodnika po zgaszeniu ekranu (klient; powiadomienie, bez nowych uprawnień Play) |
| `design_2_0` | bool | `true` | — | Design system 2.0 One UI x M3 Expressive, tokeny `--ss-*` (klient) |
| `quick_actions` | bool | `true` | — | Długie przytrzymanie = szybkie akcje, propozycja 14 (klient) |
| `widget_attendance` | bool | `true` | — | Widżet planu z obecnością, propozycja 15 (klient) |
| `onboarding` | bool | `true` | — | Onboarding pierwszego uruchomienia (klient) |
| `competition_mode` | bool | `true` | — | Tryb zawodów bez talerzy w planie startu (klient) |
| `record_submissions` | bool | `true` | — | Zgłoszenia rekordów do akceptacji trenera (backend: 403 `feature_disabled`) |
| `departure_reminders` | bool | `true` | — | Codzienne przypomnienia o wyjeździe T-7..T-1 (backend, tick) |

## Tryb konserwacji

Przy `maintenance_mode = true` backend zwraca zwykłym użytkownikom
**503** `{"error": "<maintenance_message>", "code": "maintenance_mode"}`
na wszystkich endpointach poza:

- `GET /health`, `GET /api/v1/flags`,
- logowanie / odświeżanie / wylogowanie (samo logowanie zwykłego konta
  jest odrzucane 503 po weryfikacji hasła — loguje się tylko superadmin),
- API admina `/api/v1/admin/*` (w tym wyłączenie konserwacji),
- raporty zewnętrzne `/api/v1/system/*` i crash-reporty,
- każde żądanie zalogowanego superadmina.

## Dev tools (superadmin)

- `GET /api/v1/admin/logs?level=&target=&q=&from=&to=&limit=` oraz
  `GET /api/v1/admin/crashes?resolved=&app=&q=&from=&to=&limit=` —
  filtry poziomu/tekstu/zakresu dat (`from`/`to`: `RRRR-MM-DD` albo ISO).
- `GET /api/v1/admin/system` — wersja, środowisko, uptime, DB/Redis/FCM,
  liczby kont/klubów, ostatnie ticki (`ticks`), ostatni backup,
  tryb konserwacji, symulacja daty.
- `POST /api/v1/admin/notifications/test`
  `{user_id, app?: athlete|trainer, role?: athlete|coach, title?, body?}`
  — test push na konto/aplikację/rolę.
- `GET /api/v1/admin/dev/notifications?user_id=&kind=&audience=&q=&from=&to=&limit=`
  — podgląd powiadomień; `GET /api/v1/admin/dev/mutes` — wyciszenia
  i ukryte konta.
- `GET /api/v1/admin/dev/accounts/{id}` — inspekcja konta: profil, kluby,
  sesje i urządzenia (metadane, **bez wartości tokenów i haseł**),
  liczniki powiadomień, wyciszenia.
- Symulacja daty: `PUT /api/v1/admin/dev/clock`
  `{"offset_seconds": 86400}` albo `{"simulated_now": "2027-01-04T08:00:00+01:00"}`,
  `GET`/`DELETE` tego samego adresu. Offset (maks. ±366 dni) trzymany
  jest tylko w pamięci procesu i obowiązuje **wyłącznie** ręczne zadania
  dev; produkcyjne ticki w tle zawsze chodzą na prawdziwym czasie.
  Odpowiedzi zadań jawnie oznaczają `simulated: true`.
- `POST /api/v1/admin/dev/jobs/{job}` — ręczne zadania z wynikiem:
  `auto-absence`, `archive-purge` (tylko zarchiwizowane > 30 dni),
  `weekly-summary` (poprzedni tydzień względem efektywnej daty, dedup
  jak w ticku), `weigh-in-reminders`, `backup` (zapisuje żądanie
  i zwraca świeżość ostatniego backupu — backup wykonuje skrypt
  na serwerze). Flagi funkcji obowiązują jak w tickach.
- `POST /api/v1/admin/dev/reset-test` — reset danych TEST **tylko** na
  środowisku staging; na produkcji 403 (ten sam guard ma
  `POST /api/v1/admin/cleanup-test`).
- Eksport/import: `GET /api/v1/admin/export` (pełny eksport bez sekretów,
  w tym flagi, historia startów i ważenia) oraz
  `POST /api/v1/admin/import` (import katalogu ćwiczeń JSON/CSV).
