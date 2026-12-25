-- Slug zawodnika do czytelnych adresów /athletes/<slug>: generowany
-- z display_name (małe litery, bez polskich znaków, myślniki, kolizja
-- = sufiks -2, -3...). Backfill robi backend przy starcie i leniwie
-- przy odczycie; zmiana nazwy nie zmienia istniejącego sluga.
-- Stare adresy z UUID działają nadal.

alter table athletes add column slug text;

create unique index athletes_slug_idx
    on athletes (slug)
    where slug is not null;
