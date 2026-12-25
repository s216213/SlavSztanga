-- Slug zawodnika (SQLite dev; produkcja: PostgreSQL). Patrz PG 021.

alter table athletes add column slug text;

create unique index athletes_slug_idx
    on athletes (slug)
    where slug is not null;
