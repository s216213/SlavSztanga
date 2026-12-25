//! Etap B: program miesięczny/wielomiesięczny.
//! - CRUD programów z blokami (akumulacja/intensyfikacja/deload/start)
//!   i tygodniami (cel + progresja %/kg/serie/powt./deload/sprawdzian).
//! - Generowanie przypisań: kopie planów z szablonu tygodnia z progresją
//!   tygodnia, powiązane program/blok/tydzień, miejsce/typ/godzina z sesji
//!   szablonu (Etap A). Anty-duplikat per zawodnik+tydzień programu.
//! - Operacje zbiorcze: przesuń tydzień, anuluj przyszły blok, zmień
//!   miejsce typu sesji, publikuj etapami (blok po bloku).
//! - Widoczność zawodnika: +14 dni albo cały opublikowany blok
//!   (egzekwowana też w /schedule i /sessions).
//! - Realizacja dla trenera: wykonane/pominięte/dodatkowe per tydzień.
//! - Karta programu zawodnika: blok/tydzień/odliczanie do sprawdzianu.

use crate::access::{require_athlete, require_staff};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify;
use crate::programs::{self, WeekProgression};
use crate::rules;
use crate::sessions;
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use chrono::{Datelike, Duration, NaiveDate, Weekday};
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

mod create;
mod crud;
mod generate;
mod ops;

use self::create::*;
use self::crud::*;
use self::generate::*;
use self::ops::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/programs", get(list_programs).post(create_program))
        .route(
            "/programs/{id}",
            get(get_program)
                .patch(patch_program)
                .delete(archive_program),
        )
        .route("/programs/{id}/generate", post(generate_program))
        .route("/programs/{id}/publish", post(publish_program))
        .route("/programs/{id}/shift-week", post(shift_week))
        .route("/programs/{id}/cancel-block", post(cancel_block))
        .route("/programs/{id}/change-location", post(change_location))
        .route("/programs/{id}/realization", get(realization))
        .route("/programs/me/current", get(my_current_program))
}
