use crate::access::require_athlete;
use crate::auth::{self, Actor};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, Earned};
use crate::records;
use crate::rules::{self, PlanVisibility, Sex};
use crate::sessions::{self, SessionFields};
use crate::state::AppState;
use crate::validate::{self, notes};
use axum::{
    Json, Router,
    body::Bytes,
    extract::{
        Path, Query, State,
        ws::{Message, WebSocket, WebSocketUpgrade},
    },
    http::HeaderMap,
    response::IntoResponse,
    routing::{delete, get, post},
};
use chrono::{Datelike, NaiveDate};
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::collections::HashMap;
use uuid::Uuid;

mod alerts;
mod attendance;
mod dashboard;
mod log_helpers;
mod logs;
mod notifications;
mod ranking;
mod record_submissions;
mod records_weight;
mod schedule;
mod search;

use self::alerts::*;
use self::attendance::*;
use self::dashboard::*;
use self::log_helpers::*;
use self::logs::*;
use self::notifications::*;
use self::ranking::*;
use self::record_submissions::*;
use self::records_weight::*;
use self::schedule::*;
use self::search::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/schedule", get(schedule))
        .route("/logs", get(list_logs).post(create_log).delete(clear_logs))
        .route("/logs/{id}", get(get_log).delete(delete_log))
        .route("/sync", post(sync_logs))
        .route("/records", get(list_records).post(manual_record))
        .route("/records/confirm", post(confirm_record))
        .route(
            "/records/submissions",
            get(list_submissions).post(create_submission),
        )
        .route(
            "/records/submissions/{id}/decision",
            post(decide_submission),
        )
        .route(
            "/records/{id}",
            axum::routing::patch(patch_record).delete(archive_record),
        )
        .route("/records/{id}/restore", post(restore_record))
        .route("/logs/{id}/comments", post(comment_log))
        .route("/search", get(search))
        .route("/athletes/{id}/plan-preview", get(plan_preview))
        .route(
            "/body-weight",
            get(list_weight).post(add_weight).delete(delete_weight),
        )
        .route("/body-weight/target", post(set_weight_target))
        .route("/ranking", get(ranking))
        .route("/ranking/period", get(ranking_period))
        .route("/athletes/{id}/form", get(athlete_form))
        .route("/alerts", get(alerts))
        .route("/alerts/notify", post(alerts_notify))
        .route("/attendance", get(list_attendance).put(mark_attendance))
        .route("/attendance/me", get(my_attendance))
        .route("/dashboard", get(dashboard))
        .route("/coach/weekly-summary", get(coach_weekly_summary))
        .route("/coach/muted-athletes", get(list_muted_athletes))
        .route(
            "/coach/muted-athletes/{athlete_id}",
            post(set_muted_athlete),
        )
        .route("/coach/team-sinclair", get(team_sinclair))
        .route("/progress", get(progress))
        .route("/achievements", get(list_achievement_defs))
        .route("/athletes/{id}/achievements", get(athlete_achievements))
        .route("/me/achievements", get(my_achievements))
        .route("/notifications", get(list_notifications))
        .route("/notifications/read", post(read_notifications))
        .route("/notifications/{id}", delete(delete_notification))
        .route("/notifications/{id}/restore", post(restore_notification))
        .route(
            "/notifications/delete-read",
            post(delete_read_notifications),
        )
        .route("/devices", post(register_device))
        .route("/devices/unregister", post(unregister_device))
        .route("/ws", get(ws_upgrade))
        .route("/ws/ticket", post(ws_ticket))
}
