-- Ukryte konto (przełącza tylko superadmin w panelu admina): działa
-- normalnie dla właściciela, ale nie widnieje dla innych na listach
-- zawodników, rankingu, grupach, dashboardzie, statystykach klubu,
-- team-sinclair, search, podsumowaniu tygodnia i auto-nieobecnościach,
-- a jego powiadomienia do innych są wyłączone (jak mute globalny).

alter table users
    add column hidden boolean not null default false;
