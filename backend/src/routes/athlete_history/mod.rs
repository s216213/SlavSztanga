//! Historia startów i statystyki zawodnika (migracja 025).
//! Starty uzupełnia trener (także sprzed platformy, `historical`),
//! zawodnik widzi swoje, trener swoich. Flagi `start_history`
//! i `stats` wyłączają odpowiednio CRUD i statystyki (403
//! `feature_disabled`).

use crate::access::{self, AthleteRow};
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::rules::{self, Sex};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::get,
};
use chrono::NaiveDate;
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

mod starts;
mod stats;

use self::starts::*;
use self::stats::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/athletes/{id}/starts", get(list_starts).post(create_start))
        .route(
            "/athletes/{id}/starts/{start_id}",
            get(get_start).patch(patch_start).delete(delete_start),
        )
        .route("/athletes/{id}/stats", get(athlete_stats))
}

/// Zawodnik z parametru ścieżki (slug albo UUID) + kontrola dostępu
/// jak wszędzie: superadmin / trener zawodnika / admin klubu / on sam.
async fn resolve_athlete(
    state: &AppState,
    actor: &Actor,
    raw_id: &str,
) -> Result<AthleteRow, AppError> {
    let athlete_id = access::resolve_athlete_id(state, raw_id).await?;
    access::require_athlete(state, actor, athlete_id).await
}

async fn require_flag(state: &AppState, key: &str, label: &str) -> Result<(), AppError> {
    if crate::flags::flag_bool(state, key).await {
        Ok(())
    } else {
        Err(AppError::FeatureDisabled(format!(
            "{label} jest obecnie wyłączona przez administratora"
        )))
    }
}

/// Zapis startów: tylko personel widzący zawodnika (nie sam zawodnik,
/// nie podgląd tylko-do-odczytu).
fn require_start_editor(actor: &Actor) -> Result<(), AppError> {
    if actor.is_staff() && actor.preview_as.is_none() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}
