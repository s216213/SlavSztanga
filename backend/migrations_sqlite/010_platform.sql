-- Etap platformowy (SQLite dev; produkcja: PostgreSQL).

create table web_push_subscriptions (
    id blob primary key default (randomblob(16)),
    user_id blob not null references users (id) on delete cascade,
    endpoint text not null unique,
    p256dh text not null,
    auth text not null,
    user_agent text not null default '',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    last_seen_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
create index web_push_user_idx on web_push_subscriptions (user_id);

create table crash_reports (
    id blob primary key default (randomblob(16)),
    app text not null check (app in ('athlete', 'trainer', 'web')),
    app_version text not null default '',
    version_code integer not null default 0,
    platform text not null default '',
    message text not null,
    stack text not null default '',
    fingerprint text not null,
    occurrences integer not null default 1,
    resolved integer not null default 0,
    first_seen_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    last_seen_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    unique (app, fingerprint)
);
create index crash_reports_recent_idx on crash_reports (resolved, last_seen_at desc);

create table app_logs (
    id blob primary key default (randomblob(16)),
    level text not null check (level in ('info', 'warn', 'error')),
    target text not null default '',
    message text not null,
    context text not null default '{}',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
create index app_logs_recent_idx on app_logs (created_at desc);

create table backup_runs (
    id blob primary key default (randomblob(16)),
    status text not null check (status in ('ok', 'error')),
    destination text not null default '',
    object_key text not null default '',
    size_bytes integer not null default 0,
    detail text not null default '',
    created_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
create index backup_runs_recent_idx on backup_runs (created_at desc);

create table platform_state (
    key text primary key,
    value text not null,
    updated_at text not null default (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
