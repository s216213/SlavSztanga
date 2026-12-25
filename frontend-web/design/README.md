# Tokeny SlavSztanga 2.0 (web)

Jedno źródło prawdy: `tokens.css` (własne zmienne `--ss-*`, One UI x M3 Expressive).
`app/globals.css` importuje tokeny i mapuje legacy zmienne (`--bg`, `--card`, …)
na `--ss-*`, więc istniejące ekrany nie wymagają przepisywania klas.

## Zasady

- **Motyw (26):** `data-theme="light" | "dark" | "system"`. Systemowy działa
  czystym CSS (`prefers-color-scheme`), bez JS. Domyślnie ciemny (marka:
  ciemny + limonka + Inter). Wybór: Konto i ustawienia albo przełącznik
  w nagłówku (cykl ciemny → jasny → systemowy), zapis w `localStorage`
  (`slavsztanga.theme`), stosowany przed pierwszym malowaniem w `app/layout.tsx`.
- **Karty tylko gdzie trzeba (22):** hero/statystyki = karta
  (`--ss-radius-lg` 22 px); zwykłe listy = lista grupowana
  (`GroupedList`/`GroupRow` z `components/ui.tsx`, klasy `.ss-group`/`.ss-row`).
- **Ikony (24):** jeden styl — siatka 24×24, obrys 1,8, zaokrąglone końce
  (`Icon` w `components/ui.tsx`, `--ss-icon-size: 24px`). Nowe ikony dopisuj
  w tym samym języku kreski, nie mieszaj zestawów.
- **Czcionka dynamiczna (27):** `data-font-scale="s|m|l|xl"`
  (0,9 / 1 / 1,125 / 1,25), skaluje `rem` i `--ss-text-*`.
  Wybór w ustawieniach, zapis `slavsztanga.font-scale`.
- **Puste stany premium (29) + akcja (7):** `Empty` z ikoną, poświatą akcentu
  i jedną akcją (link albo przycisk). Pusty stan bez następnego kroku to błąd.
- **Szkielety (30):** `Pending`/`SkeletonList`/`SkeletonCards` mają kształt
  docelowego ekranu (lista grupowana / karty statystyk), szanują
  `prefers-reduced-motion`.
- **Ruch:** `--ss-ease` (M3 emphasized-decelerate), 150/300/450 ms.
- **Minimalizm:** jedna główna akcja na ekran, formularze w modalach,
  rozszerzanie przez zakładki/segmenty (`Segmented`) i menu.

Logika wyglądu: `lib/appearance.ts` (+ test `lib/appearance.test.ts`).
