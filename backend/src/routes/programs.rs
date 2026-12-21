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

#[derive(Deserialize)]
struct BlockIn {
    kind: String,
    #[serde(default)]
    name: Option<String>,
    start_week: i32,
    end_week: i32,
    #[serde(default)]
    goal: Option<String>,
}

#[derive(Deserialize)]
struct WeekIn {
    week_no: i32,
    #[serde(default)]
    goal: Option<String>,
    #[serde(default)]
    percent_delta: Option<f64>,
    #[serde(default)]
    kg_delta: Option<f64>,
    #[serde(default)]
    sets_delta: Option<i32>,
    #[serde(default)]
    reps_delta: Option<i32>,
    #[serde(default)]
    deload_factor: Option<f64>,
    #[serde(default)]
    is_test: Option<bool>,
}

#[derive(Deserialize)]
struct ProgramBody {
    name: String,
    weeks: i32,
    start_date: String,
    #[serde(default)]
    athlete_id: Option<Uuid>,
    #[serde(default)]
    group_id: Option<Uuid>,
    #[serde(default)]
    template_id: Option<Uuid>,
    #[serde(default)]
    visibility: Option<String>,
    #[serde(default)]
    notes: Option<String>,
    #[serde(default)]
    blocks: Vec<BlockIn>,
    #[serde(default)]
    week_rows: Vec<WeekIn>,
}

#[derive(Deserialize)]
struct PatchProgramBody {
    #[serde(default)]
    name: Option<String>,
    #[serde(default)]
    visibility: Option<String>,
    #[serde(default)]
    notes: Option<String>,
    #[serde(default)]
    status: Option<String>,
}

fn validate_program_body(body: &ProgramBody) -> Result<(NaiveDate, String), AppError> {
    if !(1..=52).contains(&body.weeks) {
        return Err(AppError::validation("Program ma od 1 do 52 tygodni".into()));
    }
    let start = validate::date(&body.start_date)?;
    if start.weekday() != Weekday::Mon {
        return Err(AppError::validation(
            "Program musi zaczynać się w poniedziałek".into(),
        ));
    }
    let visibility = body.visibility.as_deref().unwrap_or("14_days");
    if visibility != "14_days" && visibility != "block" {
        return Err(AppError::validation(
            "Widoczność programu: 14_days albo block".into(),
        ));
    }
    if body.athlete_id.is_none() && body.group_id.is_none() {
        return Err(AppError::validation(
            "Program wymaga zawodnika albo grupy".into(),
        ));
    }
    for block in &body.blocks {
        if !programs::BLOCK_KINDS.contains(&block.kind.as_str()) {
            return Err(AppError::validation(
                "Rodzaj bloku: akumulacja, intensyfikacja, deload albo start".into(),
            ));
        }
        if block.start_week < 1 || block.end_week < block.start_week || block.end_week > body.weeks
        {
            return Err(AppError::validation(
                "Blok programu musi mieścić się w tygodniach programu".into(),
            ));
        }
    }
    for week in &body.week_rows {
        if week.week_no < 1 || week.week_no > body.weeks {
            return Err(AppError::validation(
                "Tydzień programu poza zakresem programu".into(),
            ));
        }
        WeekProgression {
            percent_delta: week.percent_delta.unwrap_or(0.0),
            kg_delta: week.kg_delta.unwrap_or(0.0),
            sets_delta: week.sets_delta.unwrap_or(0),
            reps_delta: week.reps_delta.unwrap_or(0),
            deload_factor: week.deload_factor,
            is_test: week.is_test.unwrap_or(false),
        }
        .validate()?;
    }
    Ok((start, visibility.to_string()))
}

/// Domyślny układ bloków, gdy kreator ich nie poda: akumulacja →
/// intensyfikacja → deload → start (proporcje zależne od długości).
fn default_blocks(weeks: i32) -> Vec<BlockIn> {
    if weeks <= 2 {
        return vec![BlockIn {
            kind: "accumulation".into(),
            name: None,
            start_week: 1,
            end_week: weeks,
            goal: None,
        }];
    }
    let deload_week = weeks - 1;
    let intens_start = (weeks / 2).max(2);
    vec![
        BlockIn {
            kind: "accumulation".into(),
            name: None,
            start_week: 1,
            end_week: intens_start - 1,
            goal: None,
        },
        BlockIn {
            kind: "intensification".into(),
            name: None,
            start_week: intens_start,
            end_week: deload_week - 1,
            goal: None,
        },
        BlockIn {
            kind: "deload".into(),
            name: None,
            start_week: deload_week,
            end_week: deload_week,
            goal: None,
        },
        BlockIn {
            kind: "competition".into(),
            name: None,
            start_week: weeks,
            end_week: weeks,
            goal: None,
        },
    ]
    .into_iter()
    .filter(|block| block.end_week >= block.start_week)
    .collect()
}

async fn own_program(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<
    (
        Uuid,
        String,
        i32,
        NaiveDate,
        String,
        String,
        Option<Uuid>,
        Option<Uuid>,
        Option<Uuid>,
    ),
    AppError,
> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (
            Uuid,
            String,
            i32,
            NaiveDate,
            String,
            String,
            Option<Uuid>,
            Option<Uuid>,
            Option<Uuid>
        ),
        r#"select coach_id, name, weeks, start_date, status, visibility,
                  athlete_id, group_id, template_id
           from programs where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.can_manage_coach(row.0) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

async fn create_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ProgramBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa programu")?;
    let (start, visibility) = validate_program_body(&body)?;
    if let Some(athlete_id) = body.athlete_id {
        require_athlete(&state, &actor, athlete_id).await?;
    }
    if let Some(group_id) = body.group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from groups where id = $1",
            group_id
        )?;
        match owner {
            Some(owner) if actor.can_manage_coach(owner) => {}
            _ => return Err(AppError::NotFound),
        }
    }
    if let Some(template_id) = body.template_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from week_templates where id = $1",
            template_id
        )?;
        match owner {
            Some(owner) if actor.can_manage_coach(owner) => {}
            _ => return Err(AppError::NotFound),
        }
    }
    let blocks = if body.blocks.is_empty() {
        default_blocks(body.weeks)
    } else {
        body.blocks
    };
    let notes = validate::notes(body.notes.as_deref().unwrap_or(""))?;
    let mut tx = state.pool.begin().await?;
    let program_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into programs
           (coach_id, athlete_id, group_id, name, weeks, start_date,
            visibility, template_id, notes, created_by)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
           returning id"#,
        actor.id,
        body.athlete_id,
        body.group_id,
        &name,
        body.weeks,
        start,
        &visibility,
        body.template_id,
        &notes,
        actor.id
    )?;
    let mut block_ids: Vec<(i32, i32, Uuid)> = Vec::new();
    for (index, block) in blocks.iter().enumerate() {
        let block_name = block
            .name
            .as_deref()
            .map(str::trim)
            .filter(|value| !value.is_empty())
            .map(str::to_string)
            .unwrap_or_else(|| programs::block_label(&block.kind).to_string());
        let goal = validate::notes(block.goal.as_deref().unwrap_or(""))?;
        let block_id: Uuid = dbq!(
            scalar_one,
            tx tx,
            r#"insert into program_blocks
               (program_id, kind, name, start_week, end_week, goal, sort_order)
               values ($1, $2, $3, $4, $5, $6, $7) returning id"#,
            program_id,
            &block.kind,
            &block_name,
            block.start_week,
            block.end_week,
            &goal,
            i32::try_from(index).unwrap_or(0)
        )?;
        block_ids.push((block.start_week, block.end_week, block_id));
    }
    // Tygodnie: podane przez kreator albo domyślne (progresja % rośnie
    // w akumulacji/intensyfikacji, deload 0,7, ostatni tydzień sprawdzian).
    let provided: std::collections::HashMap<i32, &WeekIn> = body
        .week_rows
        .iter()
        .map(|week| (week.week_no, week))
        .collect();
    for week_no in 1..=body.weeks {
        let block_id = block_ids
            .iter()
            .find(|(from, to, _)| week_no >= *from && week_no <= *to)
            .map(|(_, _, id)| *id);
        let (goal, progression) = match provided.get(&week_no) {
            Some(week) => (
                validate::notes(week.goal.as_deref().unwrap_or(""))?,
                WeekProgression {
                    percent_delta: week.percent_delta.unwrap_or(0.0),
                    kg_delta: week.kg_delta.unwrap_or(0.0),
                    sets_delta: week.sets_delta.unwrap_or(0),
                    reps_delta: week.reps_delta.unwrap_or(0),
                    deload_factor: week.deload_factor,
                    is_test: week.is_test.unwrap_or(false),
                },
            ),
            None => {
                let kind = blocks
                    .iter()
                    .find(|block| week_no >= block.start_week && week_no <= block.end_week)
                    .map(|block| block.kind.as_str())
                    .unwrap_or("accumulation");
                let progression = match kind {
                    "deload" => WeekProgression {
                        deload_factor: Some(0.7),
                        sets_delta: -1,
                        ..Default::default()
                    },
                    "competition" => WeekProgression {
                        percent_delta: 5.0,
                        is_test: true,
                        ..Default::default()
                    },
                    _ => WeekProgression {
                        // +2,5 pkt proc. co tydzień względem tygodnia 1.
                        percent_delta: f64::from(week_no - 1) * 2.5,
                        ..Default::default()
                    },
                };
                (String::new(), progression)
            }
        };
        dbq!(
            execute,
            tx tx,
            r#"insert into program_weeks
               (program_id, block_id, week_no, goal, percent_delta, kg_delta,
                sets_delta, reps_delta, deload_factor, is_test)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)"#,
            program_id,
            block_id,
            week_no,
            &goal,
            progression.percent_delta,
            progression.kg_delta,
            progression.sets_delta,
            progression.reps_delta,
            progression.deload_factor,
            progression.is_test
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "program",
        Some(program_id),
        json!({"name": name, "weeks": body.weeks, "start_date": start}),
    )
    .await?;
    tx.commit().await?;
    load_program(&state, program_id).await.map(Json)
}

async fn load_program(state: &AppState, id: Uuid) -> Result<serde_json::Value, AppError> {
    let head = dbq!(
        fetch_optional,
        pool & state.pool,
        (
            Uuid,
            Option<Uuid>,
            Option<Uuid>,
            String,
            i32,
            NaiveDate,
            String,
            String,
            Option<Uuid>,
            String
        ),
        r#"select coach_id, athlete_id, group_id, name, weeks, start_date,
                  status, visibility, template_id, notes
           from programs where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let (
        coach_id,
        athlete_id,
        group_id,
        name,
        weeks,
        start_date,
        status,
        visibility,
        template_id,
        notes,
    ) = head;
    let athlete_name: Option<String> = match athlete_id {
        Some(athlete_id) => dbq!(
            scalar_opt,
            pool & state.pool,
            "select display_name from users where id = $1",
            athlete_id
        )?,
        None => None,
    };
    let blocks = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, i32, i32, String, String),
        r#"select id, kind, name, start_week, end_week, goal, status
           from program_blocks where program_id = $1 order by sort_order"#,
        id
    )?;
    let week_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            i32,
            Option<Uuid>,
            String,
            f64,
            f64,
            i32,
            i32,
            Option<f64>,
            bool
        ),
        r#"select week_no, block_id, goal, percent_delta, kg_delta,
                  sets_delta, reps_delta, deload_factor, is_test
           from program_weeks where program_id = $1 order by week_no"#,
        id
    )?;
    // Podgląd obciążenia: suma serii×powt. planów przypisań per tydzień.
    let load = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, i64, i64),
        r#"select pa.program_week_no, count(distinct pa.id),
                  coalesce(sum(pi.sets * pi.reps), 0)
           from plan_assignments pa
           left join plan_items pi on pi.plan_id = pa.plan_id
           where pa.program_id = $1 and pa.archived_at is null
             and pa.program_week_no is not null
           group by pa.program_week_no"#,
        id
    )?;
    Ok(json!({
        "id": id,
        "coach_id": coach_id,
        "athlete_id": athlete_id,
        "athlete_name": athlete_name,
        "group_id": group_id,
        "name": name,
        "weeks": weeks,
        "start_date": start_date,
        "end_date": start_date + Duration::days(i64::from(weeks) * 7 - 1),
        "status": status,
        "visibility": visibility,
        "template_id": template_id,
        "notes": notes,
        "blocks": blocks.into_iter().map(|(block_id, kind, block_name, start_week, end_week, goal, block_status)| json!({
            "id": block_id,
            "kind": kind,
            "kind_label": programs::block_label(&kind),
            "name": block_name,
            "start_week": start_week,
            "end_week": end_week,
            "goal": goal,
            "status": block_status,
            "start_date": start_date + Duration::days(i64::from(start_week - 1) * 7),
            "end_date": start_date + Duration::days(i64::from(end_week) * 7 - 1),
        })).collect::<Vec<_>>(),
        "week_rows": week_rows.into_iter().map(|(week_no, block_id, goal, percent_delta, kg_delta, sets_delta, reps_delta, deload_factor, is_test)| {
            let (sessions, volume) = load.iter()
                .find(|(no, _, _)| *no == week_no)
                .map(|(_, sessions, volume)| (*sessions, *volume))
                .unwrap_or((0, 0));
            json!({
                "week_no": week_no,
                "block_id": block_id,
                "goal": goal,
                "percent_delta": percent_delta,
                "kg_delta": kg_delta,
                "sets_delta": sets_delta,
                "reps_delta": reps_delta,
                "deload_factor": deload_factor,
                "is_test": is_test,
                "week_start": start_date + Duration::days(i64::from(week_no - 1) * 7),
                "planned_sessions": sessions,
                "planned_volume_reps": volume,
            })
        }).collect::<Vec<_>>(),
    }))
}

async fn list_programs(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let ids: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select id from programs
           where ($1::bool or coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = coach_id)) and status != 'archived'
           order by start_date desc limit 100"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut out = Vec::new();
    for id in ids {
        out.push(load_program(&state, id).await?);
    }
    Ok(Json(json!({"programs": out})))
}

async fn get_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    load_program(&state, id).await.map(Json)
}

async fn patch_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchProgramBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    if let Some(visibility) = &body.visibility {
        if visibility != "14_days" && visibility != "block" {
            return Err(AppError::validation(
                "Widoczność programu: 14_days albo block".into(),
            ));
        }
    }
    if let Some(status) = &body.status {
        if !matches!(status.as_str(), "draft" | "published" | "archived") {
            return Err(AppError::validation(
                "Status programu: draft, published albo archived".into(),
            ));
        }
    }
    let name = match &body.name {
        Some(value) => Some(validate::trimmed(value, 2, 120, "Nazwa programu")?),
        None => None,
    };
    let notes = match &body.notes {
        Some(value) => Some(validate::notes(value)?),
        None => None,
    };
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update programs set
             name = coalesce($2, name),
             visibility = coalesce($3, visibility),
             notes = coalesce($4, notes),
             status = coalesce($5, status),
             updated_at = now()
           where id = $1"#,
        id,
        &name,
        &body.visibility,
        &notes,
        &body.status
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "program",
        Some(id),
        json!({"visibility": body.visibility, "status": body.status}),
    )
    .await?;
    tx.commit().await?;
    load_program(&state, id).await.map(Json)
}

async fn archive_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update programs set status = 'archived', updated_at = now() where id = $1",
        id
    )?;
    crate::access::audit_tx(&mut tx, actor.id, "archive", "program", Some(id), json!({})).await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
struct GenerateBody {
    /// Szablon tygodnia bazowego; brak = szablon zapisany w programie.
    #[serde(default)]
    template_id: Option<Uuid>,
    /// Publikacja od razu po wygenerowaniu (program + wszystkie bloki).
    #[serde(default)]
    publish: Option<bool>,
}

/// Generowanie przypisań programu z szablonu tygodnia: dla każdego tygodnia
/// kopie planów z progresją tygodnia. Anty-duplikat: tydzień programu już
/// wygenerowany dla zawodnika jest pomijany (raport w odpowiedzi).
async fn generate_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<GenerateBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name, weeks, start_date, _status, _visibility, athlete_id, group_id, saved_template) =
        own_program(&state, &actor, id).await?;
    let template_id = body
        .template_id
        .or(saved_template)
        .ok_or_else(|| AppError::validation("Wskaż szablon tygodnia bazowego programu".into()))?;
    let template_owner: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select coach_id from week_templates where id = $1",
        template_id
    )?;
    match template_owner {
        Some(owner) if actor.can_manage_coach(owner) => {}
        _ => return Err(AppError::NotFound),
    }
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, Option<String>),
        r#"select weekday, plan_id, location_type, location_name, session_type, starts_at_time
           from week_template_days where template_id = $1 order by weekday, sort_order"#,
        template_id
    )?;
    if days.is_empty() {
        return Err(AppError::validation("Szablon nie ma żadnego dnia".into()));
    }
    // Plany bazowe muszą należeć do trenera i nie być w archiwum.
    let mut base_plans: Vec<(i32, Uuid, String, sessions::SessionMeta)> = Vec::new();
    for (weekday, plan_id, location_type, location_name, session_type, starts_at_time) in days {
        let plan = dbq!(
            fetch_optional,
            pool & state.pool,
            (Uuid, String, Option<chrono::DateTime<chrono::Utc>>),
            "select coach_id, name, archived_at from plans where id = $1",
            plan_id
        )?
        .ok_or(AppError::NotFound)?;
        if !actor.can_manage_coach(plan.0) {
            return Err(AppError::NotFound);
        }
        if plan.2.is_some() {
            return Err(AppError::validation(format!(
                "Plan „{}” z szablonu jest w archiwum",
                plan.1
            )));
        }
        base_plans.push((
            weekday,
            plan_id,
            plan.1,
            sessions::SessionMeta {
                location_type,
                location_name,
                session_type,
                starts_at_time,
            },
        ));
    }
    // Zawodnicy programu: jeden albo członkowie grupy.
    let mut athletes: Vec<Uuid> = Vec::new();
    if let Some(athlete_id) = athlete_id {
        athletes.push(athlete_id);
    }
    if let Some(group_id) = group_id {
        let members: Vec<Uuid> = dbq!(
            scalar_all,
            pool & state.pool,
            "select user_id from athletes where group_id = $1",
            group_id
        )?;
        athletes.extend(members);
    }
    athletes.sort();
    athletes.dedup();
    if athletes.is_empty() {
        return Err(AppError::validation(
            "Program nie ma zawodników (pusta grupa?)".into(),
        ));
    }
    let week_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Option<Uuid>, f64, f64, i32, i32, Option<f64>, bool),
        r#"select week_no, block_id, percent_delta, kg_delta, sets_delta,
                  reps_delta, deload_factor, is_test
           from program_weeks where program_id = $1 order by week_no"#,
        id
    )?;
    let publish = body.publish.unwrap_or(false);
    let mut tx = state.pool.begin().await?;
    let mut created = 0_i64;
    let mut skipped_weeks = 0_i64;
    let mut notified: Vec<Uuid> = Vec::new();
    for athlete_id in &athletes {
        for (
            week_no,
            block_id,
            percent_delta,
            kg_delta,
            sets_delta,
            reps_delta,
            deload_factor,
            is_test,
        ) in &week_rows
        {
            if *week_no > weeks {
                continue;
            }
            let existing: Option<Uuid> = dbq!(
                scalar_opt,
                tx tx,
                r#"select id from plan_assignments
                   where program_id = $1 and athlete_id = $2 and program_week_no = $3
                     and archived_at is null limit 1"#,
                id,
                athlete_id,
                week_no
            )?;
            if existing.is_some() {
                skipped_weeks += 1;
                continue;
            }
            let progression = WeekProgression {
                percent_delta: *percent_delta,
                kg_delta: *kg_delta,
                sets_delta: *sets_delta,
                reps_delta: *reps_delta,
                deload_factor: *deload_factor,
                is_test: *is_test,
            };
            let week_start = start_date + Duration::days(i64::from(week_no - 1) * 7);
            for (weekday, base_plan_id, base_name, meta) in &base_plans {
                let date = week_start + Duration::days(i64::from(weekday - 1));
                let suffix = if *is_test {
                    " · sprawdzian".to_string()
                } else {
                    format!(" · tydzień {week_no}")
                };
                let plan_id: Uuid = dbq!(
                    scalar_one,
                    tx tx,
                    r#"insert into plans (coach_id, name, kind, notes)
                       select coach_id, $2, 'day', notes from plans where id = $1
                       returning id"#,
                    base_plan_id,
                    &format!("{base_name}{suffix} · {}", date.format("%Y-%m-%d"))
                )?;
                // Kopie pozycji z progresją tygodnia (serie/powt./obciążenie).
                let items = dbq!(
                    fetch_all,
                    tx tx,
                    (
                        Uuid,
                        i32,
                        i32,
                        i32,
                        String,
                        f64,
                        Option<String>,
                        i32,
                        String,
                        Option<Uuid>,
                        String,
                        String,
                        String,
                        String
                    ),
                    r#"select exercise_id, sort_order, sets, reps, load_type, load_value,
                              percent_basis, rest_seconds, notes, percent_exercise_id,
                              tempo, complex_key, set_loads, section
                       from plan_items where plan_id = $1 order by sort_order"#,
                    base_plan_id
                )?;
                for (
                    exercise_id,
                    sort_order,
                    sets,
                    reps,
                    load_type,
                    load_value,
                    percent_basis,
                    rest_seconds,
                    item_notes,
                    percent_exercise_id,
                    tempo,
                    complex_key,
                    set_loads,
                    section,
                ) in items
                {
                    dbq!(
                        execute,
                        tx tx,
                        r#"insert into plan_items
                           (plan_id, exercise_id, sort_order, sets, reps, load_type,
                            load_value, percent_basis, rest_seconds, notes,
                            percent_exercise_id, tempo, complex_key, set_loads, section)
                           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15)"#,
                        plan_id,
                        exercise_id,
                        sort_order,
                        progression.apply_sets(sets),
                        progression.apply_reps(reps),
                        &load_type,
                        progression.apply_load(&load_type, load_value),
                        &percent_basis,
                        rest_seconds,
                        &item_notes,
                        percent_exercise_id,
                        &tempo,
                        &complex_key,
                        &set_loads,
                        &section
                    )?;
                }
                dbq!(
                    execute,
                    tx tx,
                    r#"insert into plan_assignments
                       (plan_id, athlete_id, assigned_date, group_id, location_type,
                        location_name, session_type, starts_at_time, source, created_by,
                        program_id, program_block_id, program_week_no)
                       values ($1, $2, $3, $4, $5, $6, $7, $8, 'program', $9, $10, $11, $12)"#,
                    plan_id,
                    athlete_id,
                    date,
                    group_id,
                    &meta.location_type,
                    &meta.location_name,
                    &meta.session_type,
                    &meta.starts_at_time,
                    actor.id,
                    id,
                    block_id,
                    week_no
                )?;
                created += 1;
            }
            if !notified.contains(athlete_id) {
                notified.push(*athlete_id);
            }
        }
    }
    if publish {
        dbq!(
            execute,
            tx tx,
            "update programs set status = 'published', template_id = $2, updated_at = now() where id = $1",
            id,
            template_id
        )?;
        dbq!(
            execute,
            tx tx,
            "update program_blocks set status = 'published' where program_id = $1 and status = 'draft'",
            id
        )?;
    } else {
        dbq!(
            execute,
            tx tx,
            "update programs set template_id = $2, updated_at = now() where id = $1",
            id,
            template_id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "generate",
        "program",
        Some(id),
        json!({"created": created, "skipped_weeks": skipped_weeks, "publish": publish}),
    )
    .await?;
    tx.commit().await?;
    if publish {
        for athlete_id in &notified {
            if *athlete_id == actor.id {
                continue;
            }
            if let Err(err) = notify::notify_user(
                &state,
                *athlete_id,
                "program",
                "Nowy program treningowy",
                &format!(
                    "{name} · {weeks} tygodni od {}",
                    start_date.format("%Y-%m-%d")
                ),
                Some(notify::EntityRef::schedule(start_date)),
            )
            .await
            {
                tracing::warn!(error = %err, "powiadomienie o programie nie wyszło");
            }
        }
    }
    Ok(Json(json!({
        "created": created,
        "skipped_weeks": skipped_weeks,
        "athletes": athletes.len(),
        "published": publish,
    })))
}

#[derive(Deserialize)]
struct PublishBody {
    /// Blok do opublikowania; brak = cały program (wszystkie bloki).
    #[serde(default)]
    block_id: Option<Uuid>,
}

/// Publikacja etapami: jeden blok albo cały program. Zawodnicy dostają
/// jedno powiadomienie zbiorcze o publikacji.
async fn publish_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PublishBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name, weeks, start_date, _, _, athlete_id, group_id, _) =
        own_program(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    let published_blocks = if let Some(block_id) = body.block_id {
        let updated = dbq!(
            execute,
            tx tx,
            r#"update program_blocks set status = 'published'
               where id = $1 and program_id = $2 and status = 'draft'"#,
            block_id,
            id
        )?
        .rows_affected();
        if updated == 0 {
            return Err(AppError::validation(
                "Blok nie istnieje albo jest już opublikowany/anulowany".into(),
            ));
        }
        updated
    } else {
        dbq!(
            execute,
            tx tx,
            "update program_blocks set status = 'published' where program_id = $1 and status = 'draft'",
            id
        )?
        .rows_affected()
    };
    dbq!(
        execute,
        tx tx,
        "update programs set status = 'published', updated_at = now() where id = $1",
        id
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "publish",
        "program",
        Some(id),
        json!({"block_id": body.block_id, "published_blocks": published_blocks}),
    )
    .await?;
    tx.commit().await?;
    // Powiadomienie zbiorcze do zawodników programu.
    let mut athletes: Vec<Uuid> = Vec::new();
    if let Some(athlete_id) = athlete_id {
        athletes.push(athlete_id);
    }
    if let Some(group_id) = group_id {
        let members: Vec<Uuid> = dbq!(
            scalar_all,
            pool & state.pool,
            "select user_id from athletes where group_id = $1",
            group_id
        )?;
        athletes.extend(members);
    }
    athletes.sort();
    athletes.dedup();
    for athlete_id in athletes {
        if athlete_id == actor.id {
            continue;
        }
        let _ = notify::notify_user(
            &state,
            athlete_id,
            "program",
            "Program treningowy opublikowany",
            &format!(
                "{name} · {weeks} tygodni od {}",
                start_date.format("%Y-%m-%d")
            ),
            Some(notify::EntityRef::schedule(start_date)),
        )
        .await;
    }
    Ok(Json(
        json!({"ok": true, "published_blocks": published_blocks}),
    ))
}

#[derive(Deserialize)]
struct ShiftWeekBody {
    /// Pierwszy tydzień przesuwany (ten i wszystkie późniejsze).
    from_week: i32,
    /// Przesunięcie w tygodniach: +1 albo −1 (dozwolone −4..4 bez 0).
    shift_weeks: i32,
}

/// Operacja zbiorcza: przesuń tydzień programu (i późniejsze) o N tygodni.
async fn shift_week(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ShiftWeekBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    if body.from_week < 1 || body.shift_weeks == 0 || !(-4..=4).contains(&body.shift_weeks) {
        return Err(AppError::validation(
            "Przesunięcie tygodnia: od tygodnia ≥1 o −4..+4 tygodni (bez zera)".into(),
        ));
    }
    let days = i64::from(body.shift_weeks) * 7;
    let mut tx = state.pool.begin().await?;
    // Daty przypisań przesuwamy w SQL zależnie od dialektu przez parametr dni:
    // PostgreSQL i SQLite wspierają assigned_date + $n::int przez cast daty
    // tylko w PG; bezpiecznie robimy to w Rust per wiersz.
    let rows = dbq!(
        fetch_all,
        tx tx,
        (Uuid, NaiveDate),
        r#"select id, assigned_date from plan_assignments
           where program_id = $1 and program_week_no >= $2 and archived_at is null"#,
        id,
        body.from_week
    )?;
    let mut moved = 0_i64;
    for (assignment_id, date) in rows {
        dbq!(
            execute,
            tx tx,
            "update plan_assignments set assigned_date = $2 where id = $1",
            assignment_id,
            date + Duration::days(days)
        )?;
        moved += 1;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "shift_week",
        "program",
        Some(id),
        json!({"from_week": body.from_week, "shift_weeks": body.shift_weeks, "moved": moved}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "moved": moved})))
}

#[derive(Deserialize)]
struct CancelBlockBody {
    block_id: Uuid,
}

/// Operacja zbiorcza: anuluj przyszły blok (przypisania od dziś archiwizowane,
/// historia zostaje; blok oznaczony jako anulowany i ukryty dla zawodnika).
async fn cancel_block(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CancelBlockBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    let today = rules::warsaw_now().date_naive();
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        "update program_blocks set status = 'cancelled' where id = $1 and program_id = $2",
        body.block_id,
        id
    )?
    .rows_affected();
    if updated == 0 {
        return Err(AppError::NotFound);
    }
    let archived = dbq!(
        execute,
        tx tx,
        r#"update plan_assignments set archived_at = now()
           where program_id = $1 and program_block_id = $2
             and assigned_date >= $3 and archived_at is null"#,
        id,
        body.block_id,
        today
    )?
    .rows_affected();
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "cancel_block",
        "program",
        Some(id),
        json!({"block_id": body.block_id, "archived": archived}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "archived": archived})))
}

#[derive(Deserialize)]
struct ChangeLocationBody {
    session_type: String,
    #[serde(flatten)]
    fields: sessions::SessionFields,
}

/// Operacja zbiorcza: zmień miejsce wszystkich sesji danego typu w programie
/// (np. wszystkie dodatkowe z siłowni A na siłownię B).
async fn change_location(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ChangeLocationBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    if !sessions::SESSION_TYPES.contains(&body.session_type.as_str()) {
        return Err(AppError::validation("Nieznany typ sesji".into()));
    }
    let meta = sessions::validate(&body.fields)?;
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        r#"update plan_assignments
           set location_type = $3, location_name = $4,
               starts_at_time = coalesce($5, starts_at_time)
           where program_id = $1 and session_type = $2 and archived_at is null"#,
        id,
        &body.session_type,
        &meta.location_type,
        &meta.location_name,
        &meta.starts_at_time
    )?
    .rows_affected();
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "change_location",
        "program",
        Some(id),
        json!({
            "session_type": body.session_type,
            "location_type": meta.location_type,
            "updated": updated,
        }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "updated": updated})))
}

/// Realizacja programu dla trenera: per tydzień wykonane / pominięte
/// (przeszłe bez wpisu) / dodatkowe (własne sesje zawodnika w zakresie).
async fn realization(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name, weeks, start_date, status, _, athlete_id, group_id, _) =
        own_program(&state, &actor, id).await?;
    let today = rules::warsaw_now().date_naive();
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, i64, i64, i64),
        r#"select pa.program_week_no, count(*),
                  sum(case when exists(select 1 from workout_logs wl where wl.assignment_id = pa.id)
                           then 1 else 0 end),
                  sum(case when pa.assigned_date < $2
                            and not exists(select 1 from workout_logs wl where wl.assignment_id = pa.id)
                           then 1 else 0 end)
           from plan_assignments pa
           where pa.program_id = $1 and pa.archived_at is null
             and pa.program_week_no is not null
           group by pa.program_week_no order by pa.program_week_no"#,
        id,
        today
    )?;
    // Sesje dodatkowe: własne treningi zawodników programu w jego zakresie.
    let end_date = start_date + Duration::days(i64::from(weeks) * 7 - 1);
    let extra: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           where pa.source = 'athlete' and pa.archived_at is null
             and pa.assigned_date between $1 and $2
             and (($3::uuid is not null and pa.athlete_id = $3)
                  or ($4::uuid is not null and a.group_id = $4))"#,
        start_date,
        end_date,
        athlete_id,
        group_id
    )?;
    let mut done_total = 0_i64;
    let mut missed_total = 0_i64;
    let mut planned_total = 0_i64;
    let week_rows: Vec<serde_json::Value> = (1..=weeks)
        .map(|week_no| {
            let (planned, done, missed) = rows
                .iter()
                .find(|(no, _, _, _)| *no == week_no)
                .map(|(_, planned, done, missed)| (*planned, *done, *missed))
                .unwrap_or((0, 0, 0));
            planned_total += planned;
            done_total += done;
            missed_total += missed;
            json!({
                "week_no": week_no,
                "week_start": start_date + Duration::days(i64::from(week_no - 1) * 7),
                "planned": planned,
                "done": done,
                "missed": missed,
                "upcoming": planned - done - missed,
            })
        })
        .collect();
    Ok(Json(json!({
        "program_id": id,
        "name": name,
        "status": status,
        "weeks": weeks,
        "start_date": start_date,
        "end_date": end_date,
        "planned": planned_total,
        "done": done_total,
        "missed": missed_total,
        "extra_sessions": extra,
        "completion_percent": if planned_total > 0 {
            (done_total as f64 * 100.0 / planned_total as f64).round()
        } else { 0.0 },
        "week_rows": week_rows,
    })))
}

#[derive(Deserialize)]
struct MyProgramQuery {
    athlete_id: Option<Uuid>,
}

/// Karta bieżącego programu zawodnika: blok, tydzień, cel i odliczanie
/// do sprawdzianu/zawodów — tylko opublikowane bloki, wg widoczności.
async fn my_current_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<MyProgramQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = if actor.is_staff() && actor.preview_as.is_none() {
        match query.athlete_id {
            Some(id) => {
                require_athlete(&state, &actor, id).await?;
                id
            }
            None => actor.id,
        }
    } else {
        actor.preview_as.unwrap_or(actor.id)
    };
    let today = rules::warsaw_now().date_naive();
    let candidates = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, i32, NaiveDate, String),
        r#"select p.id, p.name, p.weeks, p.start_date, p.visibility
           from programs p
           join athletes a on a.user_id = $1
           where p.status = 'published'
             and (p.athlete_id = $1 or (p.group_id is not null and p.group_id = a.group_id))
             and p.start_date <= $2
           order by p.start_date desc limit 10"#,
        athlete_id,
        today
    )?;
    let program = candidates.into_iter().find(|(_, _, weeks, start_date, _)| {
        *start_date + Duration::days(i64::from(*weeks) * 7) > today
    });
    let Some((program_id, name, weeks, start_date, visibility)) = program else {
        return Ok(Json(json!({"program": null})));
    };
    let current_week = programs::week_no_for(start_date, today).unwrap_or(1);
    let block = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String, String, i32, i32, String, String),
        r#"select id, kind, name, start_week, end_week, goal, status
           from program_blocks
           where program_id = $1 and start_week <= $2 and end_week >= $2
           order by sort_order limit 1"#,
        program_id,
        current_week
    )?;
    let week_goal: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select goal from program_weeks where program_id = $1 and week_no = $2",
        program_id,
        current_week
    )?;
    // Najbliższy sprawdzian (tydzień is_test). Sama data odliczania jest
    // widoczna także przed publikacją bloku startowego — szczegóły planu
    // pozostają ukryte wg widoczności programu.
    let test_week: Option<i32> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select pw.week_no from program_weeks pw
           left join program_blocks pb on pb.id = pw.block_id
           where pw.program_id = $1 and pw.is_test and pw.week_no >= $2
             and (pb.id is null or pb.status != 'cancelled')
           order by pw.week_no limit 1"#,
        program_id,
        current_week
    )?
    .flatten();
    let test_date = test_week.map(|week_no| {
        // Sprawdzian zwykle w piątek tygodnia testowego.
        start_date + Duration::days(i64::from(week_no - 1) * 7 + 4)
    });
    let block_visible = block
        .as_ref()
        .is_some_and(|(_, _, _, _, _, _, status)| status == "published");
    Ok(Json(json!({
        "program": {
            "id": program_id,
            "name": name,
            "weeks": weeks,
            "start_date": start_date,
            "end_date": start_date + Duration::days(i64::from(weeks) * 7 - 1),
            "visibility": visibility,
            "current_week": current_week,
            "week_goal": week_goal.unwrap_or_default(),
            "block": if block_visible {
                block.map(|(block_id, kind, block_name, start_week, end_week, goal, _)| json!({
                    "id": block_id,
                    "kind": kind,
                    "kind_label": programs::block_label(&kind),
                    "name": block_name,
                    "start_week": start_week,
                    "end_week": end_week,
                    "goal": goal,
                }))
            } else {
                None
            },
            "next_test_date": test_date,
            "days_to_test": test_date.map(|date| (date - today).num_days()),
        }
    })))
}
