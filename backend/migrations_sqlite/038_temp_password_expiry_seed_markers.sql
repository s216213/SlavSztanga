-- Hasło tymczasowe wygasa po 7 dniach (SQLite).
alter table users add column temp_password_expires_at text;
update users
set temp_password_expires_at = strftime('%Y-%m-%dT%H:%M:%fZ', 'now', '+7 days')
where must_change_password and temp_password_enc is not null;

-- Seed tylko raz: istniejąca baza dostaje markery sekcji seeda.
insert into platform_settings (key, value)
select marker, 'true'
from (
    select 'seed:tags' as marker union all
    select 'seed:exercises' union all
    select 'seed:achievements' union all
    select 'seed:settings' union all
    select 'seed:owner' union all
    select 'seed:test_accounts' union all
    select 'seed:default_club'
)
where exists (select 1 from users)
on conflict (key) do nothing;

create table plan_tomorrow_sent (
    athlete_id blob not null references users (id) on delete cascade,
    session_date date not null,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
    primary key (athlete_id, session_date)
);
