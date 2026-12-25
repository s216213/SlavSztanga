-- Historia startów zawodnika (SQLite dev; produkcja: PostgreSQL).
-- Patrz migracja PG 025. Próby = JSON w tekście.

create table athlete_starts (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    date date not null,
    competition_name text not null,
    category text,
    snatch_attempts text not null default '[]',
    snatch_result_kg real,
    cj_attempts text not null default '[]',
    cj_result_kg real,
    total_kg real not null default 0,
    sinclair real,
    bodyweight_kg real
        check (bodyweight_kg is null or (bodyweight_kg > 20 and bodyweight_kg < 300)),
    place integer check (place is null or (place >= 1 and place <= 999)),
    note text not null default '',
    historical integer not null default 1,
    created_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index athlete_starts_athlete_idx on athlete_starts (athlete_id, date desc);
