-- Multi-role (SQLite) konta: zestaw ról (superadmin/coach/athlete) w jednej kolumnie.
-- users.role zostaje rolą główną (najwyższą) dla zgodności zapytań,
-- has_athlete_profile = czy w zestawie jest athlete.
-- Superadmin dostaje jawnie rolę coach: loguje się do apki trenera jak trener.
alter table users add column roles text not null default '';
update users set roles = case
    when role = 'superadmin' then 'superadmin,coach' || case when has_athlete_profile then ',athlete' else '' end
    when role = 'coach' and has_athlete_profile then 'coach,athlete'
    else role
end;
