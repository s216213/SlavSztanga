//! Endpointy platformowe: Web Push (subskrypcje per konto), crash
//! reporting aplikacji, logi backendu i status systemu dla superadmina
//! oraz raporty zewnętrzne (backup / monitoring uptime) na token.

use crate::error::AppError;
use crate::extract::{ClientIp, Ready, ValidatedJson};
use crate::state::AppState;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::HeaderMap,
    routing::{get, patch, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use sha2::{Digest, Sha256};
use std::time::Duration;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/push/web/config", get(web_push_config))
        .route("/push/web/subscribe", post(web_push_subscribe))
        .route("/push/web/unsubscribe", post(web_push_unsubscribe))
        .route("/crash-reports", post(create_crash_report))
        .route("/admin/crashes", get(list_crashes))
        .route("/admin/crashes/{id}", patch(patch_crash))
        .route("/admin/logs", get(list_logs))
        .route("/admin/system", get(system_status))
        .route("/system/backup-report", post(backup_report))
        .route("/system/uptime-alert", post(uptime_alert))
}

fn require_admin(actor: &crate::auth::Actor) -> Result<(), AppError> {
    if actor.is_superadmin() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

// ---------------------------------------------------------------------------
// Web Push
// ---------------------------------------------------------------------------

async fn web_push_config(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    let subscriptions: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from web_push_subscriptions where user_id = $1",
        actor.id
    )?;
    Ok(Json(json!({
        "enabled": crate::webpush::configured(&state),
        "public_key": crate::webpush::public_key(&state),
        "subscriptions": subscriptions,
    })))
}

#[derive(Deserialize)]
struct SubscribeBody {
    endpoint: String,
    keys: SubscribeKeys,
    user_agent: Option<String>,
}

#[derive(Deserialize)]
struct SubscribeKeys {
    p256dh: String,
    auth: String,
}

async fn web_push_subscribe(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<SubscribeBody>,
) -> Result<Json<Value>, AppError> {
    if !crate::webpush::configured(&state) {
        return Err(AppError::validation(
            "Web Push nie jest włączony na serwerze (brak kluczy VAPID).".into(),
        ));
    }
    let endpoint = body.endpoint.trim();
    if endpoint.len() > 2048
        || reqwest::Url::parse(endpoint)
            .map(|url| url.scheme() != "https")
            .unwrap_or(true)
    {
        return Err(AppError::validation(
            "Nieprawidłowy adres subskrypcji push.".into(),
        ));
    }
    let p256dh = crate::webpush::b64url_decode(&body.keys.p256dh)
        .filter(|bytes| bytes.len() == 65 && bytes.first() == Some(&0x04))
        .ok_or_else(|| AppError::validation("Nieprawidłowy klucz p256dh subskrypcji.".into()))?;
    let auth = crate::webpush::b64url_decode(&body.keys.auth)
        .filter(|bytes| bytes.len() >= 16)
        .ok_or_else(|| AppError::validation("Nieprawidłowy sekret auth subskrypcji.".into()))?;
    let user_agent: String = body
        .user_agent
        .unwrap_or_default()
        .chars()
        .take(300)
        .collect();
    // Subskrypcja należy do konta, które ją zapisało; ponowny zapis tego
    // samego endpointu (np. po przelogowaniu) przepina ją na nowe konto,
    // żeby push nigdy nie trafiał do poprzedniego użytkownika przeglądarki.
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into web_push_subscriptions (user_id, endpoint, p256dh, auth, user_agent)
           values ($1, $2, $3, $4, $5)
           on conflict (endpoint) do update set
               user_id = excluded.user_id,
               p256dh = excluded.p256dh,
               auth = excluded.auth,
               user_agent = excluded.user_agent,
               last_seen_at = now()"#,
        actor.id,
        endpoint,
        crate::webpush::b64url_encode(&p256dh),
        crate::webpush::b64url_encode(&auth),
        user_agent
    )?;
    Ok(Json(json!({ "subscribed": true })))
}

#[derive(Deserialize)]
struct UnsubscribeBody {
    endpoint: String,
}

async fn web_push_unsubscribe(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<UnsubscribeBody>,
) -> Result<Json<Value>, AppError> {
    let deleted = dbq!(
        execute,
        pool & state.pool,
        "delete from web_push_subscriptions where user_id = $1 and endpoint = $2",
        actor.id,
        body.endpoint.trim()
    )?;
    Ok(Json(json!({ "removed": deleted.rows_affected() })))
}

// ---------------------------------------------------------------------------
// Crash reporting
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
struct CrashBody {
    app: String,
    app_version: Option<String>,
    version_code: Option<i64>,
    platform: Option<String>,
    message: String,
    stack: Option<String>,
}

/// Raport błędu z aplikacji (Android/web). Bez logowania — crash potrafi
/// wystąpić przed zalogowaniem; chronią go limity rozmiaru i częstości
/// oraz deduplikacja po odcisku (aplikacja + komunikat + początek stacka).
async fn create_crash_report(
    State(state): State<AppState>,
    ClientIp(ip): ClientIp,
    ValidatedJson(body): ValidatedJson<CrashBody>,
) -> Result<Json<Value>, AppError> {
    if !state
        .limiter
        .allow(&format!("crash:{ip}"), 30, Duration::from_secs(3600))
    {
        return Err(AppError::too_many_requests(
            "Za dużo raportów błędów z tego adresu.".into(),
        ));
    }
    let app = body.app.trim();
    if !matches!(app, "athlete" | "trainer" | "web") {
        return Err(AppError::validation("Nieznana aplikacja.".into()));
    }
    let message: String = body.message.trim().chars().take(500).collect();
    if message.is_empty() {
        return Err(AppError::validation("Pusty komunikat błędu.".into()));
    }
    let stack: String = body
        .stack
        .unwrap_or_default()
        .chars()
        .take(20_000)
        .collect();
    let app_version: String = body
        .app_version
        .unwrap_or_default()
        .chars()
        .take(40)
        .collect();
    let platform: String = body
        .platform
        .unwrap_or_default()
        .chars()
        .take(120)
        .collect();
    let version_code = body.version_code.unwrap_or(0).clamp(0, 1_000_000);
    let fingerprint = {
        let mut hasher = Sha256::new();
        hasher.update(app.as_bytes());
        hasher.update(message.as_bytes());
        hasher.update(stack.chars().take(1000).collect::<String>().as_bytes());
        hex::encode(hasher.finalize())
    };
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into crash_reports
               (app, app_version, version_code, platform, message, stack, fingerprint)
           values ($1, $2, $3, $4, $5, $6, $7)
           on conflict (app, fingerprint) do update set
               occurrences = crash_reports.occurrences + 1,
               app_version = excluded.app_version,
               version_code = excluded.version_code,
               platform = excluded.platform,
               stack = excluded.stack,
               resolved = false,
               last_seen_at = now()
           returning id"#,
        app,
        app_version,
        version_code,
        platform,
        message,
        stack,
        fingerprint
    )?;
    crate::platform::app_log(
        &state,
        "error",
        "crash",
        &format!("Crash {app} {app_version}: {message}"),
        json!({ "crash_id": id, "app": app, "version_code": version_code }),
    )
    .await;
    Ok(Json(json!({ "id": id, "recorded": true })))
}

#[derive(Deserialize)]
struct CrashQuery {
    limit: Option<i64>,
    resolved: Option<bool>,
}

async fn list_crashes(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<CrashQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    #[derive(sqlx::FromRow)]
    struct Row {
        id: Uuid,
        app: String,
        app_version: String,
        version_code: i64,
        platform: String,
        message: String,
        stack: String,
        occurrences: i64,
        resolved: bool,
        first_seen_at: chrono::DateTime<chrono::Utc>,
        last_seen_at: chrono::DateTime<chrono::Utc>,
    }
    let limit = query.limit.unwrap_or(100).clamp(1, 500);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        r#"select id, app, app_version, version_code, platform, message, stack,
                  occurrences, resolved, first_seen_at, last_seen_at
           from crash_reports
           where ($1::bool is null or resolved = $1)
           order by last_seen_at desc limit $2"#,
        query.resolved,
        limit
    )?;
    Ok(Json(json!({
        "crashes": rows.into_iter().map(|row| json!({
            "id": row.id,
            "app": row.app,
            "app_version": row.app_version,
            "version_code": row.version_code,
            "platform": row.platform,
            "message": row.message,
            "stack": row.stack,
            "occurrences": row.occurrences,
            "resolved": row.resolved,
            "first_seen_at": row.first_seen_at,
            "last_seen_at": row.last_seen_at,
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
struct PatchCrashBody {
    resolved: bool,
}

async fn patch_crash(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchCrashBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update crash_reports set resolved = $1 where id = $2",
        body.resolved,
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    Ok(Json(json!({ "id": id, "resolved": body.resolved })))
}

// ---------------------------------------------------------------------------
// Logi i status systemu (superadmin)
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
struct LogQuery {
    limit: Option<i64>,
    level: Option<String>,
}

async fn list_logs(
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
    let level = query
        .level
        .as_deref()
        .map(str::trim)
        .filter(|value| matches!(*value, "info" | "warn" | "error"));
    let limit = query.limit.unwrap_or(200).clamp(1, 1000);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        r#"select id, level, target, message, context, created_at
           from app_logs
           where ($1::text is null or level = $1)
           order by created_at desc limit $2"#,
        level,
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

async fn system_status(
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
    let web_subscriptions: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from web_push_subscriptions"
    )?;
    let open_crashes: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from crash_reports where resolved = false"
    )?;
    let heartbeat = crate::platform::state_get(&state, "heartbeat").await;
    Ok(Json(json!({
        "version": env!("SLAVSZTANGA_VERSION"),
        "environment": state.config.environment,
        "uptime_seconds": crate::platform::uptime_seconds(),
        "started_at": crate::platform::started_at(),
        "heartbeat": heartbeat,
        "fcm_configured": crate::notify::fcm_configured(&state),
        "web_push_configured": crate::webpush::configured(&state),
        "web_push_subscriptions": web_subscriptions,
        "backup_report_configured": state.config.backup_report_token.is_some(),
        "monitor_configured": state.config.monitor_token.is_some(),
        "open_crashes": open_crashes,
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

// ---------------------------------------------------------------------------
// Raporty zewnętrzne (token w nagłówku x-report-token)
// ---------------------------------------------------------------------------

fn check_report_token(headers: &HeaderMap, expected: Option<&str>) -> Result<(), AppError> {
    let Some(expected) = expected.filter(|value| !value.trim().is_empty()) else {
        return Err(AppError::NotFound);
    };
    let provided = headers
        .get("x-report-token")
        .and_then(|value| value.to_str().ok())
        .unwrap_or_default();
    // Porównanie w stałym czasie dla równych długości.
    let ok = provided.len() == expected.len()
        && provided
            .bytes()
            .zip(expected.bytes())
            .fold(0u8, |acc, (a, b)| acc | (a ^ b))
            == 0;
    if ok {
        Ok(())
    } else {
        Err(AppError::Unauthorized)
    }
}

#[derive(Deserialize)]
struct BackupReportBody {
    status: String,
    destination: Option<String>,
    object_key: Option<String>,
    size_bytes: Option<i64>,
    detail: Option<String>,
}

async fn backup_report(
    State(state): State<AppState>,
    headers: HeaderMap,
    ValidatedJson(body): ValidatedJson<BackupReportBody>,
) -> Result<Json<Value>, AppError> {
    check_report_token(&headers, state.config.backup_report_token.as_deref())?;
    let status = body.status.trim();
    if !matches!(status, "ok" | "error") {
        return Err(AppError::validation(
            "Status backupu: ok albo error.".into(),
        ));
    }
    let destination: String = body
        .destination
        .unwrap_or_default()
        .chars()
        .take(300)
        .collect();
    let object_key: String = body
        .object_key
        .unwrap_or_default()
        .chars()
        .take(500)
        .collect();
    let detail: String = body.detail.unwrap_or_default().chars().take(1000).collect();
    let size_bytes = body.size_bytes.unwrap_or(0).max(0);
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into backup_runs (status, destination, object_key, size_bytes, detail)
           values ($1, $2, $3, $4, $5)"#,
        status,
        destination,
        object_key,
        size_bytes,
        detail
    )?;
    if status == "error" {
        crate::platform::app_log(
            &state,
            "error",
            "backup",
            &format!("Backup nieudany: {detail}"),
            json!({ "destination": destination, "object_key": object_key }),
        )
        .await;
        crate::platform::notify_superadmins(
            &state,
            "system_backup",
            "Backup nieudany",
            &format!("Skrypt backupu zgłosił błąd. {detail}"),
        )
        .await;
    } else {
        crate::platform::app_log(
            &state,
            "info",
            "backup",
            &format!("Backup zapisany: {object_key} ({size_bytes} B)"),
            json!({ "destination": destination }),
        )
        .await;
    }
    Ok(Json(json!({ "recorded": true })))
}

#[derive(Deserialize)]
struct UptimeAlertBody {
    status: String,
    detail: Option<String>,
}

/// Zewnętrzny monitoring (inny host / usługa) zgłasza niedostępność albo
/// powrót usługi; alert trafia do superadmina w platformie. Uwaga: gdy
/// backend leży, endpoint też jest niedostępny — dlatego równolegle działa
/// heartbeat, który po powrocie zgłasza długość przerwy.
async fn uptime_alert(
    State(state): State<AppState>,
    headers: HeaderMap,
    ValidatedJson(body): ValidatedJson<UptimeAlertBody>,
) -> Result<Json<Value>, AppError> {
    check_report_token(&headers, state.config.monitor_token.as_deref())?;
    let status = body.status.trim();
    if !matches!(status, "down" | "up" | "degraded") {
        return Err(AppError::validation(
            "Status monitoringu: down, up albo degraded.".into(),
        ));
    }
    let detail: String = body.detail.unwrap_or_default().chars().take(500).collect();
    let (level, title) = match status {
        "down" => ("error", "Monitoring: usługa niedostępna"),
        "degraded" => ("warn", "Monitoring: usługa działa gorzej"),
        _ => ("info", "Monitoring: usługa działa"),
    };
    crate::platform::app_log(
        &state,
        level,
        "uptime",
        &format!("{title}. {detail}"),
        json!({ "status": status }),
    )
    .await;
    crate::platform::notify_superadmins(
        &state,
        "system_uptime",
        title,
        if detail.is_empty() {
            "Zewnętrzny monitoring zmienił status usługi."
        } else {
            &detail
        },
    )
    .await;
    Ok(Json(json!({ "recorded": true })))
}
