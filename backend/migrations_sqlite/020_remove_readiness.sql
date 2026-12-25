-- Usunięcie gotowości/check-inów (SQLite dev; produkcja: PostgreSQL).
-- Patrz migracja PG 020.

drop table if exists readiness_checkins;

delete from notifications
where kind in ('readiness_alert', 'wellbeing');
