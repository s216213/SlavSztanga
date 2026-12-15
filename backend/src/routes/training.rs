use crate::access::require_athlete;
use crate::auth::{self, Actor};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, Earned};
use crate::records;
use crate::rules::{self, PlanVisibility, Sex};
use crate::state::AppState;
use crate::validate::{self, notes};
use axum::{
    Json, Router,
    extract::{
        Path, Query, State,
        ws::{Message, WebSocket, WebSocketUpgrade},
    },
    http::HeaderMap,
    response::IntoResponse,
    routing::{get, post},
};
use chrono::{Datelike, NaiveDate};
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::collections::HashMap;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/schedule", get(schedule))
        .route("/logs", get(list_logs).post(create_log))
        .route("/logs/{id}", get(get_log))
        .route("/sync", post(sync_logs))
        .route("/records", get(list_records).post(manual_record))
        .route("/records/confirm", post(confirm_record))
        .route(
            "/records/{id}",
            axum::routing::patch(patch_record).delete(archive_record),
        )
        .route("/records/{id}/restore", post(restore_record))
        .route("/logs/{id}/comments", post(comment_log))
        .route("/search", get(search))
        .route("/athletes/{id}/plan-preview", get(plan_preview))
        .route("/body-weight", get(list_weight).post(add_weight))
        .route("/ranking", get(ranking))
        .route("/attendance", get(list_attendance).put(mark_attendance))
        .route("/attendance/me", get(my_attendance))
        .route("/dashboard", get(dashboard))
        .route("/progress", get(progress))
        .route("/achievements", get(list_achievement_defs))
        .route("/athletes/{id}/achievements", get(athlete_achievements))
        .route("/me/achievements", get(my_achievements))
        .route("/notifications", get(list_notifications))
        .route("/notifications/read", post(read_notifications))
        .route("/devices", post(register_device))
        .route("/ws", get(ws_upgrade))
}

#[derive(Deserialize)]
struct ScheduleQuery {
    date: Option<String>,
    from: Option<String>,
    to: Option<String>,
    athlete_id: Option<Uuid>,
    as_athlete: Option<bool>,
    include_archived: Option<bool>,
}

#[derive(Serialize)]
struct ScheduleOut {
    from: NaiveDate,
    to: NaiveDate,
    empty_message: Option<&'static str>,
    sessions: Vec<SessionOut>,
}

#[derive(Serialize)]
struct SessionOut {
    assignment_id: Uuid,
    date: NaiveDate,
    plan_id: Uuid,
    plan_name: String,
    plan_notes: String,
    items: Vec<ItemOut>,
}

#[derive(Serialize)]
struct ItemOut {
    item_id: Uuid,
    exercise_id: Uuid,
    exercise_name: String,
    category: String,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    resolved_kg: Option<f64>,
    rest_seconds: i32,
    notes: String,
    source_name: Option<String>,
}

#[derive(sqlx::FromRow)]
struct SchedRow {
    assignment_id: Uuid,
    assigned_date: NaiveDate,
    plan_id: Uuid,
    plan_name: String,
    plan_notes: String,
    item_id: Uuid,
    exercise_id: Uuid,
    exercise_name: String,
    category: String,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    percent_basis: Option<String>,
    record_lift: Option<String>,
    source_name: Option<String>,
    source_lift: Option<String>,
    rest_seconds: i32,
    item_notes: String,
}

#[derive(Deserialize)]
struct NewSet {
    exercise_id: Uuid,
    set_index: i32,
    reps: i32,
    weight_kg: f64,
    rpe: Option<f64>,
    skipped: Option<bool>,
    notes: Option<String>,
    confirm_record: Option<bool>,
    #[serde(default)]
    success: Option<bool>,
}

#[derive(Deserialize)]
struct NewLog {
    athlete_id: Option<Uuid>,
    date: String,
    assignment_id: Option<Uuid>,
    wellbeing: Option<i16>,
    notes: Option<String>,
    client_id: Option<Uuid>,
    sets: Vec<NewSet>,
}

#[derive(Deserialize)]
struct SyncBody {
    logs: Vec<NewLog>,
}

#[derive(Serialize)]
struct Candidate {
    lift: String,
    weight_kg: f64,
    previous_kg: Option<f64>,
    log_set_id: Uuid,
}

#[derive(Serialize)]
struct LogSetDto {
    id: Uuid,
    exercise_id: Uuid,
    exercise_name: String,
    set_index: i32,
    reps: i32,
    weight_kg: f64,
    rpe: Option<f64>,
    skipped: bool,
    success: bool,
    notes: String,
}

#[derive(Serialize)]
struct CommentDto {
    id: Uuid,
    author_name: String,
    body: String,
    created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Serialize)]
struct LogDto {
    id: Uuid,
    athlete_id: Uuid,
    date: NaiveDate,
    assignment_id: Option<Uuid>,
    wellbeing: Option<i16>,
    notes: String,
    sets: Vec<LogSetDto>,
    comments: Vec<CommentDto>,
}

#[derive(Serialize)]
struct LogWrite {
    log: LogDto,
    pr_candidates: Vec<Candidate>,
    achievements: Vec<Earned>,
}

#[derive(sqlx::FromRow)]
struct LogHead {
    id: Uuid,
    athlete_id: Uuid,
    session_date: NaiveDate,
    assignment_id: Option<Uuid>,
    wellbeing: Option<i16>,
    notes: String,
}

#[derive(sqlx::FromRow)]
struct SetRow {
    id: Uuid,
    exercise_id: Uuid,
    exercise_name: String,
    set_index: i32,
    reps: i32,
    weight_kg: f64,
    rpe: Option<f64>,
    skipped: bool,
    success: bool,
    notes: String,
}

async fn schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<ScheduleOut>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let today = rules::warsaw_now().date_naive();
    let (req_from, req_to) = match (query.date, query.from, query.to) {
        (Some(date), _, _) => {
            let date = validate::date(&date)?;
            (date, date)
        }
        (_, Some(from), Some(to)) => (validate::date(&from)?, validate::date(&to)?),
        _ => (today, today),
    };
    if req_from > req_to {
        return Err(AppError::validation("Zakres dat jest odwrócony".into()));
    }
    let restrict =
        actor.preview_as.is_some() || query.as_athlete.unwrap_or(false) || !actor.is_staff();
    let (from, to) = if restrict {
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        let (vis_from, vis_to) = rules::visible_range(visibility, rules::warsaw_now());
        let from = req_from.max(vis_from);
        let to = req_to.min(vis_to);
        (from, to)
    } else {
        (req_from, req_to)
    };
    if from > to {
        return Ok(Json(ScheduleOut {
            from: req_from,
            to: req_to,
            empty_message: Some("Brak zajęć"),
            sessions: Vec::new(),
        }));
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        SchedRow,
        r#"select pa.id as assignment_id, pa.assigned_date, p.id as plan_id, p.name as plan_name,
                  p.notes as plan_notes, pi.id as item_id, e.id as exercise_id, e.name as exercise_name,
                  e.category, pi.sets, pi.reps, pi.load_type, pi.load_value, pi.percent_basis,
                  e.record_lift, src.name as source_name, src.record_lift as source_lift,
                  pi.rest_seconds, pi.notes as item_notes
           from plan_assignments pa
           join plans p on p.id = pa.plan_id
           join plan_items pi on pi.plan_id = p.id
           join exercises e on e.id = pi.exercise_id
           left join exercises src on src.id = pi.percent_exercise_id
           where pa.athlete_id = $1 and pa.assigned_date between $2 and $3
             and pa.archived_at is null
           order by pa.assigned_date, pa.created_at, pi.sort_order"#,
        athlete_id,
        from,
        to
    )?;
    let prs = current_prs(&state, athlete_id).await?;
    let mut sessions: Vec<SessionOut> = Vec::new();
    for row in rows {
        let resolved = resolve_load(
            &row.load_type,
            row.load_value,
            row.source_lift.as_deref().or(row.percent_basis.as_deref()),
            row.record_lift.as_deref(),
            &prs,
        );
        let item = ItemOut {
            item_id: row.item_id,
            exercise_id: row.exercise_id,
            exercise_name: row.exercise_name,
            category: row.category,
            sets: row.sets,
            reps: row.reps,
            load_type: row.load_type,
            load_value: row.load_value,
            resolved_kg: resolved,
            rest_seconds: row.rest_seconds,
            notes: row.item_notes,
            source_name: row.source_name,
        };
        if sessions
            .last()
            .is_some_and(|session| session.assignment_id == row.assignment_id)
        {
            sessions
                .last_mut()
                .expect("ostatnia sesja")
                .items
                .push(item);
        } else {
            sessions.push(SessionOut {
                assignment_id: row.assignment_id,
                date: row.assigned_date,
                plan_id: row.plan_id,
                plan_name: row.plan_name,
                plan_notes: row.plan_notes,
                items: vec![item],
            });
        }
    }
    let empty_message = if sessions.is_empty() {
        Some("Brak zajęć")
    } else {
        None
    };
    Ok(Json(ScheduleOut {
        from,
        to,
        empty_message,
        sessions,
    }))
}

async fn create_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewLog>,
) -> Result<Json<LogWrite>, AppError> {
    Ok(Json(write_log(&state, &actor, body).await?))
}

async fn sync_logs(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<SyncBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if body.logs.len() > 30 {
        return Err(AppError::validation(
            "Jednorazowo można wysłać do 30 treningów".into(),
        ));
    }
    let mut results = Vec::new();
    for log in body.logs {
        let client_id = log.client_id;
        match write_log(&state, &actor, log).await {
            Ok(written) => results.push(json!({
                "client_id": client_id,
                "log_id": written.log.id,
                "pr_candidates": written.pr_candidates,
                "achievements": written.achievements,
            })),
            Err(err) => results.push(json!({
                "client_id": client_id,
                "error": err.public_message(),
            })),
        }
    }
    Ok(Json(json!({"results": results})))
}

async fn write_log(state: &AppState, actor: &Actor, body: NewLog) -> Result<LogWrite, AppError> {
    let athlete_id = resolve_athlete(state, actor, body.athlete_id).await?;
    let athlete = require_athlete(state, actor, athlete_id).await?;
    let date = validate::date(&body.date)?;
    let staff_for_other = actor.is_staff() && athlete_id != actor.id;
    if !staff_for_other {
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        let now = rules::warsaw_now();
        let allowed = date <= now.date_naive() || rules::date_is_visible(visibility, now, date);
        if !allowed {
            return Err(AppError::validation(
                "Tej daty nie można jeszcze zapisać".into(),
            ));
        }
    }
    if let Some(client_id) = body.client_id {
        if let Some(existing) = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from workout_logs where athlete_id = $1 and client_id = $2",
            athlete_id,
            client_id
        )? {
            return Ok(LogWrite {
                log: load_log(state, existing).await?,
                pr_candidates: Vec::new(),
                achievements: Vec::new(),
            });
        }
    }
    if let Some(wellbeing) = body.wellbeing {
        if !(1..=5).contains(&wellbeing) {
            return Err(AppError::validation("Samopoczucie w skali 1–5".into()));
        }
    }
    if body.sets.len() > 80 {
        return Err(AppError::validation("Za dużo serii".into()));
    }
    let log_notes = notes(body.notes.as_deref().unwrap_or(""))?;
    if let Some(assignment_id) = body.assignment_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select athlete_id from plan_assignments where id = $1",
            assignment_id
        )?;
        if owner != Some(athlete_id) {
            return Err(AppError::NotFound);
        }
    }
    let mut tx = state.pool.begin().await?;
    let existing: Option<Uuid> = match body.assignment_id {
        Some(assignment_id) => dbq!(
            scalar_opt,
            tx tx,
            r#"select id from workout_logs
               where athlete_id = $1 and session_date = $2 and assignment_id = $3
               order by created_at desc limit 1"#,
            athlete_id,
            date,
            assignment_id
        )?,
        None => None,
    };
    let log_id: Uuid = if let Some(existing) = existing {
        dbq!(
            execute,
            tx tx,
            "update workout_logs set wellbeing = $2, notes = $3 where id = $1",
            existing,
            body.wellbeing,
            &log_notes
        )?;
        dbq!(
            execute,
            tx tx,
            "delete from log_sets where log_id = $1",
            existing
        )?;
        existing
    } else {
        dbq!(
            scalar_one,
            tx tx,
            r#"insert into workout_logs (athlete_id, session_date, assignment_id, wellbeing, notes, client_id)
               values ($1, $2, $3, $4, $5, $6)
               returning id"#,
            athlete_id,
            date,
            body.assignment_id,
            body.wellbeing,
            &log_notes,
            body.client_id
        )?
    };

    let mut candidates: HashMap<String, Candidate> = HashMap::new();
    for set in &body.sets {
        validate_set(set)?;
        let record_lift: Option<String> = dbq!(scalar_opt, tx tx, "select record_lift from exercises where id = $1 and archived_at is null", set.exercise_id)?
        .flatten();
        let found: Option<Uuid> =
            dbq!(scalar_opt, tx tx, "select id from exercises where id = $1", set.exercise_id)?;
        let Some(_) = found else {
            return Err(AppError::validation("Nieznane ćwiczenie w serii".into()));
        };
        let success = set.success.unwrap_or(true);
        let set_id: Uuid = dbq!(scalar_one, tx tx, r#"insert into log_sets
               (log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, notes, confirm_record, success)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
               returning id"#, log_id, set.exercise_id, set.set_index, set.reps, rules::round2(set.weight_kg), set.rpe, set.skipped.unwrap_or(false), notes(set.notes.as_deref().unwrap_or(""))?, set.confirm_record.unwrap_or(false) && success, success)?;
        let skipped = set.skipped.unwrap_or(false);
        if skipped || !success || set.reps < 1 {
            continue;
        }
        let Some(lift) = record_lift else {
            continue;
        };
        if set.weight_kg < 15.0 {
            continue;
        }
        let previous = records::max_lift(&mut tx, athlete_id, &lift).await?;
        let heavier = previous.is_none_or(|kg| set.weight_kg > kg + 0.001);
        if !heavier {
            continue;
        }
        if set.confirm_record.unwrap_or(false) {
            records::promote_if_heavier(
                &mut tx,
                athlete_id,
                &lift,
                set.weight_kg,
                date,
                Some(set_id),
            )
            .await?;
        } else {
            let replace = candidates
                .get(&lift)
                .is_none_or(|candidate| set.weight_kg > candidate.weight_kg);
            if replace {
                candidates.insert(
                    lift.clone(),
                    Candidate {
                        lift,
                        weight_kg: rules::round2(set.weight_kg),
                        previous_kg: previous,
                        log_set_id: set_id,
                    },
                );
            }
        }
    }
    tx.commit().await?;
    let achievements = notify::evaluate(state, athlete_id)
        .await
        .unwrap_or_else(|err| {
            tracing::error!(error = %err, "ocena osiągnięć");
            Vec::new()
        });
    Ok(LogWrite {
        log: load_log(state, log_id).await?,
        pr_candidates: candidates.into_values().collect(),
        achievements,
    })
}

async fn list_logs(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<Vec<LogDto>>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let from = query
        .from
        .as_deref()
        .map(validate::date)
        .transpose()?
        .unwrap_or_else(|| NaiveDate::from_ymd_opt(2000, 1, 1).expect("data"));
    let to = query
        .to
        .as_deref()
        .map(validate::date)
        .transpose()?
        .unwrap_or_else(|| NaiveDate::from_ymd_opt(2999, 1, 1).expect("data"));
    let ids = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select id from workout_logs
           where athlete_id = $1 and session_date between $2 and $3
           order by session_date desc, created_at desc
           limit 200"#,
        athlete_id,
        from,
        to
    )?;
    let mut logs = Vec::new();
    for id in ids {
        logs.push(load_log(&state, id).await?);
    }
    Ok(Json(logs))
}

async fn get_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<LogDto>, AppError> {
    let log = load_log(&state, id).await?;
    require_athlete(&state, &actor, log.athlete_id).await?;
    Ok(Json(log))
}

async fn list_records(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let prs = current_prs(&state, athlete_id).await?;
    let body: Option<f64> = latest_body(&state, athlete_id).await?;
    let total = prs
        .get("snatch")
        .copied()
        .zip(prs.get("clean_and_jerk").copied())
        .map(|(a, b)| rules::round2(a + b));
    let sinclair = match (total, body, athlete.sex.as_deref().and_then(Sex::parse)) {
        (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
        _ => None,
    };
    let history = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, f64, NaiveDate),
        r#"select id, lift, weight_kg, achieved_on from personal_records
           where athlete_id = $1 and ($2::bool or archived_at is null)
           order by achieved_on desc, created_at desc
           limit 200"#,
        athlete_id,
        query.include_archived.unwrap_or(false)
    )?;
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "current": {
            "snatch": prs.get("snatch"),
            "clean_and_jerk": prs.get("clean_and_jerk"),
            "total": total,
            "back_squat": prs.get("back_squat"),
            "front_squat": prs.get("front_squat"),
            "deadlift": prs.get("deadlift"),
            "body_weight_kg": body,
            "sinclair": sinclair,
            "sex": athlete.sex,
        },
        "history": history.into_iter().map(|(id, lift, weight_kg, achieved_on)| json!({
            "id": id, "lift": lift, "weight_kg": weight_kg, "achieved_on": achieved_on
        })).collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
struct ManualBody {
    athlete_id: Option<Uuid>,
    lift: String,
    weight_kg: f64,
    achieved_on: String,
}

async fn manual_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ManualBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let lift = validate::lift_name(&body.lift)?;
    if lift == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = validate::kg(body.weight_kg, "Rekord")?;
    if weight <= 0.0 {
        return Err(AppError::validation(
            "Rekord musi być większy od zera".into(),
        ));
    }
    let date = validate::date(&body.achieved_on)?;
    let mut tx = state.pool.begin().await?;
    let is_pr = records::insert_history(&mut tx, athlete_id, &lift, weight, date).await?;
    tx.commit().await?;
    let achievements = notify::evaluate(&state, athlete_id)
        .await
        .unwrap_or_default();
    Ok(Json(json!({"is_pr": is_pr, "achievements": achievements})))
}

#[derive(Deserialize)]
struct ConfirmBody {
    log_set_id: Uuid,
}

async fn confirm_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ConfirmBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        ConfirmRow,
        r#"select s.id, s.weight_kg, s.reps, s.skipped, l.athlete_id, l.session_date, e.record_lift
           from log_sets s
           join workout_logs l on l.id = s.log_id
           join exercises e on e.id = s.exercise_id
           where s.id = $1"#,
        body.log_set_id
    )?
    .ok_or(AppError::NotFound)?;
    require_athlete(&state, &actor, row.athlete_id).await?;
    if row.skipped || row.reps < 1 {
        return Err(AppError::validation(
            "Pominięta seria nie jest rekordem".into(),
        ));
    }
    let Some(lift) = row.record_lift else {
        return Err(AppError::validation(
            "To ćwiczenie nie aktualizuje rekordu".into(),
        ));
    };
    let mut tx = state.pool.begin().await?;
    let saved = records::promote_if_heavier(
        &mut tx,
        row.athlete_id,
        &lift,
        row.weight_kg,
        row.session_date,
        Some(row.id),
    )
    .await?;
    tx.commit().await?;
    if !saved {
        return Err(AppError::validation("To nie jest nowy rekord".into()));
    }
    let achievements = notify::evaluate(&state, row.athlete_id)
        .await
        .unwrap_or_default();
    Ok(Json(
        json!({"lift": lift, "weight_kg": row.weight_kg, "achievements": achievements}),
    ))
}

#[derive(sqlx::FromRow)]
struct ConfirmRow {
    id: Uuid,
    weight_kg: f64,
    reps: i32,
    skipped: bool,
    athlete_id: Uuid,
    session_date: NaiveDate,
    record_lift: Option<String>,
}

#[derive(Deserialize)]
struct WeightBody {
    athlete_id: Option<Uuid>,
    weight_kg: f64,
    recorded_on: String,
}

async fn list_weight(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, f64),
        r#"select recorded_on, weight_kg from body_weight_entries
           where athlete_id = $1 order by recorded_on"#,
        athlete_id
    )?;
    Ok(Json(json!({
        "entries": rows.into_iter().map(|(recorded_on, weight_kg)| json!({
            "recorded_on": recorded_on, "weight_kg": weight_kg
        })).collect::<Vec<_>>()
    })))
}

async fn add_weight(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<WeightBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let weight = validate::body_kg(body.weight_kg)?;
    let date = validate::date(&body.recorded_on)?;
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into body_weight_entries (athlete_id, weight_kg, recorded_on)
           values ($1, $2, $3)
           on conflict (athlete_id, recorded_on) do update set weight_kg = excluded.weight_kg"#,
        athlete_id,
        weight,
        date
    )?;
    let achievements = notify::evaluate(&state, athlete_id)
        .await
        .unwrap_or_default();
    Ok(Json(json!({"ok": true, "achievements": achievements})))
}

async fn ranking(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<RankQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let group_filter = if actor.is_staff() {
        query.group_id
    } else {
        let athlete = require_athlete(&state, &actor, actor.id).await?;
        Some(athlete.group_id.ok_or(AppError::NotFound)?)
    };
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        RankSql,
        r#"select a.user_id, u.display_name, u.sex, a.group_id, g.name as group_name,
                  a.weight_category, a.birth_date
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           where u.blocked = false and u.archived_at is null
             and ($1::bool or a.coach_id = $2)
             and ($3::uuid is null or a.group_id = $3)"#,
        actor.is_superadmin(),
        actor.id,
        group_filter
    )?;
    if !actor.is_staff() {
        let mine = require_athlete(&state, &actor, actor.id).await?;
        if rows.iter().all(|row| row.group_id != mine.group_id) && mine.group_id.is_some() {
            return Err(AppError::NotFound);
        }
    }
    let mut ranked = Vec::new();
    for row in rows {
        if !actor.is_superadmin() && actor.is_staff() && {
            let athlete = require_athlete(&state, &actor, row.user_id).await;
            athlete.is_err()
        } {
            continue;
        }
        if query
            .sex
            .as_deref()
            .is_some_and(|sex| row.sex.as_deref() != Some(sex))
        {
            continue;
        }
        if query
            .category
            .as_deref()
            .is_some_and(|category| row.weight_category.as_deref() != Some(category))
        {
            continue;
        }
        if query.min_age.is_some() || query.max_age.is_some() {
            let Some(birth) = row.birth_date else {
                continue;
            };
            let today = rules::warsaw_now().date_naive();
            let mut age = today.year() - birth.year();
            if (today.month(), today.day()) < (birth.month(), birth.day()) {
                age -= 1;
            }
            if query.min_age.is_some_and(|min| age < min)
                || query.max_age.is_some_and(|max| age > max)
            {
                continue;
            }
        }
        let prs = current_prs(&state, row.user_id).await?;
        let body = latest_body(&state, row.user_id).await?;
        let total = prs
            .get("snatch")
            .copied()
            .zip(prs.get("clean_and_jerk").copied())
            .map(|(a, b)| rules::round2(a + b));
        let sinclair = match (total, body, row.sex.as_deref().and_then(Sex::parse)) {
            (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
            _ => None,
        };
        ranked.push(json!({
            "athlete_id": row.user_id,
            "display_name": row.display_name,
            "group_id": row.group_id,
            "group_name": row.group_name,
            "body_weight_kg": body,
            "sex": row.sex,
            "weight_category": row.weight_category,
            "snatch": prs.get("snatch"),
            "clean_and_jerk": prs.get("clean_and_jerk"),
            "total": total,
            "sinclair": sinclair,
        }));
    }
    ranked.sort_by(|a, b| {
        let left = a.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        let right = b.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        right
            .partial_cmp(&left)
            .unwrap_or(std::cmp::Ordering::Equal)
    });
    for (index, row) in ranked.iter_mut().enumerate() {
        row.as_object_mut()
            .expect("obiekt")
            .insert("rank".into(), json!(index + 1));
    }
    Ok(Json(json!({"rows": ranked})))
}

#[derive(Deserialize)]
struct RankQuery {
    group_id: Option<Uuid>,
    sex: Option<String>,
    category: Option<String>,
    min_age: Option<i32>,
    max_age: Option<i32>,
}

#[derive(sqlx::FromRow)]
struct RankSql {
    user_id: Uuid,
    display_name: String,
    sex: Option<String>,
    group_id: Option<Uuid>,
    group_name: Option<String>,
    weight_category: Option<String>,
    birth_date: Option<NaiveDate>,
}

#[derive(Deserialize)]
struct AttendanceQuery {
    date: Option<String>,
    athlete_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct MarkIn {
    athlete_id: Uuid,
    present: bool,
    #[serde(default)]
    late: Option<bool>,
    #[serde(default)]
    excused: Option<bool>,
    #[serde(default)]
    note: Option<String>,
}

#[derive(Deserialize)]
struct AttendanceBody {
    date: String,
    marks: Vec<MarkIn>,
}

async fn list_attendance(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AttendanceQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let date = match query.date {
        Some(value) => validate::date(&value)?,
        None => rules::warsaw_now().date_naive(),
    };
    if let Some(athlete_id) = query.athlete_id {
        require_athlete(&state, &actor, athlete_id).await?;
        let rows = dbq!(
            fetch_all,
            pool & state.pool,
            (NaiveDate, bool, bool, bool),
            r#"select session_date, present, late, excused from attendance
               where athlete_id = $1 order by session_date desc limit 180"#,
            athlete_id
        )?;
        return Ok(Json(json!({
            "marks": rows.into_iter().map(|(session_date, present, late, excused)| json!({
                "date": session_date, "present": present, "late": late, "excused": excused
            })).collect::<Vec<_>>()
        })));
    }
    crate::access::require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            Option<bool>,
            Option<bool>,
            Option<bool>,
            Option<String>,
            String,
            bool
        ),
        r#"select a.user_id, u.display_name, att.present, att.late, att.excused, att.note, a.training_days,
                  exists(select 1 from plan_assignments pa where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as has_plan
           from athletes a
           join users u on u.id = a.user_id
           left join attendance att on att.athlete_id = a.user_id and att.session_date = $3
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2)
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id,
        date
    )?;
    let weekday = i32::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
    Ok(Json(json!({
        "date": date,
        "weekday": weekday,
        "marks": rows.into_iter().map(|(athlete_id, display_name, present, late, excused, note, training_days, has_plan)| {
            let training_day = training_days.split(',').any(|part| part.trim() == weekday.to_string());
            json!({
                "athlete_id": athlete_id,
                "display_name": display_name,
                "present": present,
                "late": late.unwrap_or(false),
                "excused": excused.unwrap_or(false),
                "note": note.unwrap_or_default(),
                "training_day": training_day || has_plan,
                "has_plan": has_plan,
            })
        }).collect::<Vec<_>>()
    })))
}

async fn mark_attendance(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<AttendanceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let date = validate::date(&body.date)?;
    for mark in &body.marks {
        require_athlete(&state, &actor, mark.athlete_id).await?;
        dbq!(
            execute,
            pool & state.pool,
            r#"insert into attendance (athlete_id, session_date, present, marked_by, late, excused, note)
               values ($1, $2, $3, $4, $5, $6, $7)
               on conflict (athlete_id, session_date) do update
               set present = excluded.present,
                   marked_by = excluded.marked_by,
                   late = excluded.late,
                   excused = excluded.excused,
                   note = excluded.note,
                   updated_at = now()"#,
            mark.athlete_id,
            date,
            mark.present,
            actor.id,
            mark.late.unwrap_or(false),
            mark.excused.unwrap_or(false),
            notes(mark.note.as_deref().unwrap_or(""))?
        )?;
        let _ = notify::evaluate(&state, mark.athlete_id).await;
    }
    Ok(Json(json!({"ok": true})))
}

async fn my_attendance(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, None).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool, bool, bool),
        "select session_date, present, late, excused from attendance where athlete_id = $1 order by session_date desc",
        athlete_id
    )?;
    let mut marks = HashMap::new();
    for (date, present, _, _) in &rows {
        marks.insert(*date, *present);
    }
    let today = rules::warsaw_now().date_naive();
    Ok(Json(json!({
        "streak": rules::attendance_streak(today, &marks),
        "full_week": rules::has_full_week(&marks),
        "marks": rows.into_iter().map(|(date, present, late, excused)| json!({
            "date": date, "present": present, "late": late, "excused": excused
        })).collect::<Vec<_>>(),
    })))
}

async fn dashboard(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AttendanceQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let date = match query.date {
        Some(value) => validate::date(&value)?,
        None => rules::warsaw_now().date_naive(),
    };
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        DashRow,
        r#"select a.user_id, u.display_name,
                  exists(select 1 from plan_assignments pa where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as has_plan,
                  (select count(*) from plan_items pi
                     join plan_assignments pa on pa.plan_id = pi.plan_id
                     where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as exercise_count,
                  exists(select 1 from workout_logs wl where wl.athlete_id = a.user_id and wl.session_date = $3) as logged,
                  att.present,
                  (select wl.wellbeing from workout_logs wl where wl.athlete_id = a.user_id and wl.session_date = $3 order by wl.created_at desc limit 1) as wellbeing
           from athletes a
           join users u on u.id = a.user_id
           left join attendance att on att.athlete_id = a.user_id and att.session_date = $3
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2)
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id,
        date
    )?;
    let weekday = i32::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
    Ok(Json(json!({
        "date": date,
        "weekday": weekday,
        "training_start": "15:00",
        "training_end": "18:00",
        "athletes": rows.into_iter().map(|row| json!({
            "athlete_id": row.user_id,
            "display_name": row.display_name,
            "has_plan": row.has_plan,
            "exercise_count": row.exercise_count,
            "logged": row.logged,
            "present": row.present,
            "wellbeing": row.wellbeing,
        })).collect::<Vec<_>>()
    })))
}

#[derive(sqlx::FromRow)]
struct DashRow {
    user_id: Uuid,
    display_name: String,
    has_plan: bool,
    exercise_count: i64,
    logged: bool,
    present: Option<bool>,
    wellbeing: Option<i16>,
}

async fn progress(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let weights = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, f64),
        "select recorded_on, weight_kg from body_weight_entries where athlete_id = $1 order by recorded_on",
        athlete_id
    )?;
    let records = dbq!(
        fetch_all,
        pool & state.pool,
        (String, NaiveDate, f64),
        r#"select lift, achieved_on, weight_kg from personal_records
           where athlete_id = $1 and archived_at is null order by achieved_on"#,
        athlete_id
    )?;
    let sessions = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, Option<i16>, Option<f64>),
        r#"select l.session_date, l.wellbeing,
                  sum(case when s.skipped or s.success = false then 0 else s.reps * s.weight_kg end) as volume
           from workout_logs l
           left join log_sets s on s.log_id = l.id
           where l.athlete_id = $1
           group by l.id, l.session_date, l.wellbeing
           order by l.session_date"#,
        athlete_id
    )?;
    Ok(Json(json!({
        "body_weight": weights.into_iter().map(|(date, kg)| json!({"date": date, "kg": kg})).collect::<Vec<_>>(),
        "records": records.into_iter().map(|(lift, date, kg)| json!({"lift": lift, "date": date, "kg": kg})).collect::<Vec<_>>(),
        "sessions": sessions.into_iter().map(|(date, wellbeing, volume)| json!({
            "date": date, "wellbeing": wellbeing, "volume_kg": volume.unwrap_or(0.0)
        })).collect::<Vec<_>>(),
    })))
}

async fn list_achievement_defs(
    State(state): State<AppState>,
    Ready(_actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AchDef,
        r#"select id, name, description, category, rule, active, sort_order
           from achievements order by sort_order"#
    )?;
    Ok(Json(json!({"achievements": rows})))
}

#[derive(Serialize, sqlx::FromRow)]
struct AchDef {
    id: Uuid,
    name: String,
    description: String,
    category: String,
    rule: sqlx::types::Json<serde_json::Value>,
    active: bool,
    sort_order: i32,
}

async fn my_achievements(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let id = resolve_athlete(&state, &actor, None).await?;
    achievement_view(&state, &actor, id).await
}

async fn athlete_achievements(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    achievement_view(&state, &actor, id).await
}

async fn achievement_view(
    state: &AppState,
    actor: &Actor,
    id: Uuid,
) -> Result<Json<serde_json::Value>, AppError> {
    require_athlete(state, actor, id).await?;
    let snap = notify::load_snapshot(state, id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            sqlx::types::Json<serde_json::Value>,
            Option<chrono::DateTime<chrono::Utc>>,
        ),
        r#"select a.id, a.name, a.description, a.category, a.rule, aa.earned_at
           from achievements a
           left join athlete_achievements aa
             on aa.achievement_id = a.id and aa.athlete_id = $1
           where a.active and a.archived_at is null
           order by a.sort_order"#,
        id
    )?;
    let achievements = rows
        .into_iter()
        .map(|(id, name, description, category, rule, earned_at)| {
            let parsed =
                serde_json::from_value::<crate::rules::AchievementRule>(rule.0.clone()).ok();
            let (current, target) = parsed
                .as_ref()
                .map(|item| rules::rule_progress(item, &snap))
                .unwrap_or((0.0, 1.0));
            json!({
                "id": id,
                "name": name,
                "description": description,
                "category": category,
                "earned": earned_at.is_some(),
                "earned_at": earned_at,
                "progress": current,
                "target": target,
            })
        })
        .collect::<Vec<_>>();
    Ok(Json(json!({ "achievements": achievements })))
}

async fn list_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        NoteRow,
        r#"select id, kind, title, body, read_at, created_at
           from notifications where user_id = $1
           order by created_at desc limit 50"#,
        actor.id
    )?;
    Ok(Json(json!({"notifications": rows})))
}

#[derive(Serialize, sqlx::FromRow)]
struct NoteRow {
    id: Uuid,
    kind: String,
    title: String,
    body: String,
    read_at: Option<chrono::DateTime<chrono::Utc>>,
    created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Deserialize)]
struct ReadBody {
    ids: Option<Vec<Uuid>>,
}

async fn read_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ReadBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if let Some(ids) = body.ids {
        for id in ids {
            dbq!(
                execute,
                pool & state.pool,
                r#"update notifications set read_at = now()
                   where user_id = $1 and id = $2 and read_at is null"#,
                actor.id,
                id
            )?;
        }
    } else {
        dbq!(
            execute,
            pool & state.pool,
            "update notifications set read_at = now() where user_id = $1 and read_at is null",
            actor.id
        )?;
    }
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
struct DeviceBody {
    token: String,
    platform: Option<String>,
}

async fn register_device(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<DeviceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let token = body.token.trim();
    if token.len() < 8 || token.len() > 4096 {
        return Err(AppError::validation("Niepoprawny token urządzenia".into()));
    }
    let platform = body.platform.unwrap_or_else(|| "android".into());
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into device_tokens (user_id, token, platform) values ($1, $2, $3)
           on conflict (token) do update set user_id = excluded.user_id, platform = excluded.platform"#,
        actor.id,
        token,
        platform
    )?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
struct WsQuery {
    access_token: Option<String>,
}

async fn ws_upgrade(
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(query): Query<WsQuery>,
    upgrade: WebSocketUpgrade,
) -> Result<impl IntoResponse, AppError> {
    let header_token = headers
        .get(axum::http::header::AUTHORIZATION)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.strip_prefix("Bearer "))
        .map(str::to_string);
    let token = query
        .access_token
        .or(header_token)
        .ok_or(AppError::Unauthorized)?;
    let actor = auth::authenticate(&state, &token).await?;
    if actor.must_change_password {
        return Err(AppError::PasswordChangeRequired);
    }
    let user_id = actor.id;
    Ok(upgrade.on_upgrade(move |socket| pump(socket, state, user_id)))
}

async fn pump(mut socket: WebSocket, state: AppState, user_id: Uuid) {
    let mut rx = state.ws.subscribe();
    loop {
        tokio::select! {
            incoming = rx.recv() => {
                match incoming {
                    Ok(event) if event.user_id == user_id => {
                        if socket.send(Message::Text(event.payload.into())).await.is_err() {
                            break;
                        }
                    }
                    Ok(_) => {}
                    Err(tokio::sync::broadcast::error::RecvError::Lagged(_)) => {}
                    Err(tokio::sync::broadcast::error::RecvError::Closed) => break,
                }
            }
            incoming = socket.recv() => {
                match incoming {
                    Some(Ok(Message::Ping(payload))) => {
                        if socket.send(Message::Pong(payload)).await.is_err() { break; }
                    }
                    Some(Ok(Message::Close(_))) | None => break,
                    _ => {}
                }
            }
        }
    }
}

async fn resolve_athlete(
    state: &AppState,
    actor: &Actor,
    requested: Option<Uuid>,
) -> Result<Uuid, AppError> {
    if let Some(preview) = actor.preview_as {
        require_athlete(state, actor, preview).await?;
        return Ok(preview);
    }
    match requested {
        Some(id) => {
            require_athlete(state, actor, id).await?;
            Ok(id)
        }
        None if actor.has_athlete_profile || !actor.is_staff() => Ok(actor.id),
        None => Err(AppError::validation("Wskaż zawodnika".into())),
    }
}

async fn current_prs(state: &AppState, athlete_id: Uuid) -> Result<HashMap<String, f64>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, Option<f64>),
        "select lift, max(weight_kg) from personal_records where athlete_id = $1 and archived_at is null group by lift",
        athlete_id
    )?;
    let mut map = HashMap::new();
    for (lift, weight) in rows {
        if let Some(weight) = weight {
            map.insert(lift, weight);
        }
    }
    Ok(map)
}

async fn latest_body(state: &AppState, athlete_id: Uuid) -> Result<Option<f64>, AppError> {
    let value = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select weight_kg from body_weight_entries
           where athlete_id = $1 order by recorded_on desc limit 1"#,
        athlete_id
    )?;
    Ok(value)
}

fn resolve_load(
    load_type: &str,
    load_value: f64,
    percent_basis: Option<&str>,
    record_lift: Option<&str>,
    prs: &HashMap<String, f64>,
) -> Option<f64> {
    if load_type == "kg" {
        return Some(rules::round2(load_value));
    }
    let basis = percent_basis.or(record_lift)?;
    let record = prs.get(basis)?;
    Some(rules::round_plate(record * load_value / 100.0))
}

async fn load_log(state: &AppState, id: Uuid) -> Result<LogDto, AppError> {
    let head = dbq!(
        fetch_optional,
        pool & state.pool,
        LogHead,
        r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes
           from workout_logs where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let sets = dbq!(
        fetch_all,
        pool & state.pool,
        SetRow,
        r#"select s.id, s.exercise_id, e.name as exercise_name, s.set_index, s.reps,
                  s.weight_kg, s.rpe, s.skipped, s.success, s.notes
           from log_sets s
           join exercises e on e.id = s.exercise_id
           where s.log_id = $1
           order by s.set_index"#,
        id
    )?;
    let comments = load_comments(state, id).await?;
    Ok(LogDto {
        id: head.id,
        athlete_id: head.athlete_id,
        date: head.session_date,
        assignment_id: head.assignment_id,
        wellbeing: head.wellbeing,
        notes: head.notes,
        sets: sets
            .into_iter()
            .map(|set| LogSetDto {
                id: set.id,
                exercise_id: set.exercise_id,
                exercise_name: set.exercise_name,
                set_index: set.set_index,
                reps: set.reps,
                weight_kg: set.weight_kg,
                rpe: set.rpe,
                skipped: set.skipped,
                success: set.success,
                notes: set.notes,
            })
            .collect(),
        comments,
    })
}

async fn load_comments(state: &AppState, log_id: Uuid) -> Result<Vec<CommentDto>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, chrono::DateTime<chrono::Utc>),
        r#"select c.id, u.display_name, c.body, c.created_at
           from workout_comments c
           join users u on u.id = c.author_id
           where c.log_id = $1
           order by c.created_at"#,
        log_id
    )?;
    Ok(rows
        .into_iter()
        .map(|(id, author_name, body, created_at)| CommentDto {
            id,
            author_name,
            body,
            created_at,
        })
        .collect())
}

#[derive(Deserialize)]
struct PatchRecord {
    weight_kg: Option<f64>,
    achieved_on: Option<String>,
}

#[derive(Deserialize)]
struct CommentBody {
    body: String,
}

#[derive(Deserialize)]
struct SearchQuery {
    q: Option<String>,
    from: Option<String>,
    to: Option<String>,
}

async fn patch_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchRecord>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    if row.1 == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = match body.weight_kg {
        Some(value) => {
            let weight = validate::kg(value, "Rekord")?;
            if weight <= 0.0 {
                return Err(AppError::validation(
                    "Rekord musi być liczbą większą od zera".into(),
                ));
            }
            Some(weight)
        }
        None => None,
    };
    let date = match body.achieved_on {
        Some(value) => Some(validate::date(&value)?),
        None => None,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update personal_records
           set weight_kg = coalesce($2, weight_kg),
               achieved_on = coalesce($3, achieved_on)
           where id = $1"#,
        id,
        weight,
        date
    )?;
    Ok(Json(json!({"ok": true})))
}

async fn archive_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    dbq!(
        execute,
        pool & state.pool,
        "update personal_records set archived_at = now() where id = $1",
        id
    )?;
    Ok(Json(json!({"ok": true})))
}

async fn restore_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    dbq!(
        execute,
        pool & state.pool,
        "update personal_records set archived_at = null where id = $1",
        id
    )?;
    Ok(Json(json!({"ok": true})))
}

async fn record_owner(state: &AppState, id: Uuid) -> Result<(Uuid, String), AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String),
        "select athlete_id, lift from personal_records where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)
}

async fn comment_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CommentBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let log = load_log(&state, id).await?;
    require_athlete(&state, &actor, log.athlete_id).await?;
    let text = notes(&body.body)?;
    if text.is_empty() {
        return Err(AppError::validation("Komentarz nie może być pusty".into()));
    }
    dbq!(
        execute,
        pool & state.pool,
        "insert into workout_comments (log_id, author_id, body) values ($1, $2, $3)",
        id,
        actor.id,
        text
    )?;
    notify::notify_user(
        &state,
        log.athlete_id,
        "comment",
        "Komentarz trenera",
        &text,
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}

async fn plan_preview(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let athlete = require_athlete(&state, &actor, id).await?;
    let now = rules::warsaw_now();
    let today = now.date_naive();
    let tomorrow = today + chrono::Duration::days(1);
    let visibility = rules::PlanVisibility::parse(&athlete.plan_visibility)
        .unwrap_or(rules::PlanVisibility::TodayAndTomorrowAfter18);
    let tomorrow_visible = rules::date_is_visible(visibility, now, tomorrow);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, String, String),
        r#"select pa.assigned_date, p.name, e.name
           from plan_assignments pa
           join plans p on p.id = pa.plan_id
           join plan_items pi on pi.plan_id = p.id
           join exercises e on e.id = pi.exercise_id
           where pa.athlete_id = $1 and pa.archived_at is null
             and pa.assigned_date in ($2, $3)
           order by pa.assigned_date, pi.sort_order"#,
        id,
        today,
        tomorrow
    )?;
    let mut today_items = Vec::new();
    let mut tomorrow_items = Vec::new();
    let mut today_plan = None;
    let mut tomorrow_plan = None;
    for (date, plan, exercise) in rows {
        if date == today {
            today_plan = Some(plan);
            today_items.push(exercise);
        } else {
            tomorrow_plan = Some(plan);
            tomorrow_items.push(exercise);
        }
    }
    Ok(Json(json!({
        "today": { "plan": today_plan, "exercises": today_items, "visible": true },
        "tomorrow": {
            "plan": tomorrow_plan,
            "exercises": tomorrow_items,
            "visible": tomorrow_visible,
        },
        "now": now.format("%H:%M").to_string(),
    })))
}

async fn search(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<SearchQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let raw = query.q.unwrap_or_default();
    let pattern = if raw.trim().is_empty() {
        None
    } else {
        Some(validate::like_contains(&raw))
    };
    let exercises = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select id, name from exercises
           where archived_at is null and ($1::text is null or name ilike $1 escape '\')
           order by name limit 8"#,
        pattern
    )?;
    let athletes = if actor.is_staff() {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String),
            r#"select a.user_id, u.display_name
               from athletes a
               join users u on u.id = a.user_id
               where u.archived_at is null and u.blocked = false
                 and ($1::bool or a.coach_id = $2)
                 and ($3::text is null or u.display_name ilike $3 escape '\' or u.login ilike $3 escape '\')
               order by u.display_name limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern
        )?
    } else {
        Vec::new()
    };
    let plans = if actor.is_staff() {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String),
            r#"select id, name from plans
               where archived_at is null and ($1::bool or coach_id = $2)
                 and ($3::text is null or name ilike $3 escape '\')
               order by name limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern
        )?
    } else {
        Vec::new()
    };
    let from = query.from.as_deref().map(validate::date).transpose()?;
    let to = query.to.as_deref().map(validate::date).transpose()?;
    let logs = if actor.is_staff() {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String, NaiveDate),
            r#"select l.id, u.display_name, l.session_date
               from workout_logs l
               join users u on u.id = l.athlete_id
               join athletes a on a.user_id = l.athlete_id
               where ($1::bool or a.coach_id = $2)
                 and ($3::text is null or u.display_name ilike $3 escape '\')
                 and ($4::date is null or l.session_date >= $4)
                 and ($5::date is null or l.session_date <= $5)
               order by l.session_date desc
               limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern,
            from,
            to
        )?
    } else {
        Vec::new()
    };
    Ok(Json(json!({
        "exercises": exercises.into_iter().map(|(id, name)| json!({"id": id, "name": name, "kind": "exercise"})).collect::<Vec<_>>(),
        "athletes": athletes.into_iter().map(|(id, name)| json!({"id": id, "name": name, "kind": "athlete"})).collect::<Vec<_>>(),
        "plans": plans.into_iter().map(|(id, name)| json!({"id": id, "name": name, "kind": "plan"})).collect::<Vec<_>>(),
        "logs": logs.into_iter().map(|(id, name, date)| json!({"id": id, "name": name, "date": date, "kind": "log"})).collect::<Vec<_>>(),
    })))
}

fn validate_set(set: &NewSet) -> Result<(), AppError> {
    if !(1..=80).contains(&set.set_index) || !(0..=100).contains(&set.reps) {
        return Err(AppError::validation(
            "Seria: numer 1–80, powtórzenia jako liczba całkowita 0–100".into(),
        ));
    }
    let weight = validate::kg(set.weight_kg, "Ciężar")?;
    if !set.skipped.unwrap_or(false) && weight <= 0.0 {
        return Err(AppError::validation(
            "Ciężar musi być liczbą większą od zera".into(),
        ));
    }
    if let Some(rpe) = set.rpe {
        if !(1.0..=10.0).contains(&rpe) {
            return Err(AppError::validation("RPE w skali 1–10".into()));
        }
    }
    Ok(())
}
