-- v0.2 (SQLite). Istniejące wiersze zostają.

alter table users add column archived_at text;
alter table athletes add column birth_date text;
alter table athletes add column training_days text not null default '1,3,5';
alter table plan_items add column percent_exercise_id blob;
alter table plan_items add column tempo text not null default '';
alter table plan_items add column complex_key text not null default '';
alter table plan_items add column set_loads text not null default '';
alter table plan_assignments add column archived_at text;
alter table log_sets add column success integer not null default 1;
alter table personal_records add column archived_at text;
alter table attendance add column late integer not null default 0;
alter table attendance add column excused integer not null default 0;
alter table attendance add column note text not null default '';
alter table achievements add column archived_at text;

create table workout_comments (
    id blob primary key default (randomblob(16)),
    log_id blob not null references workout_logs (id) on delete cascade,
    author_id blob not null references users (id) on delete restrict,
    body text not null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index workout_comments_log_idx on workout_comments (log_id, created_at);
create index plan_assignments_active_idx on plan_assignments (athlete_id, assigned_date) where archived_at is null;
create index personal_records_active_idx on personal_records (athlete_id, lift) where archived_at is null;
