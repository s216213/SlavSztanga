-- Etap A: miejsce treningu i sesje.
-- Przypisanie planu = sesja: miejsce (klub / siłownia publiczna / dom / inne
-- + własna nazwa), godzina rozpoczęcia i typ sesji (klubowa / dodatkowa /
-- własna / regeneracja). Sesje pozaklubowe dodane przez zawodnika czekają
-- na potwierdzenie trenera (confirmation_status = 'pending').
-- Wpis dziennika niesie snapshot miejsca/typu/godziny (domyślnie z sesji).
-- Szablon tygodnia może mieć kilka sesji tego samego dnia (np. rano klub,
-- wieczorem siłownia publiczna), a jego zastosowanie na N tygodni jest
-- rejestrowane w week_template_applications (anty-duplikat tygodnia).
-- Obecność może być oznaczana per sesja (assignment_id); stare oznaczenia
-- dzienne (assignment_id null) zostają i działają jak dotychczas.

alter table plan_assignments
    add column location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other')),
    add column location_name text not null default '',
    add column session_type text not null default 'club'
        check (session_type in ('club', 'additional', 'own', 'recovery')),
    add column starts_at_time text
        check (starts_at_time is null or starts_at_time ~ '^[0-2][0-9]:[0-5][0-9]$'),
    add column source text not null default 'coach'
        check (source in ('coach', 'athlete', 'template', 'program')),
    add column confirmation_status text not null default 'confirmed'
        check (confirmation_status in ('confirmed', 'pending', 'rejected')),
    add column created_by uuid references users (id) on delete set null;
create index plan_assignments_location_idx
    on plan_assignments (athlete_id, location_type, assigned_date);
create index plan_assignments_pending_idx
    on plan_assignments (confirmation_status, assigned_date)
    where confirmation_status = 'pending';

alter table workout_logs
    add column location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other')),
    add column location_name text not null default '',
    add column session_type text not null default 'club'
        check (session_type in ('club', 'additional', 'own', 'recovery')),
    add column starts_at_time text
        check (starts_at_time is null or starts_at_time ~ '^[0-2][0-9]:[0-5][0-9]$'),
    add column title text not null default '';
create index workout_logs_location_idx
    on workout_logs (athlete_id, location_type, session_date);

-- Szablon tygodnia: kilka sesji dziennie + miejsce/typ/godzina per wpis.
alter table week_template_days drop constraint week_template_days_pkey;
alter table week_template_days
    add column id uuid not null default gen_random_uuid(),
    add column location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other')),
    add column location_name text not null default '',
    add column session_type text not null default 'club'
        check (session_type in ('club', 'additional', 'own', 'recovery')),
    add column starts_at_time text
        check (starts_at_time is null or starts_at_time ~ '^[0-2][0-9]:[0-5][0-9]$'),
    add column sort_order integer not null default 0;
alter table week_template_days add primary key (id);
create index week_template_days_template_idx
    on week_template_days (template_id, weekday, sort_order);

create table week_template_applications (
    id uuid primary key default gen_random_uuid(),
    template_id uuid not null references week_templates (id) on delete cascade,
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    week_start date not null,
    weeks integer not null default 1 check (weeks between 1 and 16),
    created_by uuid references users (id) on delete set null,
    created_at timestamptz not null default now(),
    unique (template_id, athlete_id, week_start)
);

-- Obecność per sesja: id jako PK, assignment_id opcjonalny.
alter table attendance drop constraint attendance_pkey;
alter table attendance
    add column id uuid not null default gen_random_uuid(),
    add column assignment_id uuid references plan_assignments (id) on delete set null,
    add column location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other'));
alter table attendance add primary key (id);
create unique index attendance_assignment_idx
    on attendance (athlete_id, assignment_id) where assignment_id is not null;
create unique index attendance_day_idx
    on attendance (athlete_id, session_date) where assignment_id is null;
create index attendance_athlete_date_idx on attendance (athlete_id, session_date);
