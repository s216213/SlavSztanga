//! Flagi funkcji: publiczny odczyt dla klientów (bez logowania, żeby
//! ekran logowania też znał tryb konserwacji i wygląd) oraz zapis
//! wyłącznie superadmina. Kontrakt: docs/FLAGI.md.

use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::flags;
use crate::state::AppState;
use axum::{Json, Router, extract::State, routing::get};
use serde::Deserialize;
use serde_json::{Map, Value, json};

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/flags", get(public_flags))
        .route("/admin/flags", get(admin_flags).patch(patch_flags))
}

/// GET /flags — mapa klucz → wartość typowana (bool/int/string).
/// Tylko znane klucze z rejestru; brak nadpisania = wartość domyślna.
async fn public_flags(State(state): State<AppState>) -> Result<Json<Value>, AppError> {
    Ok(Json(json!({ "flags": flags::load_flags(&state).await? })))
}

/// GET /admin/flags — flagi + metadane rejestru do panelu superadmina.
async fn admin_flags(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    Ok(Json(json!({
        "flags": flags::load_flags(&state).await?,
        "definitions": flags::flag_definitions_json(),
    })))
}

#[derive(Deserialize)]
struct PatchFlagsBody {
    flags: Map<String, Value>,
}

/// PATCH /admin/flags {"flags": {"new_look": false, ...}} — walidacja
/// kluczy/typów/zakresów całości, zapis w transakcji + audyt.
/// Zwraca pełną aktualną mapę flag.
async fn patch_flags(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<PatchFlagsBody>,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let flags = flags::save_flags(&state, actor.id, &body.flags).await?;
    Ok(Json(json!({ "flags": flags })))
}

pub fn require_superadmin(actor: &crate::auth::Actor) -> Result<(), AppError> {
    if actor.is_superadmin() && actor.preview_as.is_none() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}
