//! Etap A: sesje treningowe z miejscem.
//! - POST /sessions/own — zawodnik dodaje własny trening (miejsce + ćwiczenia);
//!   sesja pozaklubowa czeka na potwierdzenie trenera (pending).
//! - GET /sessions/pending — trener: sesje do potwierdzenia.
//! - PATCH /assignments/{id}/confirm — trener potwierdza/odrzuca sesję.
//! - GET /sessions?from&to&location_type&athlete_id — lista sesji z filtrami
//!   (kalendarz weba/aplikacji, kolory miejsca).
//! - GET /stats/by-location — frekwencja i objętość wg miejsca treningu.

use crate::access::{require_athlete, require_staff};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify;
use crate::rules::{self, PlanVisibility};
use crate::sessions::{self, SessionFields};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, patch, post},
};
use chrono::NaiveDate;
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

mod extra;
mod list;
mod own;

use self::extra::*;
use self::list::*;
use self::own::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/sessions", get(list_sessions))
        .route("/sessions/own", post(create_own_session))
        .route("/sessions/pending", get(pending_sessions))
        .route("/sessions/extra", get(extra_sessions))
        .route("/assignments/{id}/confirm", patch(confirm_session))
        .route("/stats/by-location", get(stats_by_location))
}
