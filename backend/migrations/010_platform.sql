-- Etap platformowy: Web Push, crash reporting, logi backendu,
-- raporty backupu i stan platformy (heartbeat / monitoring uptime).

create table web_push_subscriptions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references users (id) on delete cascade,
    endpoint text not null unique,
    p256dh text not null,
    auth text not null,
    user_agent text not null default '',
    created_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now()
);
create index web_push_user_idx on web_push_subscriptions (user_id);

create table crash_reports (
    id uuid primary key default gen_random_uuid(),
    app text not null check (app in ('athlete', 'trainer', 'web')),
    app_version text not null default '',
    version_code integer not null default 0,
    platform text not null default '',
    message text not null,
    stack text not null default '',
    fingerprint text not null,
    occurrences integer not null default 1,
    resolved boolean not null default false,
    first_seen_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now(),
    unique (app, fingerprint)
);
create index crash_reports_recent_idx on crash_reports (resolved, last_seen_at desc);

create table app_logs (
    id uuid primary key default gen_random_uuid(),
    level text not null check (level in ('info', 'warn', 'error')),
    target text not null default '',
    message text not null,
    context jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);
create index app_logs_recent_idx on app_logs (created_at desc);

create table backup_runs (
    id uuid primary key default gen_random_uuid(),
    status text not null check (status in ('ok', 'error')),
    destination text not null default '',
    object_key text not null default '',
    size_bytes bigint not null default 0,
    detail text not null default '',
    created_at timestamptz not null default now()
);
create index backup_runs_recent_idx on backup_runs (created_at desc);

create table platform_state (
    key text primary key,
    value jsonb not null,
    updated_at timestamptz not null default now()
);
