//! Stan platformy: logi backendu w bazie (panel admina), heartbeat
//! i monitoring uptime z alertem do superadmina w platformie oraz
//! pilnowanie świeżości backupu raportowanego przez skrypt backupu.

use crate::state::AppState;
use serde_json::{Value, json};
use std::sync::OnceLock;
use uuid::Uuid;

static STARTED_AT: OnceLock<i64> = OnceLock::new();

pub fn started_at() -> i64 {
    *STARTED_AT.get_or_init(|| chrono::Utc::now().timestamp())
}

pub fn uptime_seconds() -> i64 {
    (chrono::Utc::now().timestamp() - started_at()).max(0)
}

/// Zapisuje wpis logu backendu do bazy (widoczny w panelu admina).
/// Błąd zapisu logu nigdy nie psuje żądania, które go wywołało.
pub async fn app_log(state: &AppState, level: &str, target: &str, message: &str, context: Value) {
    let message: String = message.chars().take(2000).collect();
    let result = dbq!(
        execute,
        pool & state.pool,
        "insert into app_logs (level, target, message, context) values ($1, $2, $3, $4)",
        level,
        target,
        message,
        sqlx::types::Json(context)
    );
    if let Err(err) = result {
        tracing::warn!(error = %err, "nie udało się zapisać logu platformy");
    }
}

pub async fn state_get(state: &AppState, key: &str) -> Option<Value> {
    let row: Option<sqlx::types::Json<Value>> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select value from platform_state where key = $1",
        key
    )
    .ok()
    .flatten();
    row.map(|value| value.0)
}

pub async fn state_set(state: &AppState, key: &str, value: Value) {
    let _ = dbq!(
        execute,
        pool & state.pool,
        r#"insert into platform_state (key, value, updated_at) values ($1, $2, now())
           on conflict (key) do update set value = excluded.value, updated_at = now()"#,
        key,
        sqlx::types::Json(value)
    );
}

/// Znacznik ostatniego wykonania ticka/zadania (Dev tools: stan systemu).
/// `result` to krótkie podsumowanie liczbowe; błąd zapisu nie psuje ticka.
pub async fn record_tick(state: &AppState, name: &str, result: Value) {
    state_set(
        state,
        &format!("tick:{name}"),
        json!({
            "at": chrono::Utc::now().timestamp(),
            "result": result,
        }),
    )
    .await;
}

/// Powiadomienie systemowe do wszystkich superadminów (skrzynka + push
/// personalny FCM, jak każde powiadomienie w platformie).
pub async fn notify_superadmins(state: &AppState, kind: &str, title: &str, body: &str) {
    let admins: Vec<Uuid> = match dbq!(
        scalar_all,
        pool & state.pool,
        "select id from users where role = 'superadmin' and archived_at is null and blocked = false"
    ) {
        Ok(rows) => rows,
        Err(err) => {
            tracing::warn!(error = %err, "nie udało się pobrać superadminów do alertu");
            return;
        }
    };
    for admin in admins {
        if let Err(err) = crate::notify::deliver(state, admin, kind, title, body, None).await {
            tracing::warn!(error = %err, "alert systemowy nie został dostarczony");
        }
    }
}

/// Przy starcie: jeśli poprzedni heartbeat jest stary, serwer miał przerwę
/// (restart / awaria / brak prądu na VM) — superadmin dostaje alert
/// w platformie z długością przerwy. Pierwszy start nie alarmuje.
pub async fn startup_check(state: &AppState) {
    let now = chrono::Utc::now().timestamp();
    let previous = state_get(state, "heartbeat").await;
    if let Some(previous_at) = previous
        .as_ref()
        .and_then(|value| value.get("at"))
        .and_then(Value::as_i64)
    {
        let gap = now - previous_at;
        // Heartbeat leci co 30 s; przerwa powyżej 10 minut to zdarzenie,
        // zwykły deploy trwa krócej i nie spamuje alertami.
        if gap > 600 {
            let minutes = gap / 60;
            app_log(
                state,
                "warn",
                "uptime",
                &format!("Serwer wrócił po przerwie {minutes} min"),
                json!({ "gap_seconds": gap, "version": env!("SLAVSZTANGA_VERSION") }),
            )
            .await;
            notify_superadmins(
                state,
                "system_uptime",
                "Serwer SlavSztanga wrócił",
                &format!(
                    "Backend był niedostępny ok. {minutes} min. Wersja {} działa ponownie.",
                    env!("SLAVSZTANGA_VERSION")
                ),
            )
            .await;
        }
    }
    state_set(
        state,
        "heartbeat",
        json!({ "at": now, "version": env!("SLAVSZTANGA_VERSION") }),
    )
    .await;
    app_log(
        state,
        "info",
        "startup",
        &format!(
            "Backend {} wystartował (środowisko: {})",
            env!("SLAVSZTANGA_VERSION"),
            state.config.environment
        ),
        json!({ "environment": state.config.environment }),
    )
    .await;
}

/// Tick co 30 s z pętli w main: heartbeat, świeżość backupu, czyszczenie
/// starych logów. Każdy krok jest niezależny i nie wywraca pętli.
pub async fn tick(state: &AppState) {
    let now = chrono::Utc::now().timestamp();
    state_set(
        state,
        "heartbeat",
        json!({ "at": now, "version": env!("SLAVSZTANGA_VERSION") }),
    )
    .await;
    backup_freshness_check(state, now).await;
    // Logi trzymamy 30 dni; kasowanie raz na tick jest tanie (indeks daty).
    let cutoff = chrono::Utc::now() - chrono::Duration::days(30);
    let _ = dbq!(
        execute,
        pool & state.pool,
        "delete from app_logs where created_at < $1",
        cutoff
    );
}

/// Jeśli raportowanie backupu jest włączone (BACKUP_REPORT_TOKEN),
/// a ostatni udany backup ma ponad 26 h, superadmin dostaje alert
/// (maks. raz na dobę).
async fn backup_freshness_check(state: &AppState, now: i64) {
    if state.config.backup_report_token.is_none() {
        return;
    }
    let last_ok: Option<chrono::DateTime<chrono::Utc>> = dbq!(
        scalar_null,
        pool & state.pool,
        "select max(created_at) from backup_runs where status = 'ok'"
    )
    .ok()
    .flatten();
    let stale = match last_ok {
        Some(at) => now - at.timestamp() > 26 * 3600,
        // Brak jakiegokolwiek raportu alarmuje dopiero po dobie od
        // pierwszego heartbeatu, żeby świeża instalacja nie spamowała.
        None => uptime_seconds() > 24 * 3600,
    };
    if !stale {
        return;
    }
    let last_alert = state_get(state, "backup_alert_at")
        .await
        .and_then(|value| value.get("at").and_then(Value::as_i64))
        .unwrap_or(0);
    if now - last_alert < 24 * 3600 {
        return;
    }
    state_set(state, "backup_alert_at", json!({ "at": now })).await;
    let detail = match last_ok {
        Some(at) => format!(
            "Ostatni udany backup: {}. Sprawdź skrypt backupu na serwerze.",
            at.format("%Y-%m-%d %H:%M UTC")
        ),
        None => "Skrypt backupu nie zaraportował jeszcze żadnego udanego backupu.".into(),
    };
    app_log(state, "warn", "backup", &detail, json!({})).await;
    notify_superadmins(state, "system_backup", "Backup wymaga uwagi", &detail).await;
}
