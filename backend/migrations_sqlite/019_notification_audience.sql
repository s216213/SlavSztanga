-- Rozdzielenie powiadomień na role (SQLite dev; produkcja:
-- PostgreSQL). Patrz migracja PG 019.

alter table notifications
    add column audience text not null default 'coach'
    check (audience in ('athlete', 'coach'));

update notifications
set audience = 'athlete'
where kind in (
    'plan', 'plan_tomorrow', 'program', 'reminder', 'announcement',
    'comment', 'achievement', 'event_new', 'event_entry',
    'event_changed', 'event_cancelled', 'event_deadline', 'event_soon',
    'event_result', 'start_plan', 'progression', 'session_confirmation'
);

create index notifications_user_audience_idx
    on notifications (user_id, audience, created_at desc);
