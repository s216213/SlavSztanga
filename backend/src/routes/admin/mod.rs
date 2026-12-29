use crate::accounts::{self, NewAccount};
use crate::auth::{self, generate_password};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::rules::{self, AchievementRule};
use crate::state::{AppState, UserDto};
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

mod achievements;
mod archive;
mod devices;
mod export;
mod export_tables;
mod settings;
mod user_roles;
mod users;

pub use self::achievements::cleanup_test_data;
use self::achievements::*;
pub use self::archive::*;
use self::devices::*;
use self::export::*;
use self::settings::*;
use self::user_roles::*;
use self::users::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/admin/users", get(list_users).post(create_user))
        .route("/admin/users/{id}", axum::routing::patch(patch_user))
        .route("/admin/users/{id}/block", post(block_user))
        .route("/admin/users/{id}/archive", post(archive_user))
        .route("/admin/users/{id}/restore", post(restore_user))
        .route("/admin/users/{id}/reset-password", post(reset_password))
        .route(
            "/admin/users/{id}/temporary-password",
            get(temporary_password),
        )
        .route("/admin/audit", get(audit))
        .route("/admin/archive/purge-all", post(purge_all_archived))
        .route(
            "/admin/archive/{kind}/{id}",
            axum::routing::delete(delete_archived),
        )
        .route("/admin/stats", get(stats))
        .route("/admin/settings", get(admin_settings).patch(patch_settings))
        .route(
            "/admin/achievements",
            get(list_achievements).post(create_achievement),
        )
        .route(
            "/admin/achievements/{id}",
            axum::routing::patch(patch_achievement).delete(archive_achievement),
        )
        .route(
            "/admin/achievements/{id}/restore",
            post(restore_achievement),
        )
        .route(
            "/admin/achievements/{id}/permanent",
            axum::routing::delete(delete_achievement_permanent),
        )
        .route("/admin/export", get(export))
        .route("/admin/import", post(import_catalog))
        .route("/admin/cleanup-test", post(cleanup_test))
        .route("/admin/devices", get(list_devices))
        .route("/admin/notifications/test", post(test_notification))
        .route("/settings", get(public_settings))
        .route("/settings/reminders", axum::routing::patch(patch_reminders))
}
