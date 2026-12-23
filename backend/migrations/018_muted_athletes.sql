-- Wyciszenie zawodnika przez trenera: powiadomienia generowane przez
-- wyciszonego zawodnika nie trafiają do skrzynki ani na urządzenia
-- trenera (patrz notify::deliver_from). Wiersz = aktywne wyciszenie;
-- odciszenie kasuje wiersz.

create table muted_athletes (
    coach_id uuid not null references users (id) on delete cascade,
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (coach_id, athlete_id)
);
