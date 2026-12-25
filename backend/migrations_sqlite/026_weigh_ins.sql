-- Ważenie przed zawodami (SQLite dev; produkcja: PostgreSQL).
-- Patrz migracja PG 026.

create table weigh_ins (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    event_id blob not null references events (id) on delete cascade,
    checkpoint text not null default 'manual'
        check (checkpoint in ('14d', '7d', '1d', 'manual')),
    bodyweight_kg real not null
        check (bodyweight_kg > 20 and bodyweight_kg < 300),
    created_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index weigh_ins_checkpoint_idx
    on weigh_ins (athlete_id, event_id, checkpoint)
    where checkpoint <> 'manual';
create index weigh_ins_event_idx on weigh_ins (event_id, athlete_id);

create table weigh_in_reminder_sent (
    event_id blob not null references events (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    checkpoint text not null check (checkpoint in ('14d', '7d', '1d')),
    sent_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (event_id, athlete_id, checkpoint)
);
