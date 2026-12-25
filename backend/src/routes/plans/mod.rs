use crate::access::require_staff;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify;
use crate::sessions::{self, SessionFields};
use crate::state::AppState;
use crate::validate::{self, notes};
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use chrono::{Datelike, Duration, NaiveDate, Weekday};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

mod assignments;
mod athletes;
mod groups;
mod plan_crud;
mod templates;
mod types;
#[cfg(test)]
mod unit_tests;

use self::assignments::*;
use self::athletes::*;
use self::groups::*;
use self::plan_crud::*;
use self::templates::*;
use self::types::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/plans", get(list_plans).post(create_plan))
        .route(
            "/plans/{id}",
            get(get_plan).patch(patch_plan).delete(archive_plan),
        )
        .route("/plans/{id}/items", axum::routing::put(replace_items))
        .route("/plans/{id}/copy", post(copy_plan))
        .route("/plans/{id}/assign", post(assign_plan))
        .route("/plans/{id}/restore", post(restore_plan))
        .route("/assignments", get(list_assignments))
        .route("/assignments/copy-week", post(copy_week))
        .route(
            "/assignments/{id}",
            axum::routing::patch(patch_assignment).delete(archive_assignment),
        )
        .route("/assignments/{id}/restore", post(restore_assignment))
        .route("/week-templates", get(list_templates).post(create_template))
        .route(
            "/week-templates/{id}",
            axum::routing::patch(patch_template).delete(delete_template),
        )
        .route("/week-templates/{id}/copy", post(copy_template))
        .route("/week-templates/{id}/assign", post(assign_template))
        .route("/week-templates/{id}/preview", post(preview_template))
        .route("/groups", get(list_groups).post(create_group))
        .route(
            "/groups/{id}",
            axum::routing::patch(patch_group).delete(delete_group),
        )
        .route(
            "/groups/{id}/members",
            axum::routing::put(set_group_members),
        )
        .route("/athletes", get(list_athletes).post(create_athlete))
        .route("/athletes/{id}", get(get_athlete).patch(patch_athlete))
        .route(
            "/athletes/{id}/reset-password",
            post(reset_athlete_password),
        )
}
