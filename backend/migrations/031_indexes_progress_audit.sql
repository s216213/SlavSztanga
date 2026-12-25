-- Indeksy pod progresję (serie po ćwiczeniu) i audyt po aktorze.
create index if not exists log_sets_exercise_idx on log_sets (exercise_id, log_id);
create index if not exists audit_log_actor_created_idx on audit_log (actor_id, created_at desc);
create index if not exists refresh_tokens_expires_idx on refresh_tokens (expires_at);
