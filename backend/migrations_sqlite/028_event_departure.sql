-- Zawody całodniowe + godzina wyjazdu (SQLite dev; produkcja: PostgreSQL).
-- Patrz PG 028. Normalizacja do północy UTC dnia z starts_at (dev).

alter table events add column departure_at text;
alter table events add column departure_place text not null default '';

update events
set starts_at = substr(starts_at, 1, 10) || 'T00:00:00Z',
    ends_at = null
where kind = 'competition';
