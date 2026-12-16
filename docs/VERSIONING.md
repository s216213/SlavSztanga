# Wersjonowanie SlavSztanga

Źródło prawdy to [`VERSION.toml`](../VERSION.toml) w korzeniu repozytorium.

```toml
[slavsztanga]
version = "0.1.0"
android_version_code = 1
```

- `version` — semver całej platformy (backend `/health`, web, Android `versionName`, tag Git `v0.1.0`).
- `android_version_code` — rosnąca liczba całkowita Androida. Przy każdym wydaniu APK musi być większa niż poprzednia, inaczej system odrzuci aktualizację.

## Wydanie

1. Podnieś `version` i `android_version_code` w `VERSION.toml` (oraz `version` w `backend/Cargo.toml`, musi być taka sama).
2. Wypchnij na `main`. Po zielonym CI:
   - **Deploy** buduje backend i web na OCI (`docker compose --build`).
   - **Release** tworzy tag `vX.Y.Z` i GitHub Release z plikami `slavsztanga.apk` oraz `slavsztanga-trener.apk` (gdy tag jeszcze nie istnieje).
3. Jeśli tag już istnieje, release APK jest pomijany.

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
| `GOOGLE_SERVICES_JSON` | opcjonalnie — wtedy release buduje wariant `fcm` |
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

- Zawodnik: Profil → „Sprawdź aktualizację”. Trener: zakładka Więcej → „Sprawdź aktualizację”.
- Pobiera najnowszy GitHub Release. Zawodnik bierze asset `slavsztanga.apk`, trener `slavsztanga-trener.apk`. Innego APK z tego release nie instaluje.
- Instaluje przez `PackageInstaller` (ten sam `applicationId`).
- Po restarcie aplikacji kasuje `files/updates/*.apk`.

Bez zezwolenia „Instaluj nieznane aplikacje” dla SlavSztanga system pokieruje do ustawień.
