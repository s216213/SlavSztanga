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

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/plans/import/preview", post(import_preview))
        .route("/plans/import", post(import_plans))
        .route("/journal/export", get(export_journal))
}

const MAX_FILE_BYTES: usize = 700_000;
const MAX_ROWS: usize = 500;
const MAX_PLANS: usize = 50;
const MAX_ITEMS_PER_PLAN: usize = 40;

#[derive(Deserialize)]
struct ImportBody {
    filename: String,
    /// Treść pliku zakodowana base64 (CSV albo XLSX).
    content_base64: String,
}

#[derive(Clone, Debug)]
struct ImportItem {
    exercise_id: Uuid,
    exercise_name: String,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    percent_basis: Option<String>,
    rest_seconds: i32,
    notes: String,
}

#[derive(Clone, Debug)]
struct ImportPlan {
    name: String,
    items: Vec<ImportItem>,
}

#[derive(Clone, Debug)]
struct RowError {
    row: usize,
    message: String,
}

/// Normalizacja do dopasowania nagłówków i nazw ćwiczeń: małe litery,
/// bez polskich znaków, pojedyncze spacje.
fn normalize(value: &str) -> String {
    let mut out = String::new();
    for ch in value.trim().to_lowercase().chars() {
        let mapped = match ch {
            'ą' => 'a',
            'ć' => 'c',
            'ę' => 'e',
            'ł' => 'l',
            'ń' => 'n',
            'ó' => 'o',
            'ś' => 's',
            'ź' | 'ż' => 'z',
            '_' | '-' => ' ',
            other => other,
        };
        if mapped.is_whitespace() {
            if !out.ends_with(' ') && !out.is_empty() {
                out.push(' ');
            }
        } else {
            out.push(mapped);
        }
    }
    out.trim().to_string()
}

fn basis_code(value: &str) -> Option<&'static str> {
    match normalize(value).as_str() {
        "rwanie" | "snatch" => Some("snatch"),
        "podrzut" | "clean and jerk" | "clean_and_jerk" => Some("clean_and_jerk"),
        "przysiad tylny" | "back squat" | "back_squat" => Some("back_squat"),
        "przysiad przedni" | "front squat" | "front_squat" => Some("front_squat"),
        "martwy ciag" | "deadlift" => Some("deadlift"),
        _ => None,
    }
}

fn basis_label(code: &str) -> &'static str {
    match code {
        "snatch" => "rwanie",
        "clean_and_jerk" => "podrzut",
        "back_squat" => "przysiad tylny",
        "front_squat" => "przysiad przedni",
        "deadlift" => "martwy ciąg",
        _ => "rekord",
    }
}

fn parse_number(raw: &str) -> Option<f64> {
    let cleaned = raw.trim().trim_end_matches('%').trim().replace(',', ".");
    if cleaned.is_empty() {
        return None;
    }
    cleaned.parse::<f64>().ok().filter(|v| v.is_finite())
}

fn parse_int(raw: &str) -> Option<i32> {
    let value = parse_number(raw)?;
    if (value - value.round()).abs() > f64::EPSILON {
        return None;
    }
    i32::try_from(value.round() as i64).ok()
}

/// Parsowanie CSV: separator wykrywany z nagłówka (`;`, tab albo `,`),
/// pola w cudzysłowie z ucieczką `""`, BOM i CRLF tolerowane.
fn parse_csv(text: &str) -> Result<Vec<Vec<String>>, AppError> {
    let text = text.strip_prefix('\u{feff}').unwrap_or(text);
    let header = text.lines().next().unwrap_or("");
    let delimiter = [';', '\t', ',']
        .into_iter()
        .max_by_key(|candidate| header.matches(*candidate).count())
        .unwrap_or(';');
    let mut rows: Vec<Vec<String>> = Vec::new();
    let mut row: Vec<String> = Vec::new();
    let mut field = String::new();
    let mut chars = text.chars().peekable();
    let mut in_quotes = false;
    while let Some(ch) = chars.next() {
        if in_quotes {
            if ch == '"' {
                if chars.peek() == Some(&'"') {
                    field.push('"');
                    chars.next();
                } else {
                    in_quotes = false;
                }
            } else {
                field.push(ch);
            }
        } else if ch == '"' && field.is_empty() {
            in_quotes = true;
        } else if ch == delimiter {
            row.push(std::mem::take(&mut field));
        } else if ch == '\n' || ch == '\r' {
            if ch == '\r' && chars.peek() == Some(&'\n') {
                chars.next();
            }
            row.push(std::mem::take(&mut field));
            rows.push(std::mem::take(&mut row));
        } else {
            field.push(ch);
        }
    }
    if in_quotes {
        return Err(AppError::validation(
            "Plik CSV ma niezamknięty cudzysłów — sprawdź wiersze z uwagami".into(),
        ));
    }
    if !field.is_empty() || !row.is_empty() {
        row.push(field);
        rows.push(row);
    }
    Ok(rows
        .into_iter()
        .filter(|row| row.iter().any(|cell| !cell.trim().is_empty()))
        .collect())
}

fn cell_text(cell: &calamine::Data) -> String {
    match cell {
        calamine::Data::Empty => String::new(),
        calamine::Data::String(value) => value.trim().to_string(),
        calamine::Data::Float(value) => {
            if (value - value.round()).abs() < f64::EPSILON {
                format!("{}", value.round() as i64)
            } else {
                format!("{value}")
            }
        }
        calamine::Data::Int(value) => value.to_string(),
        calamine::Data::Bool(value) => value.to_string(),
        calamine::Data::DateTime(value) => value.to_string(),
        calamine::Data::DateTimeIso(value) | calamine::Data::DurationIso(value) => {
            value.trim().to_string()
        }
        calamine::Data::Error(_) => String::new(),
    }
}

fn parse_xlsx(bytes: &[u8]) -> Result<Vec<Vec<String>>, AppError> {
    use calamine::{Reader, Xlsx};
    let cursor = std::io::Cursor::new(bytes.to_vec());
    let mut workbook: Xlsx<_> = calamine::open_workbook_from_rs(cursor).map_err(|_| {
        AppError::validation(
            "Nie udało się odczytać pliku XLSX — zapisz go w Excelu jako .xlsx albo CSV".into(),
        )
    })?;
    let sheet = workbook
        .sheet_names()
        .first()
        .cloned()
        .ok_or_else(|| AppError::validation("Plik XLSX nie ma żadnego arkusza".into()))?;
    let range = workbook.worksheet_range(&sheet).map_err(|_| {
        AppError::validation("Nie udało się odczytać pierwszego arkusza pliku XLSX".into())
    })?;
    Ok(range
        .rows()
        .map(|row| row.iter().map(cell_text).collect::<Vec<_>>())
        .filter(|row| row.iter().any(|cell| !cell.trim().is_empty()))
        .collect())
}

fn decode_file(body: &ImportBody) -> Result<Vec<Vec<String>>, AppError> {
    let bytes = base64::engine::general_purpose::STANDARD
        .decode(body.content_base64.trim())
        .map_err(|_| {
            AppError::validation(
                "Nie udało się odczytać pliku — spróbuj wybrać go jeszcze raz".into(),
            )
        })?;
    if bytes.is_empty() {
        return Err(AppError::validation("Plik jest pusty".into()));
    }
    if bytes.len() > MAX_FILE_BYTES {
        return Err(AppError::validation(
            "Plik jest za duży (maksymalnie 700 KB) — podziel import na mniejsze części".into(),
        ));
    }
    let name = body.filename.to_lowercase();
    if name.ends_with(".xlsx") {
        parse_xlsx(&bytes)
    } else if name.ends_with(".csv") || name.ends_with(".txt") {
        let text = String::from_utf8(bytes).map_err(|_| {
            AppError::validation("Plik CSV musi być zapisany w UTF-8 (w Excelu: CSV UTF-8)".into())
        })?;
        parse_csv(&text)
    } else {
        Err(AppError::validation(
            "Obsługiwane formaty to CSV i XLSX — wybierz plik .csv albo .xlsx".into(),
        ))
    }
}

/// Walidacja wierszy względem słownika ćwiczeń. Zwraca plany i błędy
/// per wiersz (numeracja jak w arkuszu: nagłówek = wiersz 1).
fn build_plans(
    rows: &[Vec<String>],
    exercises: &HashMap<String, (Uuid, String, Option<String>)>,
) -> (Vec<ImportPlan>, Vec<RowError>, usize) {
    let mut errors: Vec<RowError> = Vec::new();
    let Some(header) = rows.first() else {
        errors.push(RowError {
            row: 1,
            message: "Plik jest pusty — dodaj nagłówki i wiersze z ćwiczeniami".into(),
        });
        return (Vec::new(), errors, 0);
    };
    let column = |aliases: &[&str]| -> Option<usize> {
        header
            .iter()
            .position(|cell| aliases.contains(&normalize(cell).as_str()))
    };
    let plan_col = column(&["plan", "nazwa planu"]);
    let exercise_col = column(&["cwiczenie", "nazwa cwiczenia"]);
    let sets_col = column(&["serie", "serii", "liczba serii"]);
    let reps_col = column(&["powtorzenia", "powt", "powtorzen", "liczba powtorzen"]);
    let load_col = column(&["obciazenie", "kg", "wartosc", "ciezar"]);
    let type_col = column(&["typ", "jednostka", "rodzaj obciazenia"]);
    let basis_col = column(&["procent z", "baza", "baza procentu", "rekord"]);
    let rest_col = column(&["przerwa s", "przerwa", "przerwa sekundy", "odpoczynek s"]);
    let notes_col = column(&["uwagi", "notatka", "uwaga"]);
    let missing: Vec<&str> = [
        (plan_col, "plan"),
        (exercise_col, "ćwiczenie"),
        (sets_col, "serie"),
        (reps_col, "powtórzenia"),
        (load_col, "obciążenie"),
    ]
    .into_iter()
    .filter(|(col, _)| col.is_none())
    .map(|(_, label)| label)
    .collect();
    if !missing.is_empty() {
        errors.push(RowError {
            row: 1,
            message: format!(
                "Brakuje kolumn: {}. Nagłówki mają być: plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi",
                missing.join(", ")
            ),
        });
        return (Vec::new(), errors, 0);
    }
    let (plan_col, exercise_col, sets_col, reps_col, load_col) = (
        plan_col.unwrap(),
        exercise_col.unwrap(),
        sets_col.unwrap(),
        reps_col.unwrap(),
        load_col.unwrap(),
    );
    let cell = |row: &[String], col: Option<usize>| -> String {
        col.and_then(|index| row.get(index))
            .map(|value| value.trim().to_string())
            .unwrap_or_default()
    };
    let data_rows = &rows[1..];
    if data_rows.len() > MAX_ROWS {
        errors.push(RowError {
            row: 1,
            message: format!(
                "Za dużo wierszy ({}) — maksymalnie {MAX_ROWS}",
                data_rows.len()
            ),
        });
        return (Vec::new(), errors, data_rows.len());
    }
    let mut plans: Vec<ImportPlan> = Vec::new();
    for (offset, row) in data_rows.iter().enumerate() {
        let row_number = offset + 2;
        let mut fail = |message: String| {
            errors.push(RowError {
                row: row_number,
                message,
            });
        };
        let plan_name = cell(row, Some(plan_col));
        if plan_name.chars().count() < 2 || plan_name.chars().count() > 120 {
            fail("Nazwa planu ma mieć od 2 do 120 znaków".into());
            continue;
        }
        let exercise_name = cell(row, Some(exercise_col));
        let Some((exercise_id, canonical_name, record_lift)) =
            exercises.get(&normalize(&exercise_name))
        else {
            fail(format!(
                "Ćwiczenie „{exercise_name}” nie istnieje w słowniku — dodaj je najpierw w Słowniku ćwiczeń"
            ));
            continue;
        };
        let Some(sets) = parse_int(&cell(row, Some(sets_col))).filter(|v| (1..=50).contains(v))
        else {
            fail("Serie: liczba całkowita od 1 do 50".into());
            continue;
        };
        let Some(reps) = parse_int(&cell(row, Some(reps_col))).filter(|v| (1..=100).contains(v))
        else {
            fail("Powtórzenia: liczba całkowita od 1 do 100".into());
            continue;
        };
        let load_raw = cell(row, Some(load_col));
        let Some(load_value) = parse_number(&load_raw) else {
            fail("Obciążenie: wpisz liczbę, np. 60 albo 70%".into());
            continue;
        };
        let type_raw = normalize(&cell(row, type_col));
        let is_percent = load_raw.trim().ends_with('%')
            || matches!(type_raw.as_str(), "procent" | "%" | "percent" | "proc");
        if !type_raw.is_empty() && !is_percent && type_raw != "kg" {
            fail("Typ obciążenia: wpisz kg albo procent".into());
            continue;
        }
        let (load_type, percent_basis) = if is_percent {
            let basis_raw = cell(row, basis_col);
            let basis = if basis_raw.is_empty() {
                record_lift.clone()
            } else {
                match basis_code(&basis_raw) {
                    Some(code) => Some(code.to_string()),
                    None => {
                        fail(format!(
                            "Procent_z „{basis_raw}”: wpisz rwanie, podrzut, przysiad tylny, przysiad przedni albo martwy ciąg"
                        ));
                        continue;
                    }
                }
            };
            let Some(basis) = basis else {
                fail(format!(
                    "Ćwiczenie „{canonical_name}” nie ma przypisanego rekordu — uzupełnij kolumnę procent_z (np. rwanie)"
                ));
                continue;
            };
            let same = record_lift.as_deref() == Some(basis.as_str());
            if let Err(err) = validate::percent_load(load_value, same) {
                fail(err.public_message().to_string());
                continue;
            }
            ("percent".to_string(), Some(basis))
        } else {
            if load_value <= 0.0 || load_value > 500.0 {
                fail("Obciążenie w kg ma być większe od 0 i nie większe niż 500".into());
                continue;
            }
            ("kg".to_string(), None)
        };
        let rest_raw = cell(row, rest_col);
        let rest_seconds = if rest_raw.is_empty() {
            0
        } else {
            match parse_int(&rest_raw).filter(|v| (0..=3600).contains(v)) {
                Some(value) => value,
                None => {
                    fail("Przerwa_s: liczba całkowita od 0 do 3600".into());
                    continue;
                }
            }
        };
        let notes = cell(row, notes_col);
        if notes.chars().count() > 500 {
            fail("Uwagi mogą mieć do 500 znaków".into());
            continue;
        }
        let item = ImportItem {
            exercise_id: *exercise_id,
            exercise_name: canonical_name.clone(),
            sets,
            reps,
            load_type,
            load_value: crate::rules::round2(load_value),
            percent_basis,
            rest_seconds,
            notes,
        };
        match plans.iter_mut().find(|plan| plan.name == plan_name) {
            Some(plan) => plan.items.push(item),
            None => plans.push(ImportPlan {
                name: plan_name,
                items: vec![item],
            }),
        }
    }
    if plans.len() > MAX_PLANS {
        errors.push(RowError {
            row: 1,
            message: format!("Za dużo planów ({}) — maksymalnie {MAX_PLANS}", plans.len()),
        });
    }
    for plan in &plans {
        if plan.items.len() > MAX_ITEMS_PER_PLAN {
            errors.push(RowError {
                row: 1,
                message: format!(
                    "Plan „{}” ma {} ćwiczeń — maksymalnie {MAX_ITEMS_PER_PLAN}",
                    plan.name,
                    plan.items.len()
                ),
            });
        }
    }
    (plans, errors, data_rows.len())
}

async fn load_exercise_map(
    state: &AppState,
) -> Result<HashMap<String, (Uuid, String, Option<String>)>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<String>),
        "select id, name, record_lift from exercises where archived_at is null"
    )?;
    Ok(rows
        .into_iter()
        .map(|(id, name, lift)| (normalize(&name), (id, name, lift)))
        .collect())
}

fn preview_json(plans: &[ImportPlan], errors: &[RowError], total_rows: usize) -> serde_json::Value {
    serde_json::json!({
        "plans": plans.iter().map(|plan| serde_json::json!({
            "name": plan.name,
            "items": plan.items.iter().map(|item| serde_json::json!({
                "exercise_name": item.exercise_name,
                "sets": item.sets,
                "reps": item.reps,
                "load_type": item.load_type,
                "load_value": item.load_value,
                "percent_basis": item.percent_basis,
                "percent_basis_label": item.percent_basis.as_deref().map(basis_label),
                "rest_seconds": item.rest_seconds,
                "notes": item.notes,
            })).collect::<Vec<_>>(),
        })).collect::<Vec<_>>(),
        "errors": errors.iter().map(|error| serde_json::json!({
            "row": error.row,
            "message": error.message,
        })).collect::<Vec<_>>(),
        "total_rows": total_rows,
        "valid_rows": plans.iter().map(|plan| plan.items.len()).sum::<usize>(),
    })
}

async fn parse_and_validate(
    state: &AppState,
    body: &ImportBody,
) -> Result<(Vec<ImportPlan>, Vec<RowError>, usize), AppError> {
    let rows = decode_file(body)?;
    let exercises = load_exercise_map(state).await?;
    Ok(build_plans(&rows, &exercises))
}

async fn import_preview(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ImportBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (plans, errors, total_rows) = parse_and_validate(&state, &body).await?;
    Ok(Json(preview_json(&plans, &errors, total_rows)))
}

async fn import_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ImportBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (plans, errors, total_rows) = parse_and_validate(&state, &body).await?;
    if !errors.is_empty() {
        let first = errors
            .iter()
            .take(5)
            .map(|error| format!("Wiersz {}: {}", error.row, error.message))
            .collect::<Vec<_>>()
            .join(" ");
        return Err(AppError::validation(format!(
            "Import wstrzymany — popraw {} błędów. {first}",
            errors.len()
        )));
    }
    if plans.is_empty() {
        return Err(AppError::validation(
            "Plik nie zawiera żadnego planu do zaimportowania".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    let mut created: Vec<serde_json::Value> = Vec::new();
    for plan in &plans {
        let plan_id: Uuid = dbq!(
            scalar_one,
            tx tx,
            "insert into plans (coach_id, name, kind, notes) values ($1, $2, 'day', '') returning id",
            actor.id,
            &plan.name
        )?;
        for (index, item) in plan.items.iter().enumerate() {
            dbq!(
                execute,
                tx tx,
                r#"insert into plan_items
                   (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value,
                    percent_basis, rest_seconds, notes, percent_exercise_id, tempo, complex_key, set_loads)
                   values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, null, '', '', '')"#,
                plan_id,
                item.exercise_id,
                i32::try_from(index).unwrap_or(0),
                item.sets,
                item.reps,
                &item.load_type,
                item.load_value,
                item.percent_basis.as_deref(),
                item.rest_seconds,
                &item.notes
            )?;
        }
        created.push(serde_json::json!({
            "id": plan_id,
            "name": plan.name,
            "item_count": plan.items.len(),
        }));
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "import_plans",
        "plan",
        None,
        serde_json::json!({
            "filename": body.filename,
            "plans": created.len(),
            "rows": total_rows,
        }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({
        "ok": true,
        "created": created,
        "imported_plans": created.len(),
        "imported_rows": total_rows,
    })))
}

#[derive(Deserialize)]
struct ExportQuery {
    athlete_id: Option<Uuid>,
    from: Option<String>,
    to: Option<String>,
}

fn csv_field(value: &str) -> String {
    if value.contains([';', '"', '\n', '\r']) {
        format!("\"{}\"", value.replace('"', "\"\""))
    } else {
        value.to_string()
    }
}

fn csv_number(value: f64) -> String {
    if (value - value.round()).abs() < f64::EPSILON {
        format!("{}", value.round() as i64)
    } else {
        format!("{value:.2}").replace('.', ",")
    }
}

/// Eksport dziennika zawodnika do CSV (separator `;`, BOM dla Excela).
/// Trener eksportuje swoich zawodników, zawodnik — własny dziennik.
async fn export_journal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ExportQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = if let Some(preview) = actor.preview_as {
        preview
    } else if let Some(id) = query.athlete_id {
        id
    } else if actor.has_athlete_profile || !actor.is_staff() {
        actor.id
    } else {
        return Err(AppError::validation(
            "Wskaż zawodnika, którego dziennik chcesz wyeksportować".into(),
        ));
    };
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let from = match &query.from {
        Some(raw) if !raw.trim().is_empty() => validate::date(raw)?,
        _ => NaiveDate::from_ymd_opt(2000, 1, 1).expect("2000-01-01"),
    };
    let to = match &query.to {
        Some(raw) if !raw.trim().is_empty() => validate::date(raw)?,
        _ => crate::rules::warsaw_now().date_naive(),
    };
    if from > to {
        return Err(AppError::validation(
            "Data początkowa nie może być późniejsza niż końcowa".into(),
        ));
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            NaiveDate,
            String,
            i32,
            i32,
            f64,
            Option<f64>,
            bool,
            bool,
            Option<i16>,
            String,
            String,
        ),
        r#"select l.session_date, e.name, s.set_index, s.reps, s.weight_kg, s.rpe,
                  s.skipped, s.success, l.wellbeing, l.notes, s.notes
           from workout_logs l
           join log_sets s on s.log_id = l.id
           join exercises e on e.id = s.exercise_id
           where l.athlete_id = $1 and l.session_date >= $2 and l.session_date <= $3
           order by l.session_date, s.set_index
           limit 5000"#,
        athlete_id,
        from,
        to
    )?;
    let mut csv = String::from(
        "\u{feff}data;zawodnik;ćwiczenie;seria;powtórzenia;ciężar_kg;rpe;pominięta;udana;samopoczucie;uwagi_wpisu;uwagi_serii\n",
    );
    for (
        date,
        exercise,
        set_index,
        reps,
        weight,
        rpe,
        skipped,
        success,
        wellbeing,
        log_notes,
        set_notes,
    ) in &rows
    {
        let fields = [
            date.to_string(),
            athlete.display_name.clone(),
            exercise.clone(),
            (set_index + 1).to_string(),
            reps.to_string(),
            csv_number(*weight),
            rpe.map(csv_number).unwrap_or_default(),
            if *skipped { "tak".into() } else { "nie".into() },
            if *success { "tak".into() } else { "nie".into() },
            wellbeing.map(|value| value.to_string()).unwrap_or_default(),
            log_notes.clone(),
            set_notes.clone(),
        ];
        csv.push_str(
            &fields
                .iter()
                .map(|field| csv_field(field))
                .collect::<Vec<_>>()
                .join(";"),
        );
        csv.push('\n');
    }
    crate::access::audit(
        &state,
        actor.id,
        "export_journal",
        "athlete",
        Some(athlete_id),
        serde_json::json!({"from": from.to_string(), "to": to.to_string(), "rows": rows.len()}),
    )
    .await?;
    Ok(Json(serde_json::json!({
        "filename": format!("dziennik-{}-{}-{}.csv", normalize(&athlete.display_name).replace(' ', "-"), from, to),
        "rows": rows.len(),
        "csv": csv,
    })))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn exercises() -> HashMap<String, (Uuid, String, Option<String>)> {
        [
            ("Rwanie", Some("snatch")),
            ("Zarzut + podrzut", Some("clean_and_jerk")),
            ("Ciągi rwaniowe", None),
            ("Przysiad tylny", Some("back_squat")),
        ]
        .into_iter()
        .map(|(name, lift)| {
            (
                normalize(name),
                (Uuid::new_v4(), name.to_string(), lift.map(str::to_string)),
            )
        })
        .collect()
    }

    #[test]
    fn csv_import_groups_plans_and_percent_basis() {
        let text = "plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi\n\
            Poniedziałek;Rwanie;5;2;70;procent;;120;technika\n\
            Poniedziałek;Ciągi rwaniowe;4;3;150%;procent;rwanie;180;\n\
            Środa;przysiad tylny;5;5;100,5;kg;;180;\"ciężko; ale dobrze\"\n";
        let rows = parse_csv(text).unwrap();
        let (plans, errors, total) = build_plans(&rows, &exercises());
        assert!(errors.is_empty(), "{errors:?}");
        assert_eq!(total, 3);
        assert_eq!(plans.len(), 2);
        assert_eq!(plans[0].items.len(), 2);
        assert_eq!(plans[0].items[0].percent_basis.as_deref(), Some("snatch"));
        assert_eq!(plans[0].items[1].load_value, 150.0);
        assert_eq!(plans[1].items[0].load_value, 100.5);
        assert_eq!(plans[1].items[0].notes, "ciężko; ale dobrze");
    }

    #[test]
    fn csv_import_reports_polish_row_errors() {
        let text = "plan,ćwiczenie,serie,powtórzenia,obciążenie,typ,procent_z\n\
            Plan A,Nie ma takiego,5,2,70,procent,\n\
            Plan A,Rwanie,0,2,70,procent,\n\
            Plan A,Ciągi rwaniowe,4,3,150,procent,\n\
            Plan A,Rwanie,5,2,150,procent,\n";
        let rows = parse_csv(text).unwrap();
        let (plans, errors, _) = build_plans(&rows, &exercises());
        assert!(plans.is_empty());
        assert_eq!(errors.len(), 4);
        assert_eq!(errors[0].row, 2);
        assert!(errors[0].message.contains("nie istnieje w słowniku"));
        assert!(errors[1].message.contains("Serie"));
        assert!(errors[2].message.contains("procent_z"));
        assert!(errors[3].message.contains("30 do 110"));
    }

    #[test]
    fn csv_import_requires_headers() {
        let rows = parse_csv("a;b;c\n1;2;3\n").unwrap();
        let (_, errors, _) = build_plans(&rows, &exercises());
        assert_eq!(errors.len(), 1);
        assert!(errors[0].message.contains("Brakuje kolumn"));
    }

    #[test]
    fn xlsx_import_reads_first_sheet() {
        // Minimalny arkusz XLSX (nagłówki + 1 wiersz) zakodowany base64.
        let bytes = base64::engine::general_purpose::STANDARD
            .decode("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")
            .unwrap();
        let rows = parse_xlsx(&bytes).unwrap();
        let (plans, errors, total) = build_plans(&rows, &exercises());
        assert!(errors.is_empty(), "{errors:?}");
        assert_eq!(total, 1);
        assert_eq!(plans[0].name, "Poniedziałek");
        assert_eq!(plans[0].items[0].exercise_name, "Rwanie");
        assert_eq!(plans[0].items[0].load_value, 70.0);
    }

    #[test]
    fn journal_csv_escapes_fields() {
        assert_eq!(csv_field("zwykły"), "zwykły");
        assert_eq!(csv_field("a;b"), "\"a;b\"");
        assert_eq!(csv_field("a\"b"), "\"a\"\"b\"");
        assert_eq!(csv_number(100.5), "100,50");
        assert_eq!(csv_number(100.0), "100");
    }
}
