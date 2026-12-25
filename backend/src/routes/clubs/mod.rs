//! Panel klubu (1.3.0): kluby, trenerzy, grupy i zawodnicy pod jednym
//! klubem, role klubowe (admin klubu / trener / zawodnik) i uprawnienia.
//!
//! Zasady:
//! - superadmin widzi i zarządza wszystkim,
//! - admin klubu widzi cały swój klub i zarządza nim (trenerzy, grupy,
//!   zawodnicy, role klubowe, dane klubu),
//! - trener widzi tylko swoich zawodników i swoje grupy (zakres
//!   egzekwują też pozostałe endpointy przez `coach_id` i `can_see_athlete`),
//! - zawodnik nie ma dostępu do panelu klubu.

use crate::accounts::{self, AthleteSetup, NewAccount};
use crate::auth::{self, Actor};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::{AppState, UserDto};
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, State},
    routing::{get, patch, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

mod club_crud;
mod members;

use self::club_crud::*;
use self::members::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/clubs", get(list_clubs).post(create_club))
        .route("/clubs/{id}", get(club_detail).patch(patch_club))
        .route("/clubs/{id}/coaches", post(create_coach))
        .route("/clubs/{id}/athletes", post(create_club_athlete))
        .route("/clubs/{id}/members", post(add_member))
        .route(
            "/clubs/{id}/members/{user_id}",
            patch(patch_member).delete(remove_member),
        )
}
