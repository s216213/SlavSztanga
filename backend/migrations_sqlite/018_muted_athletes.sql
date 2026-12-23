-- Wyciszenie zawodnika przez trenera (SQLite dev; produkcja:
-- PostgreSQL). Patrz migracja PG 018.

create table muted_athletes (
    coach_id blob not null references users (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (coach_id, athlete_id)
);
