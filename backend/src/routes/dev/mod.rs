//! Dev tools superadmina: symulacja daty (tylko ręczne zadania),
//! podgląd powiadomień/wyciszeń/ukrytych kont, inspekcja konta,
//! ręczne zadania (ticki) i reset danych TEST (tylko staging).
//! Logi/crashe/system/test push/eksport/import żyją w istniejących
//! endpointach /admin/* (rozszerzone o filtry i pola).

use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::routes::flags::require_superadmin;
use crate::state::AppState;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

mod inspect;
mod jobs;

use self::inspect::*;
use self::jobs::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route(
            "/admin/dev/clock",
            get(get_clock).put(set_clock).delete(clear_clock),
        )
        .route("/admin/dev/notifications", get(list_notifications))
        .route("/admin/dev/mutes", get(list_mutes))
        .route("/admin/dev/accounts/{id}", get(inspect_account))
        .route("/admin/dev/jobs/{job}", post(run_job))
        .route("/admin/dev/reset-test", post(reset_test))
}

/// Efektywne „teraz” ręcznych zadań dev: prawdziwy czas + offset
/// symulacji, jeśli ustawiona. Produkcyjne ticki w tle tego nie używają.
pub(super) async fn dev_now(state: &AppState) -> (chrono::DateTime<chrono_tz::Tz>, bool, i64) {
    let guard = state.dev_clock.lock().await;
    match guard.as_ref() {
        Some(clock) => (clock.effective_now(), true, clock.offset_seconds),
        None => (crate::rules::warsaw_now(), false, 0),
    }
}

/// GET /admin/dev/clock — status symulacji daty.
async fn get_clock(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let guard = state.dev_clock.lock().await;
    Ok(Json(match guard.as_ref() {
        Some(clock) => clock.status_json(),
        None => json!({
            "simulated": false,
            "offset_seconds": 0,
            "effective_now": crate::rules::warsaw_now().to_rfc3339(),
            "real_now": crate::rules::warsaw_now().to_rfc3339(),
        }),
    }))
}

#[derive(Deserialize)]
struct ClockBody {
    offset_seconds: Option<i64>,
    simulated_now: Option<String>,
}

/// PUT /admin/dev/clock {"offset_seconds": 86400} albo
/// {"simulated_now": "2027-01-04T08:00:00+01:00"} — ustawia offset
/// symulacji (maks. ±366 dni) wyłącznie dla ręcznych zadań dev.
async fn set_clock(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ClockBody>,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let offset_seconds = match (body.offset_seconds, body.simulated_now.as_deref()) {
        (Some(offset), None) => offset,
        (None, Some(raw)) => {
            let target = chrono::DateTime::parse_from_rfc3339(raw.trim()).map_err(|_| {
                AppError::validation(
                    "simulated_now: podaj datę i godzinę ISO, np. 2027-01-04T08:00:00+01:00".into(),
                )
            })?;
            target.timestamp() - chrono::Utc::now().timestamp()
        }
        _ => {
            return Err(AppError::validation(
                "Podaj dokładnie jedno: offset_seconds albo simulated_now".into(),
            ));
        }
    };
    if offset_seconds.abs() > 366 * 24 * 3600 {
        return Err(AppError::validation(
            "Offset symulacji daty: maksymalnie ±366 dni".into(),
        ));
    }
    let clock = crate::flags::DevClock {
        offset_seconds,
        set_by: actor.id,
        set_at: chrono::Utc::now(),
    };
    let status = clock.status_json();
    *state.dev_clock.lock().await = Some(clock);
    crate::access::audit(
        &state,
        actor.id,
        "dev_clock_set",
        "dev_tools",
        None,
        json!({ "offset_seconds": offset_seconds }),
    )
    .await?;
    crate::platform::app_log(
        &state,
        "warn",
        "dev_tools",
        &format!("Symulacja daty włączona (offset {offset_seconds} s) — tylko ręczne zadania dev"),
        json!({ "offset_seconds": offset_seconds, "actor_id": actor.id }),
    )
    .await;
    Ok(Json(status))
}

/// DELETE /admin/dev/clock — wyłącza symulację daty.
async fn clear_clock(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let previous = state.dev_clock.lock().await.take();
    crate::access::audit(
        &state,
        actor.id,
        "dev_clock_clear",
        "dev_tools",
        None,
        json!({
            "previous_offset_seconds": previous.as_ref().map(|clock| clock.offset_seconds),
        }),
    )
    .await?;
    Ok(Json(json!({
        "simulated": false,
        "offset_seconds": 0,
        "effective_now": crate::rules::warsaw_now().to_rfc3339(),
        "real_now": crate::rules::warsaw_now().to_rfc3339(),
    })))
}

/// POST /admin/dev/reset-test — reset danych TEST, wyłącznie staging
/// (produkcja: 403). Ten sam guard ma /admin/cleanup-test.
async fn reset_test(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    Ok(Json(
        crate::routes::admin::cleanup_test_data(&state, actor.id).await?,
    ))
}
