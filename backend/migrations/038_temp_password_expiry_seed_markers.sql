-- Hasło tymczasowe wygasa po 7 dniach; istniejące dostają pełne 7 dni
-- od migracji, żeby nie zablokować kont w trakcie wdrożenia.
alter table users add column temp_password_expires_at timestamptz;
update users
set temp_password_expires_at = now() + interval '7 days'
where must_change_password and temp_password_enc is not null;

-- Seed tylko raz: istniejąca baza (ma użytkowników) dostaje markery
-- wszystkich sekcji seeda, więc usunięte dane seedowe nie wskrzesną
-- przy restarcie. Świeża baza markerów nie ma — seed ustawi je sam.
insert into platform_settings (key, value)
select marker, 'true'::jsonb
from unnest(array[
    'seed:tags', 'seed:exercises', 'seed:achievements', 'seed:settings',
    'seed:owner', 'seed:test_accounts', 'seed:default_club'
]) as marker
where exists (select 1 from users)
on conflict (key) do nothing;

-- Dedup powiadomienia o planie na jutro (claim przed wysyłką).
create table plan_tomorrow_sent (
    athlete_id uuid not null references users (id) on delete cascade,
    session_date date not null,
    created_at timestamptz not null default now(),
    primary key (athlete_id, session_date)
);
