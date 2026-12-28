# Wersjonowanie SlavSztanga

Źródło prawdy to [`VERSION.toml`](../VERSION.toml) w korzeniu repozytorium.

```toml
[slavsztanga]
version = "1.9.49"
athlete_android_version_code = 109049
trainer_android_version_code = 109049
min_athlete_android_version_code = 108005
min_trainer_android_version_code = 108005
```

- `version` — semver całej platformy (backend `/health`, web, Android `versionName`, tag Git `vX.Y.Z`).
- `athlete_android_version_code` / `trainer_android_version_code` — kod każdej aplikacji wyliczany z wersji: `major*100000 + minor*1000 + patch` (1.9.49 = 109049), ten sam dla obu aplikacji; musi rosnąć przy każdym wydaniu, inaczej system odrzuci aktualizację.
- `min_*_android_version_code` — najniższy obsługiwany kod (kompatybilność API). Backend zwraca je w `GET /health` (`min_client`), a starsza aplikacja pokazuje komunikat wymaganej aktualizacji z przyciskiem sprawdzenia update'u. Podnoś `min_*` tylko, gdy stare API przestaje być wspierane.

## Wydanie

1. Podnieś `version` i kody obu aplikacji (wzór wyżej) w `VERSION.toml` oraz zsynchronizuj `version` w `backend/Cargo.toml` i `frontend-web/package.json`; dopisz sekcję `CHANGELOG.md` (notatki Play maks. 500 znaków — patrz `docs/google-play/README.md`).
2. Wypchnij na `main`. **Release** od razu buduje podpisane APK/AAB. Publikacja tagu `vX.Y.Z` i GitHub Release (pliki `slavsztanga.apk`, `slavsztanga-trener.apk` oraz `.aab`) czeka na zielony CI tego commita. **Deploy** buduje backend i web na OCI (`docker compose --build`) też dopiero po zielonym CI.
3. Jeśli tag już istnieje, budowa i publikacja release są pomijane.

## Podpis APK (krytyczne dla aktualizacji)

Aktualizacja w aplikacji działa tylko wtedy, gdy nowy APK ma **ten sam applicationId** (`pl.cksslavia.slavsztanga` albo `pl.cksslavia.slavsztanga.trener`) i **ten sam certyfikat podpisu** co zainstalowana aplikacja. Debug keystore ≠ release keystore.

Wygeneruj keystore raz i trzymaj kopię poza gitem:

```bash
keytool -genkeypair -v -keystore release.keystore -alias slavsztanga \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.keystore > release.keystore.b64
```

Sekrety GitHub Actions:

| Sekret | Opis |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | zawartość keystore po `base64` |
| `ANDROID_KEYSTORE_PASSWORD` | hasło magazynu |
| `ANDROID_KEY_ALIAS` | alias (np. `slavsztanga`) |
| `ANDROID_KEY_PASSWORD` | hasło klucza |
| `GOOGLE_SERVICES_JSON` | wymagane — CI i release budują wariant `fcm` |
| `ANDROID_UPDATE_GITHUB_TOKEN` | opcjonalnie — fine-grained PAT z `contents:read`, gdy repo/release jest prywatne |

Lokalnie w `android-app/local.properties` (gitignored):

```properties
ANDROID_KEYSTORE_FILE=/absolute/path/release.keystore
ANDROID_KEYSTORE_PASSWORD=...
ANDROID_KEY_ALIAS=slavsztanga
ANDROID_KEY_PASSWORD=...
UPDATE_REPO=s216213/SlavSztanga
GITHUB_UPDATE_TOKEN=
# Release domyślnie: https://slav-sztanga.duckdns.org
# Debug / emulator lokalnie: http://10.0.2.2:8080
API_BASE_URL=https://slav-sztanga.duckdns.org
```

## Updater w Androidzie

- Przy starcie obie aplikacje same pytają `GET /health`. Kod poniżej `min_client` pokazuje wymagane okienko. Nowszy `latest_client` (API jeszcze działa) pokazuje okienko „Dostępna aktualizacja” z wersją i skrótem release.
- Wariant GitHub (`fcm`): **Zaktualizuj** (pobranie i instalacja), **Później** (przypomnienie za 24 h; przy wymaganej aktualizacji tylko do następnego uruchomienia), a gdy brak zgody na instalację — przejście do ustawień. Po starcie instalacji: **Zamknij**.
- Wariant Play (`IS_PLAY_BUILD`): to samo okienko po `/health`, ale przycisk **Aktualizuj w Google Play** otwiera `market://details?id=<pakiet>`, a gdy nie ma aplikacji Sklepu — `https://play.google.com/store/apps/details?id=<pakiet>`. Bez pobierania APK, bez GitHuba i bez `REQUEST_INSTALL_PACKAGES`.
- Ręcznie nadal: zawodnik Profil → „Sprawdź aktualizację”, trener zakładka Więcej → „Sprawdź aktualizację”. W wariancie Play ręczne sprawdzenie też pyta `/health`: nowsza wersja pokazuje okno z **Otwórz Google Play**, a aktualna — „Masz najnowszą wersję.”
- Pobiera najnowszy GitHub Release. Zawodnik bierze asset `slavsztanga.apk`, trener `slavsztanga-trener.apk`. Innego APK z tego release nie instaluje.
- Zapisuje plik w prywatnym katalogu aplikacji (`getExternalFilesDir(DIRECTORY_DOWNLOADS)`, a gdy brak pamięci zewnętrznej — `files/updates/`) i oddaje go systemowemu instalatorowi przez `Intent.ACTION_VIEW` z `FLAG_GRANT_READ_URI_PERMISSION` oraz typem `application/vnd.android.package-archive`.
- Android wymaga zgody na instalację z nieznanego źródła i potwierdzenia w oknie systemu. Aktualizacja przechodzi tylko przy tym samym `applicationId` i tym samym certyfikacie podpisu.
- Po restarcie aplikacji kasuje pobrany APK (także stare pliki z `files/updates/`).

Bez zezwolenia „Instaluj nieznane aplikacje” dla SlavSztanga system pokieruje do ustawień.
