-- Plik dev (SQLite). Produkcja: migrations/001_init.sql i PostgreSQL.
-- SlavSztanga: schemat dziennika dwuboju olimpijskiego.

create table users (
    id blob primary key default (randomblob(16)),
    login text not null unique,
    password_hash text not null,
    display_name text not null,
    role text not null check (role in ('superadmin', 'coach', 'athlete')),
    sex text check (sex in ('male', 'female')),
    must_change_password integer not null default 0,
    blocked integer not null default 0,
    session_version integer not null default 0,
    has_athlete_profile integer not null default 0,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create table groups (
    id blob primary key default (randomblob(16)),
    coach_id blob not null references users (id) on delete cascade,
    name text not null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index groups_coach_name_idx on groups (coach_id, lower(name));

create table athletes (
    user_id blob primary key references users (id) on delete cascade,
    coach_id blob not null references users (id) on delete restrict,
    group_id blob references groups (id) on delete set null,
    weight_category text,
    plan_visibility text not null default 'today_and_tomorrow_after_18'
        check (plan_visibility in ('today_only', 'today_and_tomorrow_after_18', 'full_week')),
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index athletes_coach_idx on athletes (coach_id);
create index athletes_group_idx on athletes (group_id);

create table tags (
    id blob primary key default (randomblob(16)),
    name text not null,
    seed_key text unique,
    archived_at text,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index tags_name_active_idx on tags (lower(name)) where archived_at is null;

create table exercises (
    id blob primary key default (randomblob(16)),
    name text not null,
    description text not null default '',
    category text not null check (category in ('rwanie', 'podrzut', 'przysiad', 'ciag', 'wyciskanie', 'akcesoria')),
    video_url text,
    record_lift text check (record_lift in ('snatch', 'clean_and_jerk', 'back_squat', 'front_squat', 'deadlift')),
    seed_key text unique,
    archived_at text,
    created_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index exercises_name_active_idx on exercises (lower(name)) where archived_at is null;

create table exercise_tags (
    exercise_id blob not null references exercises (id) on delete cascade,
    tag_id blob not null references tags (id) on delete cascade,
    primary key (exercise_id, tag_id)
);

create table plans (
    id blob primary key default (randomblob(16)),
    coach_id blob not null references users (id) on delete cascade,
    name text not null,
    kind text not null default 'day' check (kind in ('day', 'template')),
    notes text not null default '',
    archived_at text,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index plans_coach_idx on plans (coach_id);

create table plan_items (
    id blob primary key default (randomblob(16)),
    plan_id blob not null references plans (id) on delete cascade,
    exercise_id blob not null references exercises (id) on delete restrict,
    sort_order integer not null,
    sets integer not null check (sets between 1 and 50),
    reps integer not null check (reps between 0 and 100),
    load_type text not null check (load_type in ('kg', 'percent')),
    load_value real not null check (load_value >= 0 and load_value <= 500),
    percent_basis text check (percent_basis in ('snatch', 'clean_and_jerk', 'back_squat', 'front_squat', 'deadlift')),
    rest_seconds integer not null default 0 check (rest_seconds between 0 and 3600),
    notes text not null default ''
);

create index plan_items_plan_idx on plan_items (plan_id, sort_order);

create table plan_assignments (
    id blob primary key default (randomblob(16)),
    plan_id blob not null references plans (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    assigned_date date not null,
    group_id blob references groups (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index plan_assignments_athlete_date_idx on plan_assignments (athlete_id, assigned_date);

create table week_templates (
    id blob primary key default (randomblob(16)),
    coach_id blob not null references users (id) on delete cascade,
    name text not null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create table week_template_days (
    template_id blob not null references week_templates (id) on delete cascade,
    weekday integer not null check (weekday in (1, 3, 5)),
    plan_id blob not null references plans (id) on delete restrict,
    primary key (template_id, weekday)
);

create table workout_logs (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    session_date date not null,
    assignment_id blob references plan_assignments (id) on delete set null,
    wellbeing integer check (wellbeing between 1 and 5),
    notes text not null default '',
    client_id blob,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index workout_logs_client_idx on workout_logs (athlete_id, client_id) where client_id is not null;
create index workout_logs_athlete_date_idx on workout_logs (athlete_id, session_date);

create table log_sets (
    id blob primary key default (randomblob(16)),
    log_id blob not null references workout_logs (id) on delete cascade,
    exercise_id blob not null references exercises (id) on delete restrict,
    set_index integer not null,
    reps integer not null check (reps between 0 and 100),
    weight_kg real not null check (weight_kg >= 0 and weight_kg <= 500),
    rpe real check (rpe is null or (rpe >= 1 and rpe <= 10)),
    skipped integer not null default 0,
    notes text not null default '',
    confirm_record integer not null default 0
);

create index log_sets_log_idx on log_sets (log_id, set_index);

create table personal_records (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    lift text not null check (lift in ('snatch', 'clean_and_jerk', 'total', 'back_squat', 'front_squat', 'deadlift')),
    weight_kg real not null check (weight_kg > 0 and weight_kg <= 500),
    achieved_on date not null,
    log_set_id blob references log_sets (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index personal_records_set_idx on personal_records (log_set_id) where log_set_id is not null;
create index personal_records_athlete_lift_idx on personal_records (athlete_id, lift, weight_kg desc);

create table body_weight_entries (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    weight_kg real not null check (weight_kg > 20 and weight_kg < 300),
    recorded_on date not null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    unique (athlete_id, recorded_on)
);

create table attendance (
    athlete_id blob not null references athletes (user_id) on delete cascade,
    session_date date not null,
    present integer not null,
    marked_by blob not null references users (id) on delete restrict,
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (athlete_id, session_date)
);

create table achievements (
    id blob primary key default (randomblob(16)),
    seed_key text unique,
    name text not null,
    description text not null,
    category text not null,
    rule text not null,
    active integer not null default 1,
    sort_order integer not null default 0,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create table athlete_achievements (
    athlete_id blob not null references athletes (user_id) on delete cascade,
    achievement_id blob not null references achievements (id) on delete cascade,
    earned_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (athlete_id, achievement_id)
);

create table notifications (
    id blob primary key default (randomblob(16)),
    user_id blob not null references users (id) on delete cascade,
    kind text not null,
    title text not null,
    body text not null,
    read_at text,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index notifications_user_idx on notifications (user_id, created_at desc);

create table device_tokens (
    id blob primary key default (randomblob(16)),
    user_id blob not null references users (id) on delete cascade,
    token text not null unique,
    platform text not null default 'android',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create table reminder_sent (
    athlete_id blob not null references athletes (user_id) on delete cascade,
    session_date date not null,
    primary key (athlete_id, session_date)
);

create table refresh_tokens (
    id blob primary key default (randomblob(16)),
    user_id blob not null references users (id) on delete cascade,
    token_hash text not null unique,
    family_id blob not null,
    expires_at text not null,
    revoked_at text,
    replaced_by blob,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index refresh_tokens_user_idx on refresh_tokens (user_id);
create index refresh_tokens_family_idx on refresh_tokens (family_id);

create table audit_log (
    id blob primary key default (randomblob(16)),
    actor_id blob references users (id) on delete set null,
    action text not null,
    entity text not null,
    entity_id blob,
    details text not null default '{}',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index audit_log_created_idx on audit_log (created_at desc);

create table platform_settings (
    key text primary key,
    value text not null
);
