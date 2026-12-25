-- System flag funkcji (SQLite dev; produkcja: PostgreSQL).
-- Patrz migracja PG 024 i docs/FLAGI.md. Wartość = JSON w tekście.

create table feature_flags (
    key text primary key,
    value text not null,
    updated_by blob references users (id) on delete set null,
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

insert into feature_flags (key, value) values
    ('glass_default', 'false'),
    ('new_look', 'true'),
    ('modals', 'true'),
    ('auto_absence', 'true'),
    ('auto_absence_delay_hours', '3'),
    ('club_record_notification', 'true'),
    ('weekly_summary', 'true'),
    ('plan_tomorrow_hour', '18'),
    ('offline', 'true'),
    ('widget', 'true'),
    ('maintenance_mode', 'false'),
    ('maintenance_message', '""'),
    ('antispam_plan_request', '1'),
    ('antispam_presence', '3'),
    ('antispam_question', '5'),
    ('weigh_in_reminders', 'true'),
    ('stats', 'true'),
    ('start_history', 'true')
on conflict (key) do nothing;
