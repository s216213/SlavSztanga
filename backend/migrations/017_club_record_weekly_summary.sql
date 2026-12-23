-- Rekord klubu wg punktów Sinclaira i tygodniowe podsumowanie trenera.
-- club_sinclair_notifications jest tabelą deduplikacji: jeden wiersz na
-- (klub, zawodnik, wynik Sinclaira zaokrąglony do setnych punktu), dzięki
-- czemu ten sam wynik nie generuje powiadomień przy kolejnych zapisach.
-- weekly_summaries trzyma treść podsumowania per trener i tydzień
-- (week_start = poniedziałek opisywanego tygodnia); wiersz jest też
-- dedupem wysyłki powiadomienia w poniedziałkowy tick.

create table club_sinclair_notifications (
    club_id uuid not null references clubs (id) on delete cascade,
    athlete_id uuid not null references athletes (user_id) on delete cascade,
    sinclair_x100 bigint not null check (sinclair_x100 > 0),
    created_at timestamptz not null default now(),
    primary key (club_id, athlete_id, sinclair_x100)
);

create table weekly_summaries (
    coach_id uuid not null references users (id) on delete cascade,
    week_start date not null,
    summary text not null,
    created_at timestamptz not null default now(),
    primary key (coach_id, week_start)
);
