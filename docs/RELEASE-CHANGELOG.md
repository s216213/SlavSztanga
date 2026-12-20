# Prawdziwy changelog w GitHub Release i aplikacjach

Opis wydania w GitHub Release (i w aplikacjach mobilnych, które go
pokazują) ma pochodzić z sekcji bieżącej wersji w `CHANGELOG.md`
w korzeniu repo, zamiast stałego tekstu z `--notes`.

Integracja GitHub Muse nie może edytować `.github/workflows/`,
więc poniższy fragment wkleja właściciel repo raz, ręcznie.

## Co zmienić w `.github/workflows/release.yml`

W kroku „Tag i GitHub Release” zamień ostatnie wywołanie
`gh release create ... --notes "..."` na wersję z `--notes-file`:

```yaml
          VERSION="${{ steps.ver.outputs.version }}"
          awk -v ver="$VERSION" '
            $0 ~ "^## " ver " " {found=1; next}
            found && /^## / {exit}
            found {print}
          ' CHANGELOG.md > /tmp/release-notes.md
          if [ ! -s /tmp/release-notes.md ]; then
            echo "Wydanie platformy $VERSION." > /tmp/release-notes.md
          fi
          {
            echo ""
            echo "APK podpisany tym samym keystore co poprzednie wydania — wymagane do aktualizacji w aplikacji."
          } >> /tmp/release-notes.md
          gh release create "${{ steps.ver.outputs.tag }}" \
            slavsztanga.apk \
            slavsztanga-trener.apk \
            --title "SlavSztanga ${{ steps.ver.outputs.version }}" \
            --notes-file /tmp/release-notes.md
```

Uwagi:

- Jeśli w `CHANGELOG.md` nie ma sekcji bieżącej wersji, opisem będzie
  krótki tekst zastępczy — wydanie się nie wysypie.
- Sekcja wersji w `CHANGELOG.md` ma format `## X.Y.Z — RRRR-MM-DD`;
  awk wycina wszystko od tego nagłówka do następnego `## `.
- Przy okazji tego samego wklejania warto domknąć fragmenty AAB
  i android-36 ze ściągi Google Play (`docs/google-play/README.md`,
  sekcja 5), jeśli jeszcze nie są wklejone.

## Zasada na przyszłość

Każde wydanie dopisuje sekcję na górze `CHANGELOG.md` (najnowsza
pierwsza) w tym samym commicie co podbicie wersji w `VERSION.toml`.
