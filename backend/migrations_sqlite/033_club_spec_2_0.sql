-- Specyfikacja klubu 2.0 (SQLite dev; produkcja: PostgreSQL 033).
-- Przebudowa personal_records pod 9 oficjalnych bojów z zachowaniem
-- wszystkich kolumn i indeksów.

create table personal_records_new (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    lift text not null check (lift in (
        'snatch', 'clean_and_jerk', 'total', 'back_squat', 'front_squat',
        'deadlift', 'clean', 'jerk', 'power_snatch'
    )),
    weight_kg real not null check (weight_kg > 0 and weight_kg <= 500),
    achieved_on date not null,
    log_set_id blob references log_sets (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    archived_at text
);

insert into personal_records_new
    (id, athlete_id, lift, weight_kg, achieved_on, log_set_id, created_at, archived_at)
select id, athlete_id, lift, weight_kg, achieved_on, log_set_id, created_at, archived_at
from personal_records;

drop table personal_records;
alter table personal_records_new rename to personal_records;

create unique index personal_records_set_idx
    on personal_records (log_set_id) where log_set_id is not null;
create index personal_records_athlete_lift_idx
    on personal_records (athlete_id, lift, weight_kg desc);
create index personal_records_active_idx
    on personal_records (athlete_id, lift) where archived_at is null;

create table record_submissions (
    id blob primary key,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    lift text not null check (lift in (
        'snatch', 'clean_and_jerk', 'back_squat', 'front_squat',
        'deadlift', 'clean', 'jerk', 'power_snatch'
    )),
    weight_kg real not null check (weight_kg > 0 and weight_kg <= 500),
    achieved_on date not null,
    note text not null default '',
    status text not null default 'pending'
        check (status in ('pending', 'accepted', 'rejected')),
    submitted_by blob not null references users (id) on delete restrict,
    decided_by blob references users (id) on delete set null,
    decided_at text,
    decision_note text not null default '',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create index record_submissions_athlete_idx
    on record_submissions (athlete_id, status, created_at desc);
create index record_submissions_pending_idx
    on record_submissions (status, created_at desc) where status = 'pending';

create table departure_reminder_sent (
    event_id blob not null references events (id) on delete cascade,
    athlete_id blob not null references athletes (user_id) on delete cascade,
    days_before integer not null check (days_before between 1 and 7),
    sent_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (event_id, athlete_id, days_before)
);
