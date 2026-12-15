-- Poszerzenie dozwolonych dni szablonu. Istniejące wiersze zostają.
alter table week_template_days drop constraint week_template_days_weekday_check;
alter table week_template_days add constraint week_template_days_weekday_check check (weekday between 1 and 7);
