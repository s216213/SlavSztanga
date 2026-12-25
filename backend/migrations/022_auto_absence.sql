-- Automatyczne nieobecności: harmonogram treningów klubu/grupy.
-- Tick backendu 3 h po końcu sesji oznacza nieobecność (auto=true)
-- zawodnikom bez wpisu obecności i bez dziennika na ten dzień.
-- Edycja trenera przez PUT /attendance zdejmuje auto.

create table training_schedule (
    id uuid primary key default gen_random_uuid(),
    club_id uuid not null references clubs (id) on delete cascade,
    group_id uuid references groups (id) on delete cascade,
    weekday smallint not null check (weekday between 1 and 7),
    start_time text not null check (start_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    end_time text not null check (end_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    active boolean not null default true,
    created_by uuid references users (id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    check (end_time > start_time)
);

create index training_schedule_club_idx
    on training_schedule (club_id, weekday) where active;

alter table attendance
    add column auto boolean not null default false;
-- Wpis automatyczny nie ma autora.
alter table attendance
    alter column marked_by drop not null;

-- Dedup zbiorczego powiadomienia trenera: raz na sesję i trenera.
create table auto_absence_notifications (
    coach_id uuid not null references users (id) on delete cascade,
    session_date date not null,
    schedule_id uuid not null references training_schedule (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (coach_id, session_date, schedule_id)
);
