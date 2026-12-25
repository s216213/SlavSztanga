use super::*;

// ---------------------------------------------------------------------------
// Logi i status systemu (superadmin, Dev tools)
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
pub(super) struct LogQuery {
    limit: Option<i64>,
    level: Option<String>,
    target: Option<String>,
    q: Option<String>,
    from: Option<String>,
    to: Option<String>,
}

/// GET /admin/logs?level=info|warn|error&target=&q=&from=&to=&limit=
/// Filtry: poziom, target (dokładny), tekst w komunikacie (q, bez
/// rozróżniania wielkości liter), zakres dat utworzenia.
pub(super) async fn list_logs(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<LogQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    #[derive(sqlx::FromRow)]
    struct Row {
        id: Uuid,
        level: String,
        target: String,
        message: String,
        context: sqlx::types::Json<Value>,
        created_at: chrono::DateTime<chrono::Utc>,
    }
    let level = match query.level.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(value @ ("info" | "warn" | "error")) => Some(value),
        Some(_) => {
            return Err(AppError::validation(
                "Poziom logu: info, warn albo error".into(),
            ));
        }
    };
    let target = query
        .target
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty());
    let text = query
        .q
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty())
        .map(crate::validate::like_contains);
    let from = parse_date_bound(query.from.as_deref(), "Data od", false)?;
    let to = parse_date_bound(query.to.as_deref(), "Data do", true)?;
    let limit = query.limit.unwrap_or(200).clamp(1, 1000);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        r#"select id, level, target, message, context, created_at
           from app_logs
           where ($1::text is null or level = $1)
             and ($2::text is null or target = $2)
             and ($3::text is null or message ilike $3 escape '\')
             and ($4::timestamptz is null or created_at >= $4)
             and ($5::timestamptz is null or created_at <= $5)
           order by created_at desc limit $6"#,
        level,
        target,
        text,
        from,
        to,
        limit
    )?;
    Ok(Json(json!({
        "logs": rows.into_iter().map(|row| json!({
            "id": row.id,
            "level": row.level,
            "target": row.target,
            "message": row.message,
            "context": row.context.0,
            "created_at": row.created_at,
        })).collect::<Vec<_>>()
    })))
}

/// GET /admin/system — stan systemu dla Dev tools: wersja, środowisko,
/// uptime, DB/Redis/FCM, liczby kont/klubów, ostatnie ticki i backup,
/// tryb konserwacji i symulacja daty.
pub(super) async fn system_status(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    #[derive(sqlx::FromRow)]
    struct BackupRow {
        status: String,
        destination: String,
        object_key: String,
        size_bytes: i64,
        detail: String,
        created_at: chrono::DateTime<chrono::Utc>,
    }
    let backups = dbq!(
        fetch_all,
        pool & state.pool,
        BackupRow,
        r#"select status, destination, object_key, size_bytes, detail, created_at
           from backup_runs order by created_at desc limit 10"#
    )?;
    let open_crashes: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from crash_reports where resolved = false"
    )?;
    let counts = dbq!(
        fetch_one,
        pool & state.pool,
        (i64, i64, i64, i64, i64, i64),
        r#"select
             (select count(*) from users where archived_at is null),
             (select count(*) from athletes a join users u on u.id = a.user_id
              where u.archived_at is null),
             (select count(*) from users
              where role in ('coach', 'superadmin') and archived_at is null),
             (select count(*) from clubs where archived_at is null),
             (select count(*) from users where hidden = true and archived_at is null),
             (select count(*) from muted_athletes)"#
    )?;
    let db_ok = dbq!(execute, pool & state.pool, "select 1").is_ok();
    let redis = match &state.redis {
        None => "disabled",
        Some(client) => {
            let mut conn = client.clone();
            let pong: Result<String, _> = redis::cmd("PING").query_async(&mut conn).await;
            if pong.ok().as_deref() == Some("PONG") {
                "ok"
            } else {
                "error"
            }
        }
    };
    let mut ticks = serde_json::Map::new();
    for name in [
        "auto_absence",
        "weekly_summary",
        "archive_purge",
        "weigh_in_reminders",
        "event_reminders",
        "reminder",
        "plan_tomorrow",
    ] {
        ticks.insert(
            name.into(),
            crate::platform::state_get(&state, &format!("tick:{name}"))
                .await
                .unwrap_or(Value::Null),
        );
    }
    let last_backup = backups.first().map(|row| {
        json!({
            "status": row.status,
            "destination": row.destination,
            "object_key": row.object_key,
            "size_bytes": row.size_bytes,
            "detail": row.detail,
            "created_at": row.created_at,
        })
    });
    let dev_clock = {
        let guard = state.dev_clock.lock().await;
        guard.as_ref().map(|clock| clock.status_json())
    };
    let heartbeat = crate::platform::state_get(&state, "heartbeat").await;
    Ok(Json(json!({
        "version": env!("SLAVSZTANGA_VERSION"),
        "environment": state.config.environment,
        "uptime_seconds": crate::platform::uptime_seconds(),
        "started_at": crate::platform::started_at(),
        "heartbeat": heartbeat,
        "db": if db_ok { "ok" } else { "error" },
        "redis": redis,
        "fcm_configured": crate::notify::fcm_configured(&state),
        "backup_report_configured": state.config.backup_report_token.is_some(),
        "monitor_configured": state.config.monitor_token.is_some(),
        "open_crashes": open_crashes,
        "counts": {
            "users": counts.0,
            "athletes": counts.1,
            "coaches": counts.2,
            "clubs": counts.3,
            "hidden_users": counts.4,
            "mutes": counts.5,
        },
        "maintenance_mode": crate::flags::flag_bool(&state, "maintenance_mode").await,
        "maintenance_message": crate::flags::flag_string(&state, "maintenance_message").await,
        "dev_clock": dev_clock,
        "ticks": ticks,
        "last_backup": last_backup,
        "backup_requested": crate::platform::state_get(&state, "backup_requested").await,
        "min_client": {
            "athlete_android_version_code": env!("SLAVSZTANGA_MIN_ATHLETE_CODE"),
            "trainer_android_version_code": env!("SLAVSZTANGA_MIN_TRAINER_CODE"),
        },
        "backups": backups.into_iter().map(|row| json!({
            "status": row.status,
            "destination": row.destination,
            "object_key": row.object_key,
            "size_bytes": row.size_bytes,
            "detail": row.detail,
            "created_at": row.created_at,
        })).collect::<Vec<_>>(),
    })))
}
