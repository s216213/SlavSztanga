-- Kalendarz zawodów i wydarzeń (SQLite dev; produkcja: PostgreSQL).
create table events (
    id blob primary key default (randomblob(16)),
    coach_id blob not null references users (id) on delete cascade,
    name text not null,
    kind text not null default 'competition'
        check (kind in ('competition', 'camp', 'medical', 'other')),
    starts_at text not null,
    ends_at text,
    location text not null default '',
    organizer text not null default '',
    description text not null default '',
    url text,
    registration_deadline text,
    categories text not null default '',
    status text not null default 'draft'
        check (status in ('draft', 'published', 'cancelled', 'finished')),
    visibility text not null default 'all'
        check (visibility in ('all', 'group', 'selected')),
    group_id blob references groups (id) on delete set null,
    archived_at text,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index events_coach_idx on events (coach_id, starts_at);
create index events_starts_idx on events (starts_at);

create table event_entries (
    event_id blob not null references events (id) on delete cascade,
    athlete_id blob not null references users (id) on delete cascade,
    status text not null default 'invited'
        check (status in ('invited', 'confirmed', 'declined', 'registered', 'withdrawn')),
    weight_category text,
    declared_snatch_kg real,
    declared_clean_and_jerk_kg real,
    body_weight_kg real,
    snatch_kg real,
    clean_and_jerk_kg real,
    place integer,
    note text not null default '',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (event_id, athlete_id)
);

create index event_entries_athlete_idx on event_entries (athlete_id);
