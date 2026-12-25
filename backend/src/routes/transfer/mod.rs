//! Import planów z CSV/XLSX (podgląd + zapis) i eksport dziennika do CSV.
//!
//! Format importu (pierwszy wiersz = nagłówki, nazwy polskie):
//! `plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi`
//! - `typ`: `kg` albo `procent` (można też dopisać `%` do obciążenia),
//! - `procent_z`: rwanie / podrzut / przysiad tylny / przysiad przedni /
//!   martwy ciąg (puste = rekord przypisany do ćwiczenia),
//! - ćwiczenie musi istnieć w słowniku (dopasowanie po nazwie, bez
//!   rozróżniania wielkości liter i polskich znaków).
//!
//! Plik jest parsowany i walidowany na serwerze; podgląd niczego nie
//! zapisuje, a import jest transakcyjny (wszystko albo nic).

use crate::access::{require_athlete, require_staff};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Query, State},
    routing::{get, post},
};
use base64::Engine;
use chrono::NaiveDate;
use serde::Deserialize;
use std::collections::HashMap;
use uuid::Uuid;

mod import_export;
mod import_parse;

use self::import_export::*;
use self::import_parse::*;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/plans/import/preview", post(import_preview))
        .route("/plans/import", post(import_plans))
        .route("/journal/export", get(export_journal))
}
