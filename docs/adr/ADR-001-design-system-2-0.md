# ADR-001: Design system 2.0 w :shared, tokeny `--ss-*`

Status: przyjęty (wdrożenie addytywne, bez zmiany wersji platformy).

## Kontekst

Web i Android mają różne palety (web: ciemny + limonka + Inter;
Android: Material 3 + czerwień + Roboto) i nie wolno ich ujednolicać.
Jednocześnie skala odstępów, promieni, ruchu i nazwy tokenów mają być
wspólne, żeby projekt 2.0 dało się opisać raz.

## Decyzja

- Kierunek mobilny: One UI x Material 3 Expressive — duże miękkie
  karty, wyraźna hierarchia, jeden akcent, szczegóły w arkuszach.
- Tokeny Compose w `android-app/shared/.../ui/DesignSystem20.kt`
  (`SsTokens`) mają nazwy wspólne z CSS custom properties weba
  (`--ss-color-primary`, `--ss-radius-card`, `--ss-space-screen`,
  `--ss-motion-fast` itd.). Wspólne są nazwy i skala, nie wartości
  kolorów.
- Motyw jasny/ciemny/systemowy zostaje w `SlavTheme`/`ThemeMode`
  (trener domyślnie ciemny, zawodnik systemowy); Glass UI nadal jest
  wybieralnym stylem, domyślnie Standardowy.
- Dynamiczna czcionka: `sp` podąża za skalą systemu, nagłówki rosną
  wolniej niż treść (`SsTypeScale`), cele dotykowe min. 48 dp.
- Komponenty wspólne: puste stany (`SsEmptyState`), szkielety
  (`SsSkeletonCard`, statyczne przy reduced-motion), wyszukiwanie bez
  ogonków (`SsSearchField`/`ssMatchesSearch`), długie przytrzymanie =
  szybkie akcje (`SsQuickActionsBox`, propozycja 14; kliknięcie zawsze
  działa, gest jest dodatkiem), onboarding (`SsOnboardingSheet`),
  tryb zawodów bez talerzy (`SsCompetitionMode`).
- Nowe zachowanie jest za flagami: `design_2_0`, `quick_actions`,
  `widget_attendance`, `onboarding`, `competition_mode`.

## Konsekwencje

- Widżet (propozycja 15) pokazuje plan + obecność/serię; dane zapisuje
  aplikacja, widżet nie ma sieci ani sesji.
- Web nie był ruszany w tym pakiecie; parytet nazw tokenów jest
  kontraktem do zastosowania po stronie weba osobno.
