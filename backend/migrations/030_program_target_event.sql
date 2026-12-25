alter table programs add column target_event_id uuid references events (id) on delete set null;
create index programs_target_event_idx on programs (target_event_id);
