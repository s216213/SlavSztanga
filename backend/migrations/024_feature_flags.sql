-- System flag funkcji: przełączniki i parametry sterowane z panelu
-- superadmina (PATCH /admin/flags), czytane publicznie przez GET /flags.
-- Dzięki flagom wygląd i zachowanie aplikacji zmienia się bez aktualizacji
-- Androida. Wartość trzymamy jako jsonb (bool / liczba / tekst), typy
-- i zakresy waliduje backend wg rejestru w src/flags.rs (docs/FLAGI.md).

create table feature_flags (
    key text primary key,
    value jsonb not null,
    updated_by uuid references users (id) on delete set null,
    updated_at timestamptz not null default now()
);

insert into feature_flags (key, value) values
    ('glass_default', 'false'::jsonb),
    ('new_look', 'true'::jsonb),
    ('modals', 'true'::jsonb),
    ('auto_absence', 'true'::jsonb),
    ('auto_absence_delay_hours', '3'::jsonb),
    ('club_record_notification', 'true'::jsonb),
    ('weekly_summary', 'true'::jsonb),
    ('plan_tomorrow_hour', '18'::jsonb),
    ('offline', 'true'::jsonb),
    ('widget', 'true'::jsonb),
    ('maintenance_mode', 'false'::jsonb),
    ('maintenance_message', '""'::jsonb),
    ('antispam_plan_request', '1'::jsonb),
    ('antispam_presence', '3'::jsonb),
    ('antispam_question', '5'::jsonb),
    ('weigh_in_reminders', 'true'::jsonb),
    ('stats', 'true'::jsonb),
    ('start_history', 'true'::jsonb)
on conflict (key) do nothing;
