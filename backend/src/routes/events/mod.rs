//! Kalendarz zawodów i wydarzeń: wydarzenia trenera (zawody, zgrupowania,
//! badania, inne), zgłoszenia/starty zawodników z potwierdzeniami,
//! deklaracjami, ważeniem i wynikami (dwubój + Sinclair liczone w kodzie).
//! Powiadomienia personalne przez `crate::notify::deliver` — wyłącznie do
//! odbiorców wydarzenia (widoczność: wszyscy zawodnicy trenera / grupa /
//! wybrani), nigdy do innych kont.

use crate::access;
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, EntityRef};
use crate::rules::{self, Sex};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, patch, post},
};
use chrono::{DateTime, Datelike, Utc};
use serde::{Deserialize, Serialize};
use serde_json::json;
use uuid::Uuid;

mod audience;
mod crud;
mod departure;
mod entries;
mod queries;
mod weigh;
mod withdrawal;

use self::audience::*;
use self::crud::*;
use self::departure::*;
pub use self::departure::{departure_reminder_run_at, departure_reminder_tick};
pub use self::entries::*;
use self::queries::*;
use self::weigh::*;
pub use self::weigh::{weigh_in_reminder_run_at, weigh_in_reminder_tick};
use self::withdrawal::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/events", get(list_events).post(create_event))
        .route("/events/mine", get(my_entries))
        .route(
            "/events/{id}",
            get(event_detail).patch(update_event).delete(archive_event),
        )
        .route("/events/{id}/entries", post(add_entries))
        .route(
            "/events/{id}/entries/{athlete_id}",
            patch(update_entry).delete(remove_entry),
        )
        .route("/events/{id}/confirm", post(confirm_entry))
        .route("/events/{id}/withdraw", post(request_withdrawal))
        .route(
            "/events/{id}/entries/{athlete_id}/withdrawal-decision",
            post(decide_withdrawal),
        )
        .route("/events/{id}/departure", patch(set_departure))
        .route(
            "/events/{id}/external-participants",
            post(add_external_participant),
        )
        .route(
            "/events/{id}/external-participants/{participant_id}",
            patch(update_external_participant).delete(remove_external_participant),
        )
        .route(
            "/events/{id}/weigh-ins",
            get(weigh_in_status).post(create_weigh_in),
        )
}
