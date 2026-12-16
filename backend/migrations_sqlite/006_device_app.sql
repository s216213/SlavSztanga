-- Token FCM należy do konkretnego konta i konkretnej aplikacji
-- (zawodnik/trener); ten sam telefon z obiema aplikacjami ma osobne rejestracje.
alter table device_tokens add column app text not null default 'athlete';
create index device_tokens_user_app_idx on device_tokens (user_id, app);
