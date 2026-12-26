create table record_submissions (
 id blob primary key, athlete_id blob not null references athletes(user_id) on delete cascade,
 lift text not null, weight_kg real not null, achieved_on text not null,
 status text not null default 'pending', reviewed_by blob, created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')), reviewed_at text
);
create index record_submissions_status_idx on record_submissions(status, created_at desc);
