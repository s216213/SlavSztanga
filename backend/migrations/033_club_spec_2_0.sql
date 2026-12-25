-- Specyfikacja klubu 2.0: zgłoszenia rekordów do akceptacji trenera,
-- dedup codziennych przypomnień o wyjeździe T-7..T-1 oraz rozszerzenie
-- katalogu rekordów do 9 oficjalnych bojów (dwubój pochodny).

-- Nazwa constraintu check z 001 jest generowana przez PostgreSQL;
-- zdejmujemy każdy check na kolumnie lift i zakładamy jawny.
do $$
declare
    constraint_name text;
begin
    for constraint_name in
        select con.conname
        from pg_constraint con
        join pg_class rel on rel.oid = con.conrelid
        join pg_namespace nsp on nsp.oid = rel.relnamespace
        where rel.relname = 'personal_records'
          and nsp.nspname = current_schema()
          and con.contype = 'c'
          and pg_get_constraintdef(con.oid) like '%lift%'
    loop
        execute format('alter table personal_records drop constraint %I', constraint_name);
    end loop;
end $$;

alter table personal_records
    add constraint personal_records_lift_check
    check (lift in (
        'snatch', 'clean_and_jerk', 'total', 'back_squat', 'front_squat',
        'deadlift', 'clean', 'jerk', 'power_snatch'
    ));

create table record_submissions (
    id uuid primary key,
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    lift text not null check (lift in (
        'snatch', 'clean_and_jerk', 'back_squat', 'front_squat',
        'deadlift', 'clean', 'jerk', 'power_snatch'
    )),
    weight_kg double precision not null check (weight_kg > 0 and weight_kg <= 500),
    achieved_on date not null,
    note text not null default '',
    status text not null default 'pending'
        check (status in ('pending', 'accepted', 'rejected')),
    submitted_by uuid not null references users (id) on delete restrict,
    decided_by uuid references users (id) on delete set null,
    decided_at timestamptz,
    decision_note text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index record_submissions_athlete_idx
    on record_submissions (athlete_id, status, created_at desc);
create index record_submissions_pending_idx
    on record_submissions (status, created_at desc) where status = 'pending';

-- Jedno przypomnienie o wyjeździe na zawodnika, zawody i dzień T-n.
create table departure_reminder_sent (
    event_id uuid not null references events (id) on delete cascade,
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    days_before integer not null check (days_before between 1 and 7),
    sent_at timestamptz not null default now(),
    primary key (event_id, athlete_id, days_before)
);
