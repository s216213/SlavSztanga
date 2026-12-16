-- Kalendarz zawodów i wydarzeń: wydarzenia trenera oraz zgłoszenia/starty
-- zawodników z deklaracjami, ważeniem i wynikami.
create table events (
    id uuid primary key default gen_random_uuid(),
    coach_id uuid not null references users (id) on delete cascade,
    name text not null,
    kind text not null default 'competition'
        check (kind in ('competition', 'camp', 'medical', 'other')),
    starts_at timestamptz not null,
    ends_at timestamptz,
    location text not null default '',
    organizer text not null default '',
    description text not null default '',
    url text,
    registration_deadline timestamptz,
    categories text not null default '',
    status text not null default 'draft'
        check (status in ('draft', 'published', 'cancelled', 'finished')),
    visibility text not null default 'all'
        check (visibility in ('all', 'group', 'selected')),
    group_id uuid references groups (id) on delete set null,
    archived_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index events_coach_idx on events (coach_id, starts_at);
create index events_starts_idx on events (starts_at);

create table event_entries (
    event_id uuid not null references events (id) on delete cascade,
    athlete_id uuid not null references users (id) on delete cascade,
    status text not null default 'invited'
        check (status in ('invited', 'confirmed', 'declined', 'registered', 'withdrawn')),
    weight_category text,
    declared_snatch_kg double precision,
    declared_clean_and_jerk_kg double precision,
    body_weight_kg double precision,
    snatch_kg double precision,
    clean_and_jerk_kg double precision,
    place integer,
    note text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    primary key (event_id, athlete_id)
);

create index event_entries_athlete_idx on event_entries (athlete_id);
