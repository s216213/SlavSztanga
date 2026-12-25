-- Historia startów zawodnika (także sprzed platformy, uzupełniana przez
-- trenera). Próby trzymamy jako jsonb: [{"kg": 80, "success": true}, ...]
-- (maks. 3 na bój). Wynik boju, dwubój i Sinclair liczy backend przy
-- zapisie (wynik z prób albo podany wprost, gdy prób nie znamy).

create table athlete_starts (
    id uuid primary key default gen_random_uuid(),
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    date date not null,
    competition_name text not null,
    category text,
    snatch_attempts jsonb not null default '[]'::jsonb,
    snatch_result_kg double precision,
    cj_attempts jsonb not null default '[]'::jsonb,
    cj_result_kg double precision,
    total_kg double precision not null default 0,
    sinclair double precision,
    bodyweight_kg double precision
        check (bodyweight_kg is null or (bodyweight_kg > 20 and bodyweight_kg < 300)),
    place integer check (place is null or (place >= 1 and place <= 999)),
    note text not null default '',
    historical boolean not null default true,
    created_by uuid references users (id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index athlete_starts_athlete_idx on athlete_starts (athlete_id, date desc);
