# SlavSztanga w Google Play — ściąga

Do Google Play idzie **tylko aplikacja zawodnika**. Aplikacja
trenera zostaje na GitHubie (APK w release) i nie jest publikowana
w Play — nie twórz dla niej karty sklepu ani ścieżek testowych.

| Aplikacja | Pakiet | Plik | Kanał |
|---|---|---|---|
| SlavSztanga (zawodnik) | `pl.cksslavia.slavsztanga` | `slavsztanga.aab` | Google Play (alpha / testy zamknięte) |
| SlavSztanga Trener | `pl.cksslavia.slavsztanga.trener` | `slavsztanga-trener.apk` | tylko GitHub Release |

Stan wdrożony (1.9.49): konto dewelopera „Slavia Developers”
założone i zweryfikowane, AAB zawodnika buduje się automatycznie
przy wydaniu i workflow Play publish wysyła go na ścieżkę alpha
(testy zamknięte) po Release; każde wydanie przechodzi przegląd
Google. Na produkcję nic nie idzie bez osobnej decyzji właściciela.
Testy zamknięte mogą trwać dłużej niż 14 dni — to akceptowalny stan.

## Notatki wydania Google Play (maks. 500 znaków)

Google Play przyjmuje notatki wydania do **500 znaków** na język.
Workflow Play publish przycina dłuższy tekst do 499 znaków, ale
przycięcie w połowie zdania wygląda źle, więc sekcję bieżącej
wersji w `CHANGELOG.md` pisz tak, by sedno mieściło się
w pierwszych ~450 znakach:

```markdown
## X.Y.Z — RRRR-MM-DD

- Najważniejsza zmiana dla zawodnika, jednym zdaniem.
- Druga zmiana.
- Poprawki stabilności.
```

Instrukcja: policz znaki sekcji (bez nagłówka) przed pushem —
`awk` z workflow albo dowolny licznik; powyżej 500 znaków skróć
listę do 3–4 punktów. Dłuższy opis zmian może zostać w GitHub
Release tylko, jeśli sekcja changeloga ma krótką część na górze
i szczegóły poniżej granicy 500 znaków.

## Karta sklepu i formularze

- Teksty: [opisy.md](opisy.md) (tylko zawodnik).
- Grafiki: [grafiki.md](grafiki.md).
- Formularze Play Console: [formularze.md](formularze.md).
- Konto recenzenta: [recenzenci.md](recenzenci.md) (hasło tylko
  w Play Console, nigdy w repo).
- Polityka prywatności: `https://slav-sztanga.duckdns.org/privacy`.

## Wariant Play a wariant GitHub

AAB do sklepu buduje się z wariantu `play` aplikacji zawodnika —
z FCM, ale **bez** uprawnienia `REQUEST_INSTALL_PACKAGES`
i bez aktualizacji spoza sklepu; sprawdzenie `/health` pokazuje
okienko z przyciskiem otwierającym kartę aplikacji w Google Play.
Wariant GitHub (`fcm`, APK w release) zostaje dla aktualizacji
przez GitHub; oba warianty budują się i testują w CI równolegle.
Do Play Console trafia wyłącznie `slavsztanga.aab` z wariantu Play.

Uwaga o podpisie: Google Play podpisuje aplikacje własnym kluczem
(Play App Signing). Pierwsza instalacja z Play na telefonie
z wersją z GitHuba może wymagać odinstalowania starej aplikacji —
dane są na serwerze, nic nie ginie.
