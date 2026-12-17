-- Usunięcie Web Push/VAPID z platformy (SQLite dev; produkcja: PostgreSQL).
-- Powiadomienia web zostają w skrzynce i przez WebSocket, push tylko FCM.

drop index if exists web_push_user_idx;
drop table if exists web_push_subscriptions;
