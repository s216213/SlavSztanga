# SlavSztanga — web

Next.js + React + TypeScript + Tailwind, menedżer pakietów **pnpm**.
Klient API backendu (`../backend`); trener pracuje tu na desktopie,
zawodnik może korzystać z tej samej strony na telefonie, superadmin
istnieje tylko w webie. Bez publicznej rejestracji — konta zakłada
trener/administrator.

## Dev lokalnie

Całą platformę (backend SQLite + web) stawia z korzenia repo:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev.ps1
```

Sam web (backend musi już działać na `http://127.0.0.1:8080`):

```bash
pnpm install
pnpm dev
```

Strona: http://localhost:3000. `NEXT_PUBLIC_API_URL` zostaw puste —
przeglądarka woła API pod tą samą domeną (w dev przez proxy Next).

## Testy i build

```bash
pnpm test
pnpm lint
pnpm build
```

## Produkcja

Obraz buduje `Dockerfile` w tym katalogu (standalone Next), deploy
robi `infra/deploy.sh` na VM po zielonym CI — patrz
[`../docs/deploy.md`](../docs/deploy.md) i
[`../docs/OPERACJE.md`](../docs/OPERACJE.md). Wersja aplikacji
pochodzi z `../VERSION.toml`, nie z `package.json` ręcznie.
