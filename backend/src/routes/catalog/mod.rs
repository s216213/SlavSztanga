use crate::access::{self, require_staff};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::{self, AppState};
use crate::validate::{self, like_contains};
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

mod exercise_crud;
mod exercises;
mod tags;

use self::exercise_crud::*;
use self::exercises::*;
use self::tags::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/exercises", get(list_exercises).post(create_exercise))
        .route(
            "/exercises/{id}",
            get(get_exercise)
                .patch(patch_exercise)
                .delete(delete_exercise),
        )
        .route("/exercises/{id}/archive", post(archive_exercise))
        .route("/exercises/{id}/restore", post(restore_exercise))
        .route("/tags", get(list_tags).post(create_tag))
        .route(
            "/tags/{id}",
            axum::routing::patch(patch_tag).delete(archive_tag),
        )
        .route("/tags/{id}/restore", post(restore_tag))
}
