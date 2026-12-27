alter table plan_items drop column rest_seconds;
delete from feature_flags where key = 'rest_timer_background';
