-- Rekord klubu wg punktów Sinclaira i tygodniowe podsumowanie trenera
-- (SQLite dev; produkcja: PostgreSQL). Patrz migracja PG 017.

create table club_sinclair_notifications (
    club_id blob not null references clubs (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    sinclair_x100 integer not null check (sinclair_x100 > 0),
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (club_id, athlete_id, sinclair_x100)
);

create table weekly_summaries (
    coach_id blob not null references users (id) on delete cascade,
    week_start text not null,
    summary text not null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (coach_id, week_start)
);
