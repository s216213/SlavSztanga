//! Endpointy platformowe: crash reporting aplikacji, logi backendu
//! i status systemu dla superadmina oraz raporty zewnętrzne
//! (backup / monitoring uptime) na token.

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

mod crashes;
mod logs_system;
mod reports;

use self::crashes::*;
use self::logs_system::*;
use self::reports::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/crash-reports", post(create_crash_report))
        .route("/admin/crashes", get(list_crashes))
        .route("/admin/crashes/{id}", patch(patch_crash))
        .route("/admin/logs", get(list_logs))
        .route("/admin/system", get(system_status))
        .route("/system/backup-report", post(backup_report))
        .route("/system/uptime-alert", post(uptime_alert))
}

/// Filtr zakresu dat Dev tools: RFC3339 albo sama data RRRR-MM-DD
/// (`to` jako data obejmuje cały dzień, do 23:59:59 UTC).
fn parse_date_bound(
    raw: Option<&str>,
    label: &str,
    end_of_day: bool,
) -> Result<Option<chrono::DateTime<chrono::Utc>>, AppError> {
    let Some(raw) = raw.map(str::trim).filter(|value| !value.is_empty()) else {
        return Ok(None);
    };
    if let Ok(parsed) = chrono::DateTime::parse_from_rfc3339(raw) {
        return Ok(Some(parsed.with_timezone(&chrono::Utc)));
    }
    let date = chrono::NaiveDate::parse_from_str(raw, "%Y-%m-%d").map_err(|_| {
        AppError::validation(format!(
            "{label}: podaj datę RRRR-MM-DD albo datę i godzinę ISO"
        ))
    })?;
    let time = if end_of_day {
        chrono::NaiveTime::from_hms_opt(23, 59, 59).expect("23:59:59")
    } else {
        chrono::NaiveTime::from_hms_opt(0, 0, 0).expect("00:00:00")
    };
    Ok(Some(date.and_time(time).and_utc()))
}

fn require_admin(actor: &crate::auth::Actor) -> Result<(), AppError> {
    if actor.is_superadmin() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}
