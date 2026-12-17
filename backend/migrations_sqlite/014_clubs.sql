-- Panel klubu (SQLite dev; produkcja: PostgreSQL). Istniejące konta
-- przechodzą do klubu CKS Slavia Ruda Śląska bez utraty danych.

create table clubs (
    id blob primary key default (randomblob(16)),
    name text not null,
    city text not null default '',
    address text not null default '',
    description text not null default '',
    archived_at text,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

create unique index clubs_name_active_idx on clubs (lower(name)) where archived_at is null;

create table club_members (
    club_id blob not null references clubs (id) on delete cascade,
    user_id blob not null references users (id) on delete cascade,
    club_role text not null check (club_role in ('club_admin', 'coach', 'athlete')),
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (club_id, user_id)
);

create index club_members_user_idx on club_members (user_id);
create index club_members_club_role_idx on club_members (club_id, club_role);

alter table athletes add column club_id blob references clubs (id) on delete set null;
alter table groups add column club_id blob references clubs (id) on delete set null;
create index athletes_club_idx on athletes (club_id);
create index groups_club_idx on groups (club_id);

insert into clubs (name, city)
select 'CKS Slavia Ruda Śląska', 'Ruda Śląska'
where not exists (select 1 from clubs where lower(name) = lower('CKS Slavia Ruda Śląska'));

insert into club_members (club_id, user_id, club_role)
select c.id, u.id,
       case u.role when 'superadmin' then 'club_admin'
                   when 'coach' then 'coach'
                   else 'athlete' end
from users u
cross join clubs c
where lower(c.name) = lower('CKS Slavia Ruda Śląska')
on conflict (club_id, user_id) do nothing;

update athletes set club_id = (select id from clubs where lower(name) = lower('CKS Slavia Ruda Śląska'))
where club_id is null;

update groups set club_id = (select id from clubs where lower(name) = lower('CKS Slavia Ruda Śląska'))
where club_id is null;
