-- Tryb offline pełny (1.4.0): idempotencja kolejki zapisu trenera.
alter table plans add column client_id blob;
create unique index plans_coach_client_idx
    on plans (coach_id, client_id) where client_id is not null;
alter table plan_assignments add column client_id blob;
create unique index plan_assignments_athlete_client_idx
    on plan_assignments (athlete_id, client_id) where client_id is not null;
