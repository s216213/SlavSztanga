create table record_submissions (
 id uuid primary key default gen_random_uuid(),
 athlete_id uuid not null references athletes(user_id) on delete cascade,
 lift text not null, weight_kg double precision not null, achieved_on date not null,
 status text not null default 'pending', reviewed_by uuid, created_at timestamptz not null default now(), reviewed_at timestamptz
);
create index record_submissions_status_idx on record_submissions(status, created_at desc);
