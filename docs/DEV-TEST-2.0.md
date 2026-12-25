# SlavSztanga 2.0 dev-test

Produkcja 1.9.1 zostaje na `main`. Praca 2.0 idzie na branch `dev`, osobny stack OCI profil `dev-test`, domena `dev-test.slav-sztanga.duckdns.org`, osobna baza/Redis/wolumen/sekrety `.env.dev-test`, limity RAM/CPU, seed TEST, FCM wyłączone dopóki Jakub nie włączy osobno. Play: tylko ścieżka `internal`, nigdy `alpha` z dev. Promocja: świadomy merge `dev -> main` po bramie jakości, potem zwykły Release/Deploy/Play alpha. Hotfix produkcji wraca back-merge `main -> dev`.

Wymaga Jakuba: DNS DuckDNS dla dev-test, sekrety `.env.dev-test` na VM (JWT, superadmin, hasło bazy), testerzy Play internal, ewentualna wklejka workflow jeśli konektor odrzuci `.github/workflows`.
