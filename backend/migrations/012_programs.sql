-- Etap B: program miesięczny / wielomiesięczny.
-- Program (np. 12 tygodni) składa się z bloków (akumulacja / intensyfikacja /
-- deload / start) i tygodni z celem oraz progresją. Generowanie tworzy kopie
-- planów z szablonu tygodnia z zastosowaną progresją tygodnia i przypisania
-- powiązane z programem/blokiem/tygodniem (source = 'program').
-- Widoczność zawodnika: '14_days' (sesje programu do 14 dni w przód) albo
-- 'block' (cały opublikowany blok); bloki nieopublikowane są ukryte.

create table programs (
    id uuid primary key default gen_random_uuid(),
    coach_id uuid not null references users (id) on delete restrict,
    athlete_id uuid references athletes (user_id) on delete cascade,
    group_id uuid references groups (id) on delete set null,
    name text not null,
    weeks integer not null check (weeks between 1 and 52),
    start_date date not null,
    status text not null default 'draft'
        check (status in ('draft', 'published', 'archived')),
    visibility text not null default '14_days'
        check (visibility in ('14_days', 'block')),
    template_id uuid references week_templates (id) on delete set null,
    notes text not null default '',
    created_by uuid references users (id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index programs_coach_idx on programs (coach_id, status);
create index programs_athlete_idx on programs (athlete_id, status);

create table program_blocks (
    id uuid primary key default gen_random_uuid(),
    program_id uuid not null references programs (id) on delete cascade,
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
    id uuid primary key default gen_random_uuid(),
    program_id uuid not null references programs (id) on delete cascade,
    block_id uuid references program_blocks (id) on delete set null,
    week_no integer not null check (week_no >= 1),
    goal text not null default '',
    -- Progresja tygodnia względem tygodnia bazowego (szablonu):
    -- percent_delta: punkty procentowe do obciążeń % (np. +2.5/tydzień
    -- kumulowane przez kreator), kg_delta: kg do obciążeń kg,
    -- sets_delta / reps_delta: zmiana serii/powtórzeń,
    -- deload: mnożnik obciążenia (np. 0.7), test: sprawdzian.
    percent_delta double precision not null default 0,
    kg_delta double precision not null default 0,
    sets_delta integer not null default 0,
    reps_delta integer not null default 0,
    deload_factor double precision,
    is_test boolean not null default false,
    unique (program_id, week_no)
);

alter table plan_assignments
    add column program_id uuid references programs (id) on delete set null,
    add column program_block_id uuid references program_blocks (id) on delete set null,
    add column program_week_no integer;
create index plan_assignments_program_idx
    on plan_assignments (program_id, program_week_no, assigned_date);
