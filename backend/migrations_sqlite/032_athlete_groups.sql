-- Zawodnik może należeć do wielu grup jednocześnie (np. cały klub,
-- kategoria wagowa i grupa wiekowa). athletes.group_id zostaje jako
-- grupa główna dla starszych aplikacji (min 108005); pełne
-- członkostwo trzyma athlete_groups, a grupa główna jest zawsze
-- jednym z członkostw.
create table athlete_groups (
    athlete_id blob not null references athletes (user_id) on delete cascade,
    group_id blob not null references groups (id) on delete cascade,
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    primary key (athlete_id, group_id)
);

create index athlete_groups_group_idx on athlete_groups (group_id);

insert into athlete_groups (athlete_id, group_id)
select user_id, group_id from athletes where group_id is not null
on conflict (athlete_id, group_id) do nothing;
