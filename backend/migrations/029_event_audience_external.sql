-- Widoczność zawodów dla wybranych zawodników (przed zgłoszeniem) oraz
-- lista jadących z osobami bez kont (inna grupa / inny trener / poza
-- platformą). event_audience = kto widzi wydarzenie przy
-- visibility='selected'; zgłoszenie (event_entries) to osobna rzecz.
-- Zewnętrzni uczestnicy nie mają konta: tylko nazwa i opis grupy.

create table event_audience (
    event_id uuid not null references events (id) on delete cascade,
    athlete_id uuid not null references users (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (event_id, athlete_id)
);

create index event_audience_athlete_idx on event_audience (athlete_id);

-- Istniejące wydarzenia 'selected' widzieli dotąd zgłoszeni — zachowaj to.
insert into event_audience (event_id, athlete_id)
select ee.event_id, ee.athlete_id
from event_entries ee
join events e on e.id = ee.event_id
where e.visibility = 'selected'
on conflict do nothing;

create table event_external_participants (
    id uuid primary key default gen_random_uuid(),
    event_id uuid not null references events (id) on delete cascade,
    display_name text not null,
    group_label text not null default '',
    weight_category text,
    note text not null default '',
    created_by uuid references users (id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index event_external_event_idx
    on event_external_participants (event_id);

-- Cofnięcie zgłoszenia przez zawodnika wymaga zatwierdzenia trenera:
-- prośba = withdrawal_requested_at, zgłoszenie nadal aktywne (lista
-- jadących bez zmian) do decyzji trenera. Trener cofa od razu.
alter table event_entries add column withdrawal_requested_at timestamptz;
