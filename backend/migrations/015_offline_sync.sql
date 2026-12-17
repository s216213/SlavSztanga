-- Tryb offline pełny (1.4.0): idempotencja kolejki zapisu trenera.
-- client_id generuje aplikacja przy zapisie offline; ponowna wysyłka
-- tej samej operacji nie tworzy duplikatu planu ani przypisania.
alter table plans add column client_id uuid;
create unique index plans_coach_client_idx
    on plans (coach_id, client_id) where client_id is not null;
alter table plan_assignments add column client_id uuid;
create unique index plan_assignments_athlete_client_idx
    on plan_assignments (athlete_id, client_id) where client_id is not null;
