# Changelog w GitHub Release, aplikacjach i Google Play

Stan wdrożony (1.9.49): opis GitHub Release pochodzi z sekcji
bieżącej wersji w `CHANGELOG.md` (`--notes-file` w workflow Release,
razem z APK i AAB obu aplikacji). Instrukcja wklejenia została
wykonana i usunięta z dokumentacji.

## Zasady

- Każde wydanie dopisuje sekcję na górze `CHANGELOG.md` (najnowsza
  pierwsza) w tym samym commicie co podbicie wersji w `VERSION.toml`.
- Format nagłówka: `## X.Y.Z — RRRR-MM-DD`; workflow wycina sekcję
  do następnego `## `. Brak sekcji = krótki tekst zastępczy, wydanie
  się nie wysypuje.
- Sekcja ma być czytelna dla zawodnika: co się zmieniło w użyciu,
  nie lista commitów. Breaking changes oznaczaj sekcją
  **BREAKING CHANGES** (patrz [BREAKING-CHANGES.md](BREAKING-CHANGES.md)).
- **Google Play: notatki wydania maks. 500 znaków.** Workflow
  Play publish przycina tekst do 499 znaków, ale przycięcie w połowie
  zdania wygląda źle — sekcję changeloga pisz tak, by jej sedno
  mieściło się w pierwszych ~450 znakach. Szablon i instrukcja:
  [google-play/README.md](google-play/README.md#notatki-wydania-google-play-maks-500-znaków).
