-- Pakiet użyteczności (21.12.2026): sekcje planu dnia, RIR w serii,
-- cel masy ciała zawodnika.
alter table plan_items add column section text not null default 'main'
    check (section in ('warmup', 'main'));
alter table log_sets add column rir double precision
    check (rir is null or (rir >= 0 and rir <= 10));
alter table athletes add column target_weight_kg double precision
    check (target_weight_kg is null or (target_weight_kg > 20 and target_weight_kg < 300));
