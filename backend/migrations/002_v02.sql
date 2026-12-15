-- v0.2: archiwum, profil, serie, komentarze, procent z innego ćwiczenia.
-- Kolumny dopisywane, istniejące wiersze zostają.

alter table users add column archived_at timestamptz;

alter table athletes add column birth_date date;
alter table athletes add column training_days text not null default '1,3,5';

alter table plan_items add column percent_exercise_id uuid references exercises (id) on delete set null;
alter table plan_items add column tempo text not null default '';
alter table plan_items add column complex_key text not null default '';
alter table plan_items add column set_loads text not null default '';

alter table plan_assignments add column archived_at timestamptz;

alter table log_sets add column success boolean not null default true;

alter table personal_records add column archived_at timestamptz;

alter table attendance add column late boolean not null default false;
alter table attendance add column excused boolean not null default false;
alter table attendance add column note text not null default '';

alter table achievements add column archived_at timestamptz;

create table workout_comments (
    id uuid primary key default gen_random_uuid(),
    log_id uuid not null references workout_logs (id) on delete cascade,
    author_id uuid not null references users (id) on delete restrict,
    body text not null,
    created_at timestamptz not null default now()
);

create index workout_comments_log_idx on workout_comments (log_id, created_at);
create index plan_assignments_active_idx on plan_assignments (athlete_id, assigned_date) where archived_at is null;
create index personal_records_active_idx on personal_records (athlete_id, lift) where archived_at is null;
