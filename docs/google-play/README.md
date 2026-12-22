# SlavSztanga w Google Play — ściąga krok po kroku

Dwie aplikacje, jedno konto dewelopera:

| Aplikacja | Pakiet | Plik do wgrania |
|---|---|---|
| SlavSztanga (zawodnik) | `pl.cksslavia.slavsztanga` | `slavsztanga.aab` |
| SlavSztanga Trener | `pl.cksslavia.slavsztanga.trener` | `slavsztanga-trener.aab` |

Pakiety AAB budują się automatycznie przy każdym wydaniu release
(zadanie Gradle podpięte pod `assemble*Release`) i lądują w korzeniu repo.
Po wklejeniu zmian z sekcji „Workflow" poniżej będą też dołączane do
GitHub Release obok APK.

## 1. Konto dewelopera (raz, ok. 15 minut)

1. Wejdź na https://play.google.com/console i zaloguj się kontem Google,
   które ma być właścicielem aplikacji.
2. Wybierz konto **osobiste**, zapłać **25 USD** kartą (przedpłacona nie
   przejdzie). To jedyna opłata — nie ma abonamentu rocznego ani opłaty
   za aplikację.
3. Zweryfikuj tożsamość (dokument) i telefon z Androidem (kod QR w
   Konsoli otwiera aplikację Play Console na telefonie).

## 2. Utworzenie aplikacji (osobno dla każdej z dwóch)

1. Konsola → **Utwórz aplikację**: nazwa `SlavSztanga` / `SlavSztanga
   Trener`, język polski, aplikacja (nie gra), bezpłatna.
2. **Karta sklepu** — wklej teksty z `opisy.md`, wgraj ikonę 512×512
   i grafikę promocyjną 1024×500 (patrz `grafiki.md`), dodaj co najmniej
   2 zrzuty ekranu z telefonu.
3. **Zawartość aplikacji** — odpowiedzi z `formularze.md`:
   polityka prywatności `https://slav-sztanga.duckdns.org/privacy`,
   brak reklam, brak zakupów, bezpieczeństwo danych, kategoria wiekowa,
   dostęp dla recenzentów (konto testowe z `recenzenci.md`).
4. **Testy → Testy zamknięte** → utwórz ścieżkę, wgraj plik `.aab`,
   dodaj testerów po adresach e-mail (konta Google).

## 3. Testy zamknięte 12 testerów / 14 dni

Nowe konto osobiste musi przed publikacją produkcyjną przeprowadzić test
zamknięty: **co najmniej 12 testerów zapisanych nieprzerwanie przez
14 dni** (dla każdej aplikacji). Testerzy instalują aplikację z linku
testowego Google Play i aktualizacje dostają już przez Play.

- Zbierz 12+ osób z Androidem (zawodnicy, klub, znajomi) — zapas ponad 12,
  bo kto się wypisze przed 14 dniami, nie liczy się.
- Aktualizacje w trakcie testów: wgraj nowy `.aab` do tej samej ścieżki
  (versionCode musi rosnąć — podbijamy go przy każdym wydaniu).
- Po 14 dniach: Pulpit aplikacji → **Złóż wniosek o dostęp do wersji
  produkcyjnej** i odpowiedz na pytania o testy. Google rozpatruje
  zwykle do 7 dni.

## 4. Publikacja i aktualizacje

Po akceptacji wniosku: **Produkcja → Utwórz wydanie**, wgraj `.aab`,
wpisz opis zmian, wyślij do weryfikacji. Kolejne aktualizacje tak samo —
nowy `.aab` z wyższym versionCode. Aplikacje można też zostawić tylko
w ścieżce testowej, jeśli klub ma dostawać aktualizacje przez Play bez
publicznej publikacji.

Uwaga o podpisie: Google Play podpisuje aplikacje własnym kluczem
(Play App Signing). Pierwsza instalacja z Play na telefonie z wersją
z GitHuba może wymagać odinstalowania starej aplikacji — dane są na
serwerze, nic nie ginie.

Wariant Play: pakiety `.aab` do sklepu budują się z osobnego wariantu
`play` obu aplikacji — z FCM, ale **bez** uprawnienia
`REQUEST_INSTALL_PACKAGES`. Sprawdzenie `/health` pokazuje okienko,
a przycisk otwiera kartę aplikacji w Google Play (bez pobierania APK
z GitHuba). Wariant GitHub (`fcm`, APK
w release) zostaje bez zmian dla osób aktualizujących przez GitHub;
oba warianty budują się i testują w CI równolegle (GitHub: APK,
Play: AAB z weryfikacją manifestu bez uprawnienia instalacji). Do Play Console
wgrywaj wyłącznie `.aab` z wariantu Play (`slavsztanga.aab`,
`slavsztanga-trener.aab` z release).

## 5. Workflow — do wklejenia raz (GitHub nie pozwala Wolfiemu edytować workflow)

W `.github/workflows/ci.yml` i `.github/workflows/release.yml` zamień:

```yaml
sdkmanager --install "platforms;android-35" "build-tools;35.0.0" "build-tools;37.0.0"
```

na:

```yaml
sdkmanager --install "platforms;android-36" "build-tools;35.0.0" "build-tools;37.0.0"
```

(aplikacje celują teraz w API 36, wymagane przez Google Play od
31.08.2026; bez tej zmiany CI może samo dociągnąć platformę, ale pewniej
jest ją zainstalować wprost).

W `.github/workflows/release.yml`, w kroku „Tag i GitHub Release",
dopisz pliki AAB do komendy `gh release create`:

```yaml
          gh release create "${{ steps.ver.outputs.tag }}" \
            slavsztanga.apk \
            slavsztanga-trener.apk \
            slavsztanga.aab \
            slavsztanga-trener.aab \
```

Pliki `.aab` powstaną same — buduje je Gradle przy `assemble*Release`
i kopiuje do korzenia repo. Po wklejeniu zmian kolejne wydanie release
będzie zawierało obok APK także oba pliki AAB wariantu Play; do Play
Console wgrywaj `slavsztanga.aab` (zawodnik) i
`slavsztanga-trener.aab` (trener) z tego samego wydania.
