-- Etap A: miejsce treningu i sesje (SQLite dev; produkcja: PostgreSQL).
-- Odpowiednik migracji 011_sessions.sql dla PostgreSQL.

alter table plan_assignments add column location_type text not null default 'club'
    check (location_type in ('club', 'public_gym', 'home', 'other'));
alter table plan_assignments add column location_name text not null default '';
alter table plan_assignments add column session_type text not null default 'club'
    check (session_type in ('club', 'additional', 'own', 'recovery'));
alter table plan_assignments add column starts_at_time text;
alter table plan_assignments add column source text not null default 'coach'
    check (source in ('coach', 'athlete', 'template', 'program'));
alter table plan_assignments add column confirmation_status text not null default 'confirmed'
    check (confirmation_status in ('confirmed', 'pending', 'rejected'));
alter table plan_assignments add column created_by blob references users (id) on delete set null;
create index plan_assignments_location_idx
    on plan_assignments (athlete_id, location_type, assigned_date);
create index plan_assignments_pending_idx
    on plan_assignments (confirmation_status, assigned_date)
    where confirmation_status = 'pending';

alter table workout_logs add column location_type text not null default 'club'
    check (location_type in ('club', 'public_gym', 'home', 'other'));
alter table workout_logs add column location_name text not null default '';
alter table workout_logs add column session_type text not null default 'club'
    check (session_type in ('club', 'additional', 'own', 'recovery'));
alter table workout_logs add column starts_at_time text;
alter table workout_logs add column title text not null default '';
create index workout_logs_location_idx
    on workout_logs (athlete_id, location_type, session_date);

-- Szablon tygodnia: kilka sesji dziennie + miejsce/typ/godzina per wpis.
create table week_template_days_new (
    id blob primary key default (randomblob(16)),
    template_id blob not null references week_templates (id) on delete cascade,
    weekday integer not null check (weekday between 1 and 7),
    plan_id blob not null references plans (id) on delete restrict,
    location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other')),
    location_name text not null default '',
    session_type text not null default 'club'
        check (session_type in ('club', 'additional', 'own', 'recovery')),
    starts_at_time text,
    sort_order integer not null default 0
);
insert into week_template_days_new (template_id, weekday, plan_id)
    select template_id, weekday, plan_id from week_template_days;
drop table week_template_days;
alter table week_template_days_new rename to week_template_days;
create index week_template_days_template_idx
    on week_template_days (template_id, weekday, sort_order);

create table week_template_applications (
    id blob primary key default (randomblob(16)),
    template_id blob not null references week_templates (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    week_start date not null,
    weeks integer not null default 1 check (weeks between 1 and 16),
    created_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    unique (template_id, athlete_id, week_start)
);

-- Obecność per sesja: id jako PK, assignment_id opcjonalny.
create table attendance_new (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    session_date date not null,
    assignment_id blob references plan_assignments (id) on delete set null,
    location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other')),
    present integer not null,
    marked_by blob not null references users (id) on delete restrict,
    late integer not null default 0,
    excused integer not null default 0,
    note text not null default '',
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
insert into attendance_new
    (athlete_id, session_date, present, marked_by, late, excused, note, updated_at)
    select athlete_id, session_date, present, marked_by, late, excused, note, updated_at
    from attendance;
drop table attendance;
alter table attendance_new rename to attendance;
create unique index attendance_assignment_idx
    on attendance (athlete_id, assignment_id) where assignment_id is not null;
create unique index attendance_day_idx
    on attendance (athlete_id, session_date) where assignment_id is null;
create index attendance_athlete_date_idx on attendance (athlete_id, session_date);
