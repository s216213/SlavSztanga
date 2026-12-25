-- Automatyczne nieobecności (SQLite dev; produkcja: PostgreSQL).
-- Patrz migracja PG 022. Attendance przebudowujemy, bo marked_by
-- ma być nullable dla wpisów automatycznych.

create table training_schedule (
    id blob primary key default (randomblob(16)),
    club_id blob not null references clubs (id) on delete cascade,
    group_id blob references groups (id) on delete cascade,
    weekday integer not null check (weekday between 1 and 7),
    start_time text not null,
    end_time text not null,
    active integer not null default 1,
    created_by blob references users (id) on delete set null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    check (end_time > start_time)
);

create index training_schedule_club_idx
    on training_schedule (club_id, weekday) where active;

create table attendance_new (
    id blob primary key default (randomblob(16)),
    athlete_id blob not null references athletes (user_id) on delete cascade,
    session_date date not null,
    assignment_id blob references plan_assignments (id) on delete set null,
    location_type text not null default 'club'
        check (location_type in ('club', 'public_gym', 'home', 'other')),
    present integer not null,
    marked_by blob references users (id) on delete restrict,
    late integer not null default 0,
    excused integer not null default 0,
    note text not null default '',
    auto integer not null default 0,
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
insert into attendance_new
    (id, athlete_id, session_date, assignment_id, location_type, present,
     marked_by, late, excused, note, updated_at)
    select id, athlete_id, session_date, assignment_id, location_type, present,
           marked_by, late, excused, note, updated_at
    from attendance;
drop table attendance;
alter table attendance_new rename to attendance;
create unique index attendance_assignment_idx
    on attendance (athlete_id, assignment_id) where assignment_id is not null;
create unique index attendance_day_idx
    on attendance (athlete_id, session_date) where assignment_id is null;
create index attendance_athlete_date_idx on attendance (athlete_id, session_date);

create table auto_absence_notifications (
    coach_id blob not null references users (id) on delete cascade,
    session_date date not null,
    schedule_id blob not null references training_schedule (id) on delete cascade,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (coach_id, session_date, schedule_id)
);
