-- Ważenie przed zawodami: wpisy masy ciała na punktach kontrolnych
-- 14 / 7 / 1 dzień przed startem (checkpoint) albo ręczne (manual).
-- Jeden wpis na punkt kontrolny (ponowny nadpisuje), wpisy ręczne mogą
-- się powtarzać — status pokazuje najnowszy. weigh_in_reminder_sent
-- jest dedupem przypomnień ticka (raz na zawodnika, zawody i punkt).

create table weigh_ins (
    id uuid primary key default gen_random_uuid(),
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    event_id uuid not null references events (id) on delete cascade,
    checkpoint text not null default 'manual'
        check (checkpoint in ('14d', '7d', '1d', 'manual')),
    bodyweight_kg double precision not null
        check (bodyweight_kg > 20 and bodyweight_kg < 300),
    created_by uuid references users (id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create unique index weigh_ins_checkpoint_idx
    on weigh_ins (athlete_id, event_id, checkpoint)
    where checkpoint <> 'manual';
create index weigh_ins_event_idx on weigh_ins (event_id, athlete_id);

create table weigh_in_reminder_sent (
    event_id uuid not null references events (id) on delete cascade,
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    checkpoint text not null check (checkpoint in ('14d', '7d', '1d')),
    sent_at timestamptz not null default now(),
    primary key (event_id, athlete_id, checkpoint)
);
