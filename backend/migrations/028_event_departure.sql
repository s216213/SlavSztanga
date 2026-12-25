-- Zawody są całodniowe (bez godzin): starts_at normalizowane do północy
-- Europe/Warsaw dnia zawodów, ends_at kasowane. Pozostałe typy wydarzeń
-- (zgrupowanie, badania, inne) zachowują godziny.
-- Godzina wyjazdu na zawody: ustawiana przez trenera najwcześniej tydzień
-- przed zawodami, z obowiązkowym pushem do zgłoszonych zawodników.

alter table events add column departure_at timestamptz;
alter table events add column departure_place text not null default '';

update events
set starts_at = ((starts_at at time zone 'Europe/Warsaw')::date::timestamp
                 at time zone 'Europe/Warsaw'),
    ends_at = null
where kind = 'competition';
