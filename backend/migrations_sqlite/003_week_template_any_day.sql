-- SQLite nie zmienia CHECK w miejscu. Kopiujemy wiersze, potem podmieniamy tabelę.
create table week_template_days_new (
    template_id blob not null references week_templates (id) on delete cascade,
    weekday integer not null check (weekday between 1 and 7),
    plan_id blob not null references plans (id) on delete restrict,
    primary key (template_id, weekday)
);
insert into week_template_days_new select * from week_template_days;
drop table week_template_days;
alter table week_template_days_new rename to week_template_days;
