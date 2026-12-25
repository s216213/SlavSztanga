-- Ukryte konto (SQLite dev; produkcja: PostgreSQL). Patrz PG 023.

alter table users
    add column hidden integer not null default 0;
