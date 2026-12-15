-- Powiadomienia: powiązanie z encją i deep link (SQLite).

alter table notifications add column entity_type text;
alter table notifications add column entity_id blob;
alter table notifications add column deep_link text;

create index notifications_entity_idx on notifications (entity_type, entity_id);
