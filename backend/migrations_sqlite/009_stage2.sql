-- Etap 2 (SQLite dev; produkcja: PostgreSQL): plan startu, progresja, gotowość.

create table event_start_plans (
    event_id blob not null references events (id) on delete cascade,
    athlete_id blob not null references users (id) on delete cascade,
    bar_kg real not null default 20 check (bar_kg in (15, 20)),
    collar_kg real not null default 0 check (collar_kg >= 0 and collar_kg <= 5),
    notes text not null default '',
    updated_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (event_id, athlete_id)
);

create table event_start_steps (
    id blob primary key default (randomblob(16)),
    event_id blob not null,
    athlete_id blob not null,
    lift text not null check (lift in ('snatch', 'clean_and_jerk')),
    kind text not null check (kind in ('warmup', 'attempt')),
    sort_order integer not null check (sort_order between 1 and 30),
    weight_kg real not null check (weight_kg > 0 and weight_kg <= 500),
    reps integer not null default 1 check (reps between 1 and 20),
    minutes_before integer check (minutes_before is null or minutes_before between 0 and 240),
    note text not null default '',
    foreign key (event_id, athlete_id)
        references event_start_plans (event_id, athlete_id) on delete cascade
);

create index event_start_steps_plan_idx
    on event_start_steps (event_id, athlete_id, lift, kind, sort_order);

create table progression_proposals (
    id blob primary key default (randomblob(16)),
    coach_id blob not null references users (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    exercise_id blob not null references exercises (id) on delete cascade,
    current_kg real not null check (current_kg > 0 and current_kg <= 500),
    proposed_kg real not null check (proposed_kg > 0 and proposed_kg <= 500),
    delta_kg real not null,
    delta_percent real not null,
    direction text not null check (direction in ('up', 'hold', 'deload')),
    rationale text not null,
    success_sets integer not null default 0,
    failed_sets integer not null default 0,
    success_rate real not null default 0,
    based_from text not null,
    based_to text not null,
    status text not null default 'pending'
        check (status in ('pending', 'accepted', 'rejected')),
    applied_assignments integer not null default 0,
    decided_by blob references users (id) on delete set null,
    decided_at text,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index progression_pending_idx
    on progression_proposals (athlete_id, exercise_id) where status = 'pending';
create index progression_coach_status_idx
    on progression_proposals (coach_id, status, created_at desc);
create index progression_athlete_idx
    on progression_proposals (athlete_id, created_at desc);

create table readiness_checkins (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    checkin_date text not null,
    sleep_hours real not null check (sleep_hours >= 0 and sleep_hours <= 16),
    sleep_quality integer not null check (sleep_quality between 1 and 5),
    pain integer not null check (pain between 1 and 5),
    fatigue integer not null check (fatigue between 1 and 5),
    score integer not null check (score between 0 and 100),
    note text not null default '',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    unique (athlete_id, checkin_date)
);

create index readiness_athlete_date_idx
    on readiness_checkins (athlete_id, checkin_date desc);
