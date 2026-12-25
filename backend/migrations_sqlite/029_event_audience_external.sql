-- Widoczność dla wybranych + zewnętrzni uczestnicy (SQLite dev; PG 029).

create table event_audience (
    event_id text not null references events (id) on delete cascade,
    athlete_id text not null references users (id) on delete cascade,
    created_at text not null default (datetime('now')),
    primary key (event_id, athlete_id)
);

create index event_audience_athlete_idx on event_audience (athlete_id);

insert or ignore into event_audience (event_id, athlete_id)
select ee.event_id, ee.athlete_id
from event_entries ee
join events e on e.id = ee.event_id
where e.visibility = 'selected';

create table event_external_participants (
    id text primary key,
    event_id text not null references events (id) on delete cascade,
    display_name text not null,
    group_label text not null default '',
    weight_category text,
    note text not null default '',
    created_by text references users (id) on delete set null,
    created_at text not null default (datetime('now')),
    updated_at text not null default (datetime('now'))
);

create index event_external_event_idx
    on event_external_participants (event_id);

alter table event_entries add column withdrawal_requested_at text;
