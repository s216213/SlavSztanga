//! Komunikacja trener <-> zawodnik przez powiadomienia (skrzynka + push FCM
//! przez `crate::notify::notify_user`). Nie ma osobnej tabeli wiadomości:
//! każde powiadomienie ląduje w `notifications` odbiorcy, a anty-spam
//! liczymy z tej tabeli (kind + encja zawodnika + created_at).

use crate::access::{self, AthleteRow};
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, EntityRef};
use crate::rules;
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::State,
    routing::{get, post},
};
use chrono::{DateTime, Datelike, NaiveDate, TimeZone, Utc};
use chrono_tz::Europe::Warsaw;
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

mod athletes;
mod coach;

use self::athletes::*;
use self::coach::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/messages/plan-request", post(plan_request))
        .route("/messages/presence", post(presence))
        .route("/messages/question", post(question))
        .route("/messages/reminder", post(reminder))
        .route("/messages/announcement", post(announcement))
        .route("/messages/sent", get(sent_history))
}
