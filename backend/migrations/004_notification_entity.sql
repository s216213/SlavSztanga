-- Powiadomienia: powiązanie z encją i deep link do widoku w aplikacji.
-- Kolumny dopisywane, istniejące wiersze zostają (entity puste).

alter table notifications add column entity_type text;
alter table notifications add column entity_id uuid;
alter table notifications add column deep_link text;

create index notifications_entity_idx on notifications (entity_type, entity_id);
