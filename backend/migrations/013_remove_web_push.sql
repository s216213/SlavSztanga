-- Usunięcie Web Push/VAPID z platformy (decyzja właściciela): powiadomienia
-- web zostają w skrzynce i przez WebSocket, push tylko FCM na Androida.
-- Migracja 010 zostaje bez zmian (checksum sqlx), tu tylko sprzątamy tabelę.

drop index if exists web_push_user_idx;
drop table if exists web_push_subscriptions;
