-- Etap B: program miesięczny / wielomiesięczny (SQLite dev).
-- Odpowiednik migracji 012_programs.sql dla PostgreSQL.

create table programs (
    id blob primary key default (randomblob(16)),
    coach_id blob not null references users (id) on delete restrict,
    athlete_id blob references athletes (user_id) on delete cascade,
    group_id blob references groups (id) on delete set null,
    name text not null,
    weeks integer not null check (weeks between 1 and 52),
    start_date date not null,
    status text not null default 'draft'
        check (status in ('draft', 'published', 'archived')),
    visibility text not null default '14_days'
        check (visibility in ('14_days', 'block')),
    template_id blob references week_templates (id) on delete set null,
    notes text not null default '',
    created_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
create index programs_coach_idx on programs (coach_id, status);
create index programs_athlete_idx on programs (athlete_id, status);

create table program_blocks (
    id blob primary key default (randomblob(16)),
    program_id blob not null references programs (id) on delete cascade,
    kind text not null
        check (kind in ('accumulation', 'intensification', 'deload', 'competition')),
    name text not null default '',
    start_week integer not null check (start_week >= 1),
    end_week integer not null check (end_week >= start_week),
    goal text not null default '',
    status text not null default 'draft'
        check (status in ('draft', 'published', 'cancelled')),
    sort_order integer not null default 0
);
create index program_blocks_program_idx on program_blocks (program_id, sort_order);

create table program_weeks (
    id blob primary key default (randomblob(16)),
    program_id blob not null references programs (id) on delete cascade,
    block_id blob references program_blocks (id) on delete set null,
    week_no integer not null check (week_no >= 1),
    goal text not null default '',
    percent_delta real not null default 0,
    kg_delta real not null default 0,
    sets_delta integer not null default 0,
    reps_delta integer not null default 0,
    deload_factor real,
    is_test integer not null default 0,
    unique (program_id, week_no)
);

alter table plan_assignments add column program_id blob references programs (id) on delete set null;
alter table plan_assignments add column program_block_id blob references program_blocks (id) on delete set null;
alter table plan_assignments add column program_week_no integer;
create index plan_assignments_program_idx
    on plan_assignments (program_id, program_week_no, assigned_date);
