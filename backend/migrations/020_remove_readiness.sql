-- Usunięcie gotowości/check-inów: tabela check-inów znika, a historyczne
-- powiadomienia o gotowości i samopoczuciu kasujemy ze skrzynek.
-- Samopoczucie wpisu treningowego (workout_logs.wellbeing) zostaje.

drop table if exists readiness_checkins;

delete from notifications
where kind in ('readiness_alert', 'wellbeing');
