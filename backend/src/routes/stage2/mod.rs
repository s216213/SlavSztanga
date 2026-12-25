//! Etap 2: plan startu na zawodach (próby deklarowane, talerze) oraz
//! propozycje automatycznej progresji (akceptacja trenera, bez cichej
//! zmiany planu).
//! Powiadomienia wyłącznie personalne przez `crate::notify::deliver`.

use crate::access;
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, EntityRef};
use crate::rules;
use crate::stage2::{self, LoggedSet};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post, put},
};
use chrono::{DateTime, NaiveDate, Utc};
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::collections::BTreeMap;
use uuid::Uuid;

mod plates;
mod progression;
mod proposals;
mod start_plan;

use self::plates::*;
use self::progression::*;
use self::proposals::*;
use self::start_plan::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/plate-calculator", get(plate_calculator))
        .route("/events/{id}/start-plans", get(start_plans))
        .route(
            "/events/{id}/entries/{athlete_id}/start-plan",
            put(save_start_plan),
        )
        .route("/progression/generate", post(generate_progression))
        .route("/progression/proposals", get(list_proposals))
        .route("/progression/proposals/{id}/accept", post(accept_proposal))
        .route("/progression/proposals/{id}/reject", post(reject_proposal))
}
