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

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/schedule", get(schedule))
        .route("/logs", get(list_logs).post(create_log))
        .route("/logs/{id}", get(get_log).delete(delete_log))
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

#[derive(Deserialize)]
struct ScheduleQuery {
    date: Option<String>,
    from: Option<String>,
    to: Option<String>,
    athlete_id: Option<Uuid>,
    as_athlete: Option<bool>,
    archived: Option<bool>,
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
    location_type: String,
    location_label: &'static str,
    location_name: String,
    session_type: String,
    session_type_label: &'static str,
    starts_at_time: Option<String>,
    source: String,
    confirmation_status: String,
    program_id: Option<Uuid>,
    program_week_no: Option<i32>,
    items: Vec<ItemOut>,
}

#[derive(Serialize, Clone)]
struct PreviousOut {
    date: NaiveDate,
    weight_kg: f64,
    reps: i32,
    rir: Option<f64>,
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
    /// Sekcja planu dnia: "warmup" albo "main".
    section: String,
    /// Ostatni zalogowany wynik tego ćwiczenia sprzed dziś (tryb skupienia).
    previous: Option<PreviousOut>,
}

#[derive(sqlx::FromRow)]
struct SchedRow {
    assignment_id: Uuid,
    assigned_date: NaiveDate,
    location_type: String,
    location_name: String,
    session_type: String,
    starts_at_time: Option<String>,
    source: String,
    confirmation_status: String,
    program_id: Option<Uuid>,
    program_week_no: Option<i32>,
    program_status: Option<String>,
    program_visibility: Option<String>,
    program_block_status: Option<String>,
    plan_id: Uuid,
    plan_name: String,
    plan_notes: String,
    item_id: Option<Uuid>,
    exercise_id: Option<Uuid>,
    exercise_name: Option<String>,
    category: Option<String>,
    sets: Option<i32>,
    reps: Option<i32>,
    load_type: Option<String>,
    load_value: Option<f64>,
    percent_basis: Option<String>,
    record_lift: Option<String>,
    source_name: Option<String>,
    source_lift: Option<String>,
    rest_seconds: Option<i32>,
    item_notes: Option<String>,
    section: Option<String>,
}

#[derive(Deserialize)]
struct NewSet {
    exercise_id: Uuid,
    set_index: i32,
    reps: i32,
    weight_kg: f64,
    rpe: Option<f64>,
    #[serde(default)]
    rir: Option<f64>,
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
    #[serde(default)]
    title: Option<String>,
    /// true = zapis całego treningu (web): serie spoza body znikają.
    /// false (aplikacja zawodnika, zapis per ćwiczenie i kolejka offline):
    /// podmieniamy tylko serie ćwiczeń obecnych w body, reszta zostaje —
    /// inaczej zapis drugiego ćwiczenia kasował pierwsze.
    #[serde(default)]
    replace_all_sets: bool,
    #[serde(flatten, default)]
    fields: SessionFields,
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
    title: String,
    location_type: String,
    location_label: &'static str,
    location_name: String,
    session_type: String,
    session_type_label: &'static str,
    starts_at_time: Option<String>,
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
    title: String,
    location_type: String,
    location_name: String,
    session_type: String,
    starts_at_time: Option<String>,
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
    // Widoczność zawodnika: plany trenera wg plan_visibility, sesje programu
    // wg widoczności programu (+14 dni / cały blok), własne zawsze.
    // Zapytanie idzie na pełny zakres, filtrowanie per sesja poniżej.
    let (vis_from, vis_to) = if restrict {
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        rules::visible_range(visibility, rules::warsaw_now())
    } else {
        (req_from, req_to)
    };
    let (from, to) = (req_from, req_to);
    // Pusty plan też jest sesją (LEFT JOIN), a zarchiwizowane plany
    // i ćwiczenia znikają, chyba że jawnie poproszono o archiwum.
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        SchedRow,
        r#"select pa.id as assignment_id, pa.assigned_date,
                  pa.location_type, pa.location_name, pa.session_type, pa.starts_at_time,
                  pa.source, pa.confirmation_status,
                  pa.program_id, pa.program_week_no,
                  pr.status as program_status, pr.visibility as program_visibility,
                  pb.status as program_block_status,
                  p.id as plan_id, p.name as plan_name,
                  p.notes as plan_notes, pi.id as item_id, e.id as exercise_id, e.name as exercise_name,
                  e.category, pi.sets, pi.reps, pi.load_type, pi.load_value, pi.percent_basis,
                  e.record_lift, src.name as source_name, src.record_lift as source_lift,
                  pi.rest_seconds, pi.notes as item_notes, pi.section
           from plan_assignments pa
           left join programs pr on pr.id = pa.program_id
           left join program_blocks pb on pb.id = pa.program_block_id
           join plans p on p.id = pa.plan_id
             and (($4::bool and p.archived_at is null) or ($5::bool and p.archived_at is not null))
           left join plan_items pi on pi.plan_id = p.id
           left join exercises e on e.id = pi.exercise_id
             and (($4::bool and e.archived_at is null) or ($5::bool and e.archived_at is not null))
           left join exercises src on src.id = pi.percent_exercise_id
           where pa.athlete_id = $1 and pa.assigned_date between $2 and $3
             and (($4::bool and pa.archived_at is null) or ($5::bool and pa.archived_at is not null))
           order by pa.assigned_date, pa.starts_at_time, pa.created_at, pi.sort_order"#,
        athlete_id,
        from,
        to,
        filter.show_active,
        filter.show_archived
    )?;
    let prs = current_prs(&state, athlete_id).await?;
    // Poprzedni wynik per ćwiczenie (najlepsza seria z ostatniego dnia
    // przed dziś) — jedno zapytanie zbiorcze, bez N+1.
    let previous_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, f64, i32, Option<f64>),
        r#"select ls.exercise_id, wl.session_date, ls.weight_kg, ls.reps, ls.rir
           from log_sets ls
           join workout_logs wl on wl.id = ls.log_id
           where wl.athlete_id = $1 and wl.session_date < $2
             and ls.skipped = false and ls.success = true and ls.reps >= 1
           order by wl.session_date desc, ls.weight_kg desc"#,
        athlete_id,
        today
    )?;
    let mut previous_by_exercise: HashMap<Uuid, PreviousOut> = HashMap::new();
    for (exercise_id, date, weight_kg, reps, rir) in previous_rows {
        previous_by_exercise
            .entry(exercise_id)
            .or_insert(PreviousOut {
                date,
                weight_kg,
                reps,
                rir,
            });
    }
    let rows: Vec<SchedRow> = if restrict {
        rows.into_iter()
            .filter(|row| {
                if row.source == "athlete" {
                    return true;
                }
                if row.program_id.is_some() {
                    return crate::programs::session_visible(
                        row.program_status.as_deref().unwrap_or("draft"),
                        row.program_block_status.as_deref(),
                        row.program_visibility.as_deref().unwrap_or("14_days"),
                        row.assigned_date,
                        today,
                    );
                }
                row.assigned_date >= vis_from && row.assigned_date <= vis_to
            })
            .collect()
    } else {
        rows
    };
    let mut sessions: Vec<SessionOut> = Vec::new();
    for row in rows {
        if sessions
            .last()
            .is_none_or(|session| session.assignment_id != row.assignment_id)
        {
            sessions.push(SessionOut {
                assignment_id: row.assignment_id,
                date: row.assigned_date,
                plan_id: row.plan_id,
                plan_name: row.plan_name,
                plan_notes: row.plan_notes,
                location_label: sessions::location_label(&row.location_type),
                location_type: row.location_type,
                location_name: row.location_name,
                session_type_label: sessions::session_type_label(&row.session_type),
                session_type: row.session_type,
                starts_at_time: row.starts_at_time,
                source: row.source,
                confirmation_status: row.confirmation_status,
                program_id: row.program_id,
                program_week_no: row.program_week_no,
                items: Vec::new(),
            });
        }
        let (Some(item_id), Some(exercise_id), Some(exercise_name), Some(category)) = (
            row.item_id,
            row.exercise_id,
            row.exercise_name,
            row.category,
        ) else {
            continue;
        };
        let load_type = row.load_type.unwrap_or_default();
        let load_value = row.load_value.unwrap_or_default();
        let resolved = resolve_load(
            &load_type,
            load_value,
            row.source_lift.as_deref().or(row.percent_basis.as_deref()),
            row.record_lift.as_deref(),
            &prs,
        );
        sessions
            .last_mut()
            .expect("sesja istnieje")
            .items
            .push(ItemOut {
                item_id,
                exercise_id,
                exercise_name,
                category,
                sets: row.sets.unwrap_or_default(),
                reps: row.reps.unwrap_or_default(),
                load_type,
                load_value,
                resolved_kg: resolved,
                rest_seconds: row.rest_seconds.unwrap_or_default(),
                notes: row.item_notes.unwrap_or_default(),
                source_name: row.source_name,
                section: row.section.unwrap_or_else(|| "main".to_string()),
                previous: previous_by_exercise.get(&exercise_id).cloned(),
            });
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
                "status": "ok",
                "log_id": written.log.id,
                "pr_candidates": written.pr_candidates,
                "achievements": written.achievements,
            })),
            // Błąd jednego wpisu nie blokuje reszty kolejki; kod mówi
            // klientowi, co dalej (np. assignment_gone = dosyłać jako
            // trening wolny, validation = wpis wymaga poprawki).
            Err(err) => results.push(json!({
                "client_id": client_id,
                "status": "error",
                "code": err.code(),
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
    // Idempotencja kolejki offline: ten sam client_id aktualizuje ten sam
    // wpis (ponowna wysyłka po utracie odpowiedzi nie dubluje treningu,
    // a poprawka serii przed synchronizacją nie ginie).
    let client_existing: Option<Uuid> = match body.client_id {
        Some(client_id) => dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from workout_logs where athlete_id = $1 and client_id = $2",
            athlete_id,
            client_id
        )?,
        None => None,
    };
    if let Some(wellbeing) = body.wellbeing {
        if !(1..=5).contains(&wellbeing) {
            return Err(AppError::validation("Samopoczucie w skali 1–5".into()));
        }
    }
    if body.sets.len() > 80 {
        return Err(AppError::validation("Za dużo serii".into()));
    }
    let log_notes = notes(body.notes.as_deref().unwrap_or(""))?;
    let log_title = match body.title.as_deref().map(str::trim) {
        Some(value) if !value.is_empty() => validate::trimmed(value, 2, 120, "Tytuł treningu")?,
        _ => String::new(),
    };
    let explicit_fields = body.fields.location_type.is_some()
        || body.fields.session_type.is_some()
        || body.fields.starts_at_time.is_some()
        || body.fields.location_name.is_some();
    let mut meta = sessions::validate(&body.fields)?;
    if let Some(assignment_id) = body.assignment_id {
        let assignment = dbq!(
            fetch_optional,
            pool & state.pool,
            (Uuid, String, String, String, Option<String>),
            r#"select athlete_id, location_type, location_name, session_type, starts_at_time
               from plan_assignments where id = $1"#,
            assignment_id
        )?;
        let Some((owner, location_type, location_name, session_type, starts_at_time)) = assignment
        else {
            // Trener usunął/zmienił plan, gdy wpis czekał offline:
            // klient dosyła serie jako trening wolny, nic nie ginie.
            return Err(AppError::AssignmentGone);
        };
        if owner != athlete_id {
            return Err(AppError::AssignmentGone);
        }
        if !explicit_fields {
            // Snapshot miejsca/typu/godziny z sesji planu.
            meta = sessions::SessionMeta {
                location_type,
                location_name,
                session_type,
                starts_at_time,
            };
        }
    }
    let mut tx = state.pool.begin().await?;
    let existing: Option<Uuid> = match (client_existing, body.assignment_id) {
        (Some(id), _) => Some(id),
        (None, Some(assignment_id)) => dbq!(
            scalar_opt,
            tx tx,
            r#"select id from workout_logs
               where athlete_id = $1 and session_date = $2 and assignment_id = $3
               order by created_at desc limit 1"#,
            athlete_id,
            date,
            assignment_id
        )?,
        (None, None) => None,
    };
    let log_id: Uuid = if let Some(existing) = existing {
        dbq!(
            execute,
            tx tx,
            r#"update workout_logs
               set wellbeing = $2, notes = $3, title = $4, location_type = $5,
                   location_name = $6, session_type = $7, starts_at_time = $8,
                   assignment_id = coalesce($9, assignment_id),
                   client_id = coalesce(client_id, $10)
               where id = $1"#,
            existing,
            body.wellbeing,
            &log_notes,
            &log_title,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time,
            body.assignment_id,
            body.client_id
        )?;
        if body.replace_all_sets {
            dbq!(execute, tx tx, "delete from log_sets where log_id = $1", existing)?;
        } else {
            // Zapis per ćwiczenie (aplikacja/kolejka offline): podmieniamy
            // tylko serie ćwiczeń z tego zapisu, pozostałe zostają.
            let mut seen: Vec<Uuid> = Vec::new();
            for set in &body.sets {
                if seen.contains(&set.exercise_id) {
                    continue;
                }
                seen.push(set.exercise_id);
                dbq!(
                    execute,
                    tx tx,
                    "delete from log_sets where log_id = $1 and exercise_id = $2",
                    existing,
                    set.exercise_id
                )?;
            }
        }
        existing
    } else {
        dbq!(
            scalar_one,
            tx tx,
            r#"insert into workout_logs
               (athlete_id, session_date, assignment_id, wellbeing, notes, client_id,
                title, location_type, location_name, session_type, starts_at_time)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11)
               returning id"#,
            athlete_id,
            date,
            body.assignment_id,
            body.wellbeing,
            &log_notes,
            body.client_id,
            &log_title,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time
        )?
    };

    let mut candidates: HashMap<String, Candidate> = HashMap::new();
    // Zawodnicy z nowym rekordem rwania/podrzutu z tego zapisu: sprawdzenie
    // rekordu klubu leci dopiero po commit transakcji (patrz niżej).
    let mut club_check_athletes: Vec<Uuid> = Vec::new();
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
               (log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, notes, confirm_record, success, rir)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11)
               returning id"#, log_id, set.exercise_id, set.set_index, set.reps, rules::round2(set.weight_kg), set.rpe, set.skipped.unwrap_or(false), notes(set.notes.as_deref().unwrap_or(""))?, set.confirm_record.unwrap_or(false) && success, success, set.rir.filter(|rir| (0.0..=10.0).contains(rir)))?;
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
            let promoted = records::promote_if_heavier(
                &mut tx,
                athlete_id,
                &lift,
                set.weight_kg,
                date,
                Some(set_id),
            )
            .await?;
            if promoted
                && matches!(lift.as_str(), "snatch" | "clean_and_jerk")
                && !club_check_athletes.contains(&athlete_id)
            {
                club_check_athletes.push(athlete_id);
            }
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
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        if existing.is_some() {
            "update"
        } else {
            "create"
        },
        "workout_log",
        Some(log_id),
        json!({"athlete_id": athlete_id, "date": date, "sets": body.sets.len()}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(state, athlete_id)
        .await
        .unwrap_or_else(|err| {
            tracing::error!(error = %err, "ocena osiągnięć");
            Vec::new()
        });
    for club_athlete_id in club_check_athletes {
        club_record_check_logged(state, club_athlete_id).await;
    }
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

/// Usuwa wpis dziennika (właściciel, jego trener albo superadmin).
/// Serie i komentarze znikają kaskadowo, rekordy z tego wpisu tracą
/// powiązanie z serią, a osiągnięcia zawodnika są przeliczane —
/// wpis TEST nie zawyża już statystyk ani medali.
async fn delete_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let log = load_log(&state, id).await?;
    require_athlete(&state, &actor, log.athlete_id).await?;
    let mut tx = state.pool.begin().await?;
    let deleted = dbq!(
        execute,
        tx tx,
        "delete from workout_logs where id = $1",
        id
    )?;
    if deleted.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "workout_log",
        Some(id),
        json!({"athlete_id": log.athlete_id, "date": log.date}),
    )
    .await?;
    tx.commit().await?;
    let revoked = notify::reevaluate(&state, log.athlete_id)
        .await
        .unwrap_or_else(|err| {
            tracing::error!(error = %err, "przeliczenie osiągnięć po usunięciu wpisu");
            0
        });
    Ok(Json(json!({"ok": true, "revoked_achievements": revoked})))
}

/// Sprawdzenie rekordu klubu po zapisie rekordu rwania/podrzutu. Błąd
/// sprawdzenia nigdy nie wywala zapisu rekordu — tylko log.
async fn club_record_check_logged(state: &AppState, athlete_id: Uuid) {
    if let Err(err) = notify::club_record_check(state, athlete_id).await {
        tracing::warn!(
            error = %err,
            athlete_id = %athlete_id,
            "sprawdzenie rekordu klubu nie wyszło"
        );
    }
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
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let history = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            f64,
            NaiveDate,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, lift, weight_kg, achieved_on, archived_at from personal_records
           where athlete_id = $1
             and (($2::bool and archived_at is null) or ($3::bool and archived_at is not null))
           order by achieved_on desc, created_at desc
           limit 200"#,
        athlete_id,
        filter.show_active,
        filter.show_archived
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
        "history": history.into_iter().map(|(id, lift, weight_kg, achieved_on, archived_at)| json!({
            "id": id, "lift": lift, "weight_kg": weight_kg, "achieved_on": achieved_on,
            "archived": archived_at.is_some()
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
    let club_check = is_pr && matches!(lift.as_str(), "snatch" | "clean_and_jerk");
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "personal_record",
        Some(athlete_id),
        json!({"lift": lift, "weight_kg": weight, "achieved_on": date, "is_pr": is_pr}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(&state, athlete_id)
        .await
        .unwrap_or_default();
    if club_check {
        club_record_check_logged(&state, athlete_id).await;
    }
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
    if !saved {
        return Err(AppError::validation("To nie jest nowy rekord".into()));
    }
    let club_check = matches!(lift.as_str(), "snatch" | "clean_and_jerk");
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "confirm",
        "personal_record",
        Some(row.athlete_id),
        json!({"lift": lift, "weight_kg": row.weight_kg, "log_set_id": row.id}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(&state, row.athlete_id)
        .await
        .unwrap_or_default();
    if club_check {
        club_record_check_logged(&state, row.athlete_id).await;
    }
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
    let target: Option<Option<f64>> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select target_weight_kg from athletes where user_id = $1",
        athlete_id
    )?;
    Ok(Json(json!({
        "entries": rows.into_iter().map(|(recorded_on, weight_kg)| json!({
            "recorded_on": recorded_on, "weight_kg": weight_kg
        })).collect::<Vec<_>>(),
        "target_weight_kg": target.flatten()
    })))
}

#[derive(Deserialize)]
struct WeightTargetBody {
    athlete_id: Option<Uuid>,
    /// null czyści cel masy.
    target_weight_kg: Option<f64>,
}

async fn set_weight_target(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<WeightTargetBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let target = match body.target_weight_kg {
        Some(kg) => Some(validate::body_kg(kg)?),
        None => None,
    };
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update athletes set target_weight_kg = $2, updated_at = now() where user_id = $1",
        athlete_id,
        target
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "body_weight_target",
        Some(athlete_id),
        json!({ "target_weight_kg": target }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({ "ok": true, "target_weight_kg": target })))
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
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"insert into body_weight_entries (athlete_id, weight_kg, recorded_on)
           values ($1, $2, $3)
           on conflict (athlete_id, recorded_on) do update set weight_kg = excluded.weight_kg"#,
        athlete_id,
        weight,
        date
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "upsert",
        "body_weight",
        Some(athlete_id),
        json!({"weight_kg": weight, "recorded_on": date}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(&state, athlete_id)
        .await
        .unwrap_or_default();
    Ok(Json(json!({"ok": true, "achievements": achievements})))
}

#[derive(Deserialize)]
struct WeightQuery {
    athlete_id: Option<Uuid>,
    recorded_on: String,
}

async fn delete_weight(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<WeightQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let date = validate::date(&query.recorded_on)?;
    let mut tx = state.pool.begin().await?;
    let result = dbq!(
        execute,
        tx tx,
        "delete from body_weight_entries where athlete_id = $1 and recorded_on = $2",
        athlete_id,
        date
    )?;
    if result.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "body_weight",
        Some(athlete_id),
        json!({"recorded_on": date}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

async fn ranking(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<RankQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    // Podgląd jako zawodnik = ranking widziany oczami tego zawodnika
    // (jego grupa), nie zakres trenera.
    let athlete_mode = !actor.is_staff() || actor.preview_as.is_some();
    let group_filter = if athlete_mode {
        let athlete = require_athlete(&state, &actor, actor.effective_id()).await?;
        athlete.group_id
    } else {
        query.group_id
    };
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        RankSql,
        r#"select a.user_id, u.display_name, u.sex, a.group_id, g.name as group_name,
                  a.weight_category, a.birth_date, a.coach_id, a.club_id
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           where u.blocked = false and u.archived_at is null
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($3::uuid is null or a.group_id = $3)
             and (not $4::bool or $3::uuid is not null or a.user_id = $5)"#,
        actor.is_superadmin() || athlete_mode,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    // Batch zamiast N+1: rekordy i najnowsza masa dla wszystkich zawodników
    // z rankingu w dwóch zapytaniach zbiorczych (ten sam zakres widoczności
    // co główne zapytanie), potem tylko lookupy w pamięci.
    let scope_all = actor.is_superadmin() || athlete_mode;
    let pr_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           join users u on u.id = a.user_id
           where pr.archived_at is null and u.blocked = false and u.archived_at is null
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($3::uuid is null or a.group_id = $3)
             and (not $4::bool or $3::uuid is not null or a.user_id = $5)
           group by pr.athlete_id, pr.lift"#,
        scope_all,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    let mut prs_by_athlete: HashMap<Uuid, HashMap<String, f64>> = HashMap::new();
    for (athlete_id, lift, weight) in pr_rows {
        if let Some(weight) = weight {
            prs_by_athlete
                .entry(athlete_id)
                .or_default()
                .insert(lift, weight);
        }
    }
    let body_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, f64),
        r#"select bw.athlete_id, bw.weight_kg
           from body_weight_entries bw
           join athletes a on a.user_id = bw.athlete_id
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($3::uuid is null or a.group_id = $3)
             and (not $4::bool or $3::uuid is not null or a.user_id = $5)
           order by bw.athlete_id, bw.recorded_on desc"#,
        scope_all,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    let mut body_by_athlete: HashMap<Uuid, f64> = HashMap::new();
    for (athlete_id, weight) in body_rows {
        // Pierwszy wpis per zawodnik = najnowszy (sortowanie malejące).
        body_by_athlete.entry(athlete_id).or_insert(weight);
    }
    let empty_prs: HashMap<String, f64> = HashMap::new();
    let mut ranked = Vec::new();
    for row in rows {
        // Te same reguły co require_athlete/can_see_athlete, ale bez zapytania
        // per wiersz: trener widzi swoich, admin klubu zawodników klubu.
        if !athlete_mode && !actor.is_superadmin() && actor.is_staff() {
            let visible = (actor.role == "coach" && row.coach_id == Some(actor.id))
                || actor.is_club_admin(row.club_id)
                || row.user_id == actor.id;
            if !visible {
                continue;
            }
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
        let prs = prs_by_athlete.get(&row.user_id).unwrap_or(&empty_prs);
        let body = body_by_athlete.get(&row.user_id).copied();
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
    coach_id: Option<Uuid>,
    club_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct AttendanceQuery {
    date: Option<String>,
    athlete_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct MarkIn {
    athlete_id: Uuid,
    /// Oznaczenie per sesja (przypisanie planu); brak = oznaczenie dzienne
    /// jak dotychczas (wsteczna zgodność).
    #[serde(default)]
    assignment_id: Option<Uuid>,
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
    // Podgląd jako zawodnik pokazuje obecność tego zawodnika.
    let athlete_filter = actor.preview_as.or(query.athlete_id);
    if let Some(athlete_id) = athlete_filter {
        require_athlete(&state, &actor, athlete_id).await?;
        let rows = dbq!(
            fetch_all,
            pool & state.pool,
            (NaiveDate, bool, bool, bool, String, Option<Uuid>, String),
            r#"select session_date, present, late, excused, note, assignment_id, location_type
               from attendance
               where athlete_id = $1 order by session_date desc"#,
            athlete_id
        )?;
        let marks: Vec<(NaiveDate, bool, bool, bool)> = rows
            .iter()
            .map(|(date, present, late, excused, _, _, _)| (*date, *present, *late, *excused))
            .collect();
        let summary = rules::attendance_summary(rules::warsaw_now().date_naive(), &marks);
        return Ok(Json(json!({
            "athlete_id": athlete_id,
            "summary": summary,
            "stats": summary,
            "marks": rows.into_iter().map(|(session_date, present, late, excused, note, assignment_id, location_type)| json!({
                "date": session_date, "present": present, "late": late, "excused": excused,
                "note": note, "assignment_id": assignment_id,
                "location_type": location_type,
                "location_label": sessions::location_label(&location_type),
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
                  exists(select 1 from plan_assignments pa
                           join plans p on p.id = pa.plan_id and p.archived_at is null
                          where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as has_plan
           from athletes a
           join users u on u.id = a.user_id
           left join attendance att on att.athlete_id = a.user_id and att.session_date = $3
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id,
        date
    )?;
    // Statystyki per zawodnik z całej historii, jednym zapytaniem.
    let history = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, bool, bool, bool),
        r#"select att.athlete_id, att.session_date, att.present, att.late, att.excused
           from attendance att
           join athletes a on a.user_id = att.athlete_id
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut by_athlete: HashMap<Uuid, Vec<(NaiveDate, bool, bool, bool)>> = HashMap::new();
    for (athlete_id, session_date, present, late, excused) in history {
        by_athlete
            .entry(athlete_id)
            .or_default()
            .push((session_date, present, late, excused));
    }
    let today = rules::warsaw_now().date_naive();
    let weekday = i32::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
    Ok(Json(json!({
        "date": date,
        "weekday": weekday,
        "marks": rows.into_iter().map(|(athlete_id, display_name, present, late, excused, note, training_days, has_plan)| {
            let training_day = training_days.split(',').any(|part| part.trim() == weekday.to_string());
            let summary = rules::attendance_summary(
                today,
                by_athlete.get(&athlete_id).map(Vec::as_slice).unwrap_or(&[]),
            );
            json!({
                "athlete_id": athlete_id,
                "display_name": display_name,
                "present": present,
                "late": late.unwrap_or(false),
                "excused": excused.unwrap_or(false),
                "note": note.unwrap_or_default(),
                "training_day": training_day || has_plan,
                "has_plan": has_plan,
                "summary": summary,
                "stats": summary,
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
    if body.marks.len() > 200 {
        return Err(AppError::validation("Za dużo oznaczeń naraz".into()));
    }
    // Walidacja i uprawnienia przed zapisem; potem jedna transakcja.
    let mut prepared = Vec::with_capacity(body.marks.len());
    for mark in &body.marks {
        require_athlete(&state, &actor, mark.athlete_id).await?;
        // Sesja musi należeć do zawodnika; snapshot miejsca z przypisania.
        let location_type = match mark.assignment_id {
            Some(assignment_id) => {
                let row = dbq!(
                    fetch_optional,
                    pool & state.pool,
                    (Uuid, String),
                    "select athlete_id, location_type from plan_assignments where id = $1",
                    assignment_id
                )?;
                match row {
                    Some((owner, location)) if owner == mark.athlete_id => location,
                    _ => return Err(AppError::NotFound),
                }
            }
            None => "club".to_string(),
        };
        prepared.push((
            mark.athlete_id,
            mark.assignment_id,
            location_type,
            mark.present,
            mark.late.unwrap_or(false),
            mark.excused.unwrap_or(false),
            notes(mark.note.as_deref().unwrap_or(""))?,
        ));
    }
    let mut tx = state.pool.begin().await?;
    for (athlete_id, assignment_id, location_type, present, late, excused, note) in &prepared {
        // Dwa tryby upsertu: per sesja (assignment_id) albo dzienny (null).
        // Indeksy częściowe attendance_assignment_idx / attendance_day_idx.
        if assignment_id.is_some() {
            dbq!(
                execute,
                tx tx,
                r#"insert into attendance
                   (athlete_id, session_date, assignment_id, location_type,
                    present, marked_by, late, excused, note)
                   values ($1, $2, $3, $4, $5, $6, $7, $8, $9)
                   on conflict (athlete_id, assignment_id) where assignment_id is not null
                   do update
                   set present = excluded.present,
                       marked_by = excluded.marked_by,
                       late = excluded.late,
                       excused = excluded.excused,
                       note = excluded.note,
                       location_type = excluded.location_type,
                       session_date = excluded.session_date,
                       updated_at = now()"#,
                athlete_id,
                date,
                assignment_id,
                location_type,
                present,
                actor.id,
                late,
                excused,
                note
            )?;
        } else {
            dbq!(
                execute,
                tx tx,
                r#"insert into attendance
                   (athlete_id, session_date, assignment_id, location_type,
                    present, marked_by, late, excused, note)
                   values ($1, $2, null, $3, $4, $5, $6, $7, $8)
                   on conflict (athlete_id, session_date) where assignment_id is null
                   do update
                   set present = excluded.present,
                       marked_by = excluded.marked_by,
                       late = excluded.late,
                       excused = excluded.excused,
                       note = excluded.note,
                       updated_at = now()"#,
                athlete_id,
                date,
                location_type,
                present,
                actor.id,
                late,
                excused,
                note
            )?;
        }
        crate::access::audit_tx(
            &mut tx,
            actor.id,
            "mark",
            "attendance",
            Some(*athlete_id),
            json!({
                "date": date, "present": present, "late": late, "excused": excused,
                "assignment_id": assignment_id, "location_type": location_type,
            }),
        )
        .await?;
    }
    tx.commit().await?;
    for (athlete_id, ..) in &prepared {
        let _ = notify::evaluate(&state, *athlete_id).await;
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
        (NaiveDate, bool, bool, bool, String, Option<Uuid>, String),
        r#"select session_date, present, late, excused, note, assignment_id, location_type
           from attendance where athlete_id = $1 order by session_date desc"#,
        athlete_id
    )?;
    let marks: Vec<(NaiveDate, bool, bool, bool)> = rows
        .iter()
        .map(|(date, present, late, excused, _, _, _)| (*date, *present, *late, *excused))
        .collect();
    let summary = rules::attendance_summary(rules::warsaw_now().date_naive(), &marks);
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "streak": summary.streak,
        "full_week": summary.full_week,
        "summary": summary,
        "stats": summary,
        "marks": rows.into_iter().map(|(date, present, late, excused, note, assignment_id, location_type)| json!({
            "date": date, "present": present, "late": late, "excused": excused, "note": note,
            "assignment_id": assignment_id, "location_type": location_type,
            "location_label": sessions::location_label(&location_type),
        })).collect::<Vec<_>>(),
    })))
}

/// Tygodniowe podsumowania zalogowanego trenera (najnowsze 8). Superadmin
/// widzi własne podsumowania (zawodnicy z `coach_id` = on), nie cudze.
async fn coach_weekly_summary(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, String, chrono::DateTime<chrono::Utc>),
        r#"select week_start, summary, created_at
           from weekly_summaries
           where coach_id = $1
           order by week_start desc
           limit 8"#,
        actor.id
    )?;
    Ok(Json(json!({
        "summaries": rows.into_iter().map(|(week_start, summary, created_at)| json!({
            "week_start": week_start,
            "summary": summary,
            "created_at": created_at,
        })).collect::<Vec<_>>(),
    })))
}

/// Endpointy trenerskie: staff (coach/superadmin) albo admin klubu
/// (club_admin może mieć rolę athlete, więc samo `require_staff` nie
/// wystarcza). Podgląd jako zawodnik nie działa w imieniu trenera.
fn require_coach_staff(actor: &Actor) -> Result<(), AppError> {
    if actor.preview_as.is_none() && (actor.is_staff() || actor.is_club_admin_any()) {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

#[derive(Deserialize)]
struct MutedBody {
    muted: bool,
}

/// Wyciszenie/odciszenie zawodnika przez zalogowanego trenera.
/// `muted=true` dopisuje wiersz w `muted_athletes` (idempotentnie),
/// `false` kasuje go. Zawodnik musi być widoczny dla aktora
/// (cudzy wygląda jak brak zasobu).
async fn set_muted_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(athlete_id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<MutedBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_coach_staff(&actor)?;
    require_athlete(&state, &actor, athlete_id).await?;
    let mut tx = state.pool.begin().await?;
    if body.muted {
        dbq!(
            execute,
            tx tx,
            "insert into muted_athletes (coach_id, athlete_id) values ($1, $2) on conflict do nothing",
            actor.id,
            athlete_id
        )?;
    } else {
        dbq!(
            execute,
            tx tx,
            "delete from muted_athletes where coach_id = $1 and athlete_id = $2",
            actor.id,
            athlete_id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        if body.muted { "create" } else { "delete" },
        "muted_athlete",
        Some(athlete_id),
        json!({"muted": body.muted}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"athlete_id": athlete_id, "muted": body.muted})))
}

/// Zawodnicy wyciszeni przez zalogowanego trenera.
async fn list_muted_athletes(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_coach_staff(&actor)?;
    let athlete_ids: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select athlete_id from muted_athletes where coach_id = $1 order by created_at, athlete_id",
        actor.id
    )?;
    Ok(Json(json!({"athlete_ids": athlete_ids})))
}

/// Suma punktów Sinclaira drużyny trenera: zawodnicy z `coach_id` =
/// aktor, a dla admina klubu także zawodnicy jego klubu (superadmin
/// też tylko swoi + klub, nie cała platforma). W `rows` tylko
/// sklasyfikowani (rwanie + podrzut + masa ciała + płeć), malejąco
/// po Sinclairze; zapytania zbiorcze jak w `ranking()`.
async fn team_sinclair(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_coach_staff(&actor)?;
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<String>),
        r#"select a.user_id, u.display_name, u.sex
           from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and (a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by u.display_name, a.user_id"#,
        actor.id
    )?;
    let pr_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           join users u on u.id = a.user_id
           where pr.archived_at is null and u.blocked = false and u.archived_at is null
             and pr.lift in ('snatch', 'clean_and_jerk')
             and (a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by pr.athlete_id, pr.lift"#,
        actor.id
    )?;
    let mut prs_by_athlete: HashMap<Uuid, HashMap<String, f64>> = HashMap::new();
    for (athlete_id, lift, weight) in pr_rows {
        if let Some(weight) = weight {
            prs_by_athlete
                .entry(athlete_id)
                .or_default()
                .insert(lift, weight);
        }
    }
    let body_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, f64),
        r#"select bw.athlete_id, bw.weight_kg
           from body_weight_entries bw
           join athletes a on a.user_id = bw.athlete_id
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and (a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by bw.athlete_id, bw.recorded_on desc, bw.created_at desc"#,
        actor.id
    )?;
    let mut body_by_athlete: HashMap<Uuid, f64> = HashMap::new();
    for (athlete_id, weight) in body_rows {
        // Pierwszy wpis per zawodnik = najnowszy (sortowanie malejące).
        body_by_athlete.entry(athlete_id).or_insert(weight);
    }

    let athletes_count = athletes.len();
    let mut rows = Vec::new();
    for (athlete_id, display_name, sex) in athletes {
        let Some(prs) = prs_by_athlete.get(&athlete_id) else {
            continue;
        };
        let Some(total) = prs
            .get("snatch")
            .copied()
            .zip(prs.get("clean_and_jerk").copied())
            .map(|(a, b)| rules::round2(a + b))
        else {
            continue;
        };
        let Some(body_weight_kg) = body_by_athlete.get(&athlete_id).copied() else {
            continue;
        };
        let Some(sex) = sex.as_deref().and_then(Sex::parse) else {
            continue;
        };
        rows.push(json!({
            "athlete_id": athlete_id,
            "display_name": display_name,
            "sinclair": rules::sinclair_total(total, body_weight_kg, sex),
            "total": total,
            "body_weight_kg": body_weight_kg,
        }));
    }
    rows.sort_by(|a, b| {
        let left = a.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        let right = b.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        right
            .partial_cmp(&left)
            .unwrap_or(std::cmp::Ordering::Equal)
            .then_with(|| {
                a.get("display_name")
                    .and_then(|v| v.as_str())
                    .cmp(&b.get("display_name").and_then(|v| v.as_str()))
            })
    });
    let total_sinclair = rules::round2(
        rows.iter()
            .filter_map(|row| row.get("sinclair").and_then(|v| v.as_f64()))
            .sum(),
    );
    Ok(Json(json!({
        "total_sinclair": total_sinclair,
        "classified_count": rows.len(),
        "athletes_count": athletes_count,
        "rows": rows,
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
                  exists(select 1 from plan_assignments pa
                           join plans p on p.id = pa.plan_id and p.archived_at is null
                          where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as has_plan,
                  (select count(*) from plan_items pi
                     join plan_assignments pa on pa.plan_id = pi.plan_id
                     join plans p on p.id = pa.plan_id and p.archived_at is null
                     join exercises e on e.id = pi.exercise_id and e.archived_at is null
                     where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as exercise_count,
                  exists(select 1 from workout_logs wl where wl.athlete_id = a.user_id and wl.session_date = $3) as logged,
                  att.present,
                  (select wl.wellbeing from workout_logs wl where wl.athlete_id = a.user_id and wl.session_date = $3 order by wl.created_at desc limit 1) as wellbeing,
                  coalesce((select sum(pi.sets) from plan_items pi
                     join plan_assignments pa on pa.plan_id = pi.plan_id
                     join plans p on p.id = pa.plan_id and p.archived_at is null
                     join exercises e on e.id = pi.exercise_id and e.archived_at is null
                     where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null), 0) as sets_planned,
                  (select count(*) from log_sets ls
                     join workout_logs wl on wl.id = ls.log_id
                     where wl.athlete_id = a.user_id and wl.session_date = $3 and not ls.skipped) as sets_done,
                  coalesce((select sum(ls.reps * ls.weight_kg) from log_sets ls
                     join workout_logs wl on wl.id = ls.log_id
                     where wl.athlete_id = a.user_id and wl.session_date = $3
                       and not ls.skipped and ls.success), 0.0) as volume_kg
           from athletes a
           join users u on u.id = a.user_id
           left join attendance att on att.athlete_id = a.user_id and att.session_date = $3
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($4::uuid is null or a.user_id = $4)
           order by u.display_name"#,
        actor.is_superadmin() || actor.preview_as.is_some(),
        actor.id,
        date,
        actor.preview_as
    )?;
    // Obciążenie tygodnia (7 dni do wybranej daty) per zawodnik i drużyny.
    let week_from = date - chrono::Duration::days(6);
    let load_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, f64),
        r#"select wl.athlete_id, wl.session_date,
                  coalesce(sum(case when ls.skipped or not ls.success then 0
                                    else ls.reps * ls.weight_kg end), 0.0)
           from workout_logs wl
           left join log_sets ls on ls.log_id = wl.id
           join athletes a on a.user_id = wl.athlete_id
           where wl.session_date between $1 and $2
             and ($3::bool or a.coach_id = $4 or exists (select 1 from club_members cm where cm.user_id = $4 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($5::uuid is null or wl.athlete_id = $5)
           group by wl.athlete_id, wl.session_date"#,
        week_from,
        date,
        actor.is_superadmin() || actor.preview_as.is_some(),
        actor.id,
        actor.preview_as
    )?;
    let mut week_load: HashMap<Uuid, Vec<serde_json::Value>> = HashMap::new();
    let mut team_week: HashMap<NaiveDate, f64> = HashMap::new();
    for offset in 0..7 {
        let day = week_from + chrono::Duration::days(offset);
        team_week.insert(day, 0.0);
    }
    for (_athlete_id, day, volume) in &load_rows {
        *team_week.entry(*day).or_default() += volume;
    }
    // Lookup (zawodnik, dzień) -> obciążenie zamiast skanowania load_rows
    // dla każdego zawodnika i dnia.
    let mut load_by_day: HashMap<(Uuid, NaiveDate), f64> = HashMap::new();
    for (athlete_id, day, volume) in &load_rows {
        *load_by_day.entry((*athlete_id, *day)).or_default() += volume;
    }
    for row in &rows {
        let days = (0..7)
            .map(|offset| {
                let day = week_from + chrono::Duration::days(offset);
                let volume = load_by_day.get(&(row.user_id, day)).copied().unwrap_or(0.0);
                json!({"date": day, "volume_kg": rules::round2(volume)})
            })
            .collect::<Vec<_>>();
        week_load.insert(row.user_id, days);
    }
    let weekday = i32::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
    let statuses: Vec<&str> = rows
        .iter()
        .map(|row| {
            athlete_status(
                row.has_plan,
                row.present,
                row.logged,
                row.sets_planned,
                row.sets_done,
            )
        })
        .collect();
    Ok(Json(json!({
        "date": date,
        "weekday": weekday,
        "training_start": "15:00",
        "training_end": "18:00",
        "now": rules::warsaw_now().format("%H:%M").to_string(),
        "summary": {
            "total": rows.len(),
            "not_started": statuses.iter().filter(|s| **s == "not_started").count(),
            "in_progress": statuses.iter().filter(|s| **s == "in_progress").count(),
            "finished": statuses.iter().filter(|s| **s == "finished").count(),
            "absent": statuses.iter().filter(|s| **s == "absent").count(),
        },
        "team_week_load": (0..7).map(|offset| {
            let day = week_from + chrono::Duration::days(offset);
            json!({"date": day, "volume_kg": rules::round2(team_week.get(&day).copied().unwrap_or(0.0))})
        }).collect::<Vec<_>>(),
        "athletes": rows.into_iter().zip(statuses).map(|(row, status)| json!({
            "athlete_id": row.user_id,
            "display_name": row.display_name,
            "has_plan": row.has_plan,
            "exercise_count": row.exercise_count,
            "logged": row.logged,
            "present": row.present,
            "wellbeing": row.wellbeing,
            "status": status,
            "sets_planned": row.sets_planned,
            "sets_done": row.sets_done,
            "volume_kg": rules::round2(row.volume_kg),
            "week_load": week_load.remove(&row.user_id).unwrap_or_default(),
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
    sets_planned: i64,
    sets_done: i64,
    volume_kg: f64,
}

/// Status zawodnika na dziś z planu, obecności i dziennika.
fn athlete_status(
    has_plan: bool,
    present: Option<bool>,
    logged: bool,
    sets_planned: i64,
    sets_done: i64,
) -> &'static str {
    if present == Some(false) {
        return "absent";
    }
    if logged && sets_planned > 0 && sets_done >= sets_planned {
        return "finished";
    }
    if logged {
        return "in_progress";
    }
    if has_plan {
        return "not_started";
    }
    "no_plan"
}

async fn progress(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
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
    // Historia dwuboju/Sinclair do wykresu formy (aplikacje zawodnika i trenera).
    let sinclair_history = rules::sinclair_history(
        &records,
        &weights,
        athlete.sex.as_deref().and_then(Sex::parse),
    );
    // Heatmapa obecności: ostatnie ~26 tygodni oznaczeń.
    let since = rules::warsaw_now().date_naive() - chrono::Duration::days(182);
    let marks = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool, bool, bool),
        r#"select session_date, present, late, excused from attendance
           where athlete_id = $1 and session_date >= $2 order by session_date"#,
        athlete_id,
        since
    )?;
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "body_weight": weights.into_iter().map(|(date, kg)| json!({"date": date, "kg": kg})).collect::<Vec<_>>(),
        "records": records.into_iter().map(|(lift, date, kg)| json!({"lift": lift, "date": date, "kg": kg})).collect::<Vec<_>>(),
        "sessions": sessions.into_iter().map(|(date, wellbeing, volume)| json!({
            "date": date, "wellbeing": wellbeing, "volume_kg": volume.unwrap_or(0.0)
        })).collect::<Vec<_>>(),
        "sinclair_history": sinclair_history,
        "attendance": marks.into_iter().map(|(date, present, late, excused)| json!({
            "date": date, "present": present, "late": late, "excused": excused
        })).collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
struct AchDefQuery {
    archived: Option<bool>,
    include_archived: Option<bool>,
}

async fn list_achievement_defs(
    State(state): State<AppState>,
    Ready(_actor): Ready,
    Query(query): Query<AchDefQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AchDef,
        r#"select id, name, description, category, rule, active, sort_order,
                  archived_at is not null as archived
           from achievements
           where (($1::bool and archived_at is null) or ($2::bool and archived_at is not null))
             and (active or $2::bool)
           order by sort_order"#,
        filter.show_active,
        filter.show_archived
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
    archived: bool,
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

/// Filtr skrzynki roli: `audience` albo aliasy `role` / `app`
/// (athlete = skrzynka zawodnika, coach/trainer = skrzynka trenera).
#[derive(Deserialize)]
struct AudienceQuery {
    audience: Option<String>,
    role: Option<String>,
    app: Option<String>,
}

impl AudienceQuery {
    fn resolve(&self) -> Result<Option<&'static str>, AppError> {
        resolve_audience([
            self.audience.as_deref(),
            self.role.as_deref(),
            self.app.as_deref(),
        ])
    }
}

fn resolve_audience<'a>(
    values: impl IntoIterator<Item = Option<&'a str>>,
) -> Result<Option<&'static str>, AppError> {
    let mut resolved: Option<&'static str> = None;
    for value in values.into_iter().flatten() {
        let parsed = match value.trim().to_ascii_lowercase().as_str() {
            "athlete" => "athlete",
            "coach" | "trainer" => "coach",
            _ => {
                return Err(AppError::validation(
                    "Nieznana skrzynka powiadomień: użyj athlete albo coach".into(),
                ));
            }
        };
        match resolved {
            None => resolved = Some(parsed),
            Some(previous) if previous != parsed => {
                return Err(AppError::validation(
                    "Sprzeczne filtry skrzynki powiadomień".into(),
                ));
            }
            _ => {}
        }
    }
    Ok(resolved)
}

async fn list_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AudienceQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let audience = query.resolve()?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        NoteRow,
        r#"select id, kind, audience, title, body, entity_type, entity_id, deep_link, read_at, created_at
           from notifications
           where user_id = $1 and deleted_at is null
             and ($2::text is null or audience = $2)
           order by created_at desc limit 100"#,
        actor.effective_id(),
        audience
    )?;
    // Nieprzeczytane per rola zawsze dla obu skrzynek (badge aplikacji
    // zawodnika i trenera), niezależnie od filtra listy.
    let unread_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64),
        r#"select audience, count(*) from notifications
           where user_id = $1 and deleted_at is null and read_at is null
           group by audience"#,
        actor.effective_id()
    )?;
    let mut unread_athlete = 0_i64;
    let mut unread_coach = 0_i64;
    for (row_audience, count) in unread_rows {
        match row_audience.as_str() {
            "athlete" => unread_athlete = count,
            _ => unread_coach += count,
        }
    }
    Ok(Json(json!({
        "notifications": rows,
        "unread": {
            "athlete": unread_athlete,
            "coach": unread_coach,
            "total": unread_athlete + unread_coach,
        },
    })))
}

#[derive(Serialize, sqlx::FromRow)]
struct NoteRow {
    id: Uuid,
    kind: String,
    audience: String,
    title: String,
    body: String,
    entity_type: Option<String>,
    entity_id: Option<Uuid>,
    deep_link: Option<String>,
    read_at: Option<chrono::DateTime<chrono::Utc>>,
    created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Deserialize)]
struct ReadBody {
    ids: Option<Vec<Uuid>>,
    audience: Option<String>,
    role: Option<String>,
    app: Option<String>,
}

async fn read_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ReadBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let audience = resolve_audience([
        body.audience.as_deref(),
        body.role.as_deref(),
        body.app.as_deref(),
    ])?;
    if let Some(ids) = body.ids {
        for id in ids {
            dbq!(
                execute,
                pool & state.pool,
                r#"update notifications set read_at = now()
                   where user_id = $1 and id = $2 and read_at is null"#,
                actor.effective_id(),
                id
            )?;
        }
    } else {
        // Mark-all opcjonalnie tylko jednej skrzynki roli.
        dbq!(
            execute,
            pool & state.pool,
            r#"update notifications set read_at = now()
               where user_id = $1 and read_at is null
                 and ($2::text is null or audience = $2)"#,
            actor.effective_id(),
            audience
        )?;
    }
    Ok(Json(json!({"ok": true})))
}

/// Miękkie usunięcie własnego powiadomienia (Cofnij = restore).
/// Personalnie: cudzych powiadomień nie da się usunąć, a w podglądzie
/// (impersonacja) skrzynka jest tylko do odczytu.
async fn delete_notification(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let result = dbq!(
        execute,
        pool & state.pool,
        "update notifications set deleted_at = now() where user_id = $1 and id = $2 and deleted_at is null",
        actor.id,
        id
    )?;
    if result.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(
        &state,
        actor.id,
        "delete_notification",
        "notification",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({ "ok": true })))
}

async fn restore_notification(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let result = dbq!(
        execute,
        pool & state.pool,
        "update notifications set deleted_at = null where user_id = $1 and id = $2 and deleted_at is not null",
        actor.id,
        id
    )?;
    if result.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(
        &state,
        actor.id,
        "restore_notification",
        "notification",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({ "ok": true })))
}

#[derive(Deserialize)]
struct AudienceBody {
    audience: Option<String>,
    role: Option<String>,
    app: Option<String>,
}

async fn delete_read_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AudienceQuery>,
    body: Bytes,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    // Audience opcjonalnie w query albo w body (starzy klienci wołają
    // bez body); sprzeczne wartości to błąd walidacji.
    let mut values = vec![
        query.audience.as_deref().map(str::to_string),
        query.role.as_deref().map(str::to_string),
        query.app.as_deref().map(str::to_string),
    ];
    if !body.is_empty() {
        let parsed: AudienceBody = serde_json::from_slice(&body)
            .map_err(|_| AppError::validation("Niepoprawny JSON".into()))?;
        values.extend([parsed.audience, parsed.role, parsed.app]);
    }
    let audience = resolve_audience(values.iter().map(|value| value.as_deref()))?;
    let result = dbq!(
        execute,
        pool & state.pool,
        r#"update notifications set deleted_at = now()
           where user_id = $1 and read_at is not null and deleted_at is null
             and ($2::text is null or audience = $2)"#,
        actor.id,
        audience
    )?;
    let deleted = result.rows_affected();
    crate::access::audit(
        &state,
        actor.id,
        "delete_read_notifications",
        "notification",
        None,
        json!({ "count": deleted }),
    )
    .await?;
    Ok(Json(json!({ "ok": true, "deleted": deleted })))
}

#[derive(Deserialize)]
struct DeviceBody {
    token: String,
    platform: Option<String>,
    app: Option<String>,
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
    let platform = body
        .platform
        .map(|value| value.trim().to_lowercase())
        .filter(|value| !value.is_empty())
        .unwrap_or_else(|| "android".into());
    let app = body
        .app
        .map(|value| value.trim().to_lowercase())
        .filter(|value| !value.is_empty())
        .unwrap_or_else(|| "athlete".into());
    if app != "athlete" && app != "trainer" {
        return Err(AppError::validation("Nieznany rodzaj aplikacji".into()));
    }
    // Token jest unikalny: ponowna rejestracja na tym samym urządzeniu
    // przepina go na aktualnie zalogowane konto i aplikację, więc stare
    // konto przestaje dostawać pushy na to urządzenie.
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into device_tokens (user_id, token, platform, app) values ($1, $2, $3, $4)
           on conflict (token) do update set user_id = excluded.user_id,
             platform = excluded.platform, app = excluded.app"#,
        actor.id,
        token,
        platform,
        app
    )?;
    Ok(Json(json!({"ok": true, "app": app})))
}

/// Wylogowanie wyrejestrowuje token tego konta w tej aplikacji; cudzy
/// token (innego konta) nie da się usunąć.
async fn unregister_device(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<DeviceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let deleted = dbq!(
        execute,
        pool & state.pool,
        "delete from device_tokens where user_id = $1 and token = $2",
        actor.id,
        body.token.trim()
    )?;
    Ok(Json(
        json!({"ok": true, "removed": deleted.rows_affected()}),
    ))
}

#[derive(Deserialize)]
struct WsQuery {
    ticket: Option<String>,
}

/// Krótkotrwały, jednorazowy ticket do WebSocketu: web pobiera go
/// uwierzytelnionym POST-em i dokleja do URL zamiast access tokenu,
/// który mógłby trafić do logów proxy. Ticket żyje 30 s i działa raz.
async fn ws_ticket(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let ticket = format!("{}{}", Uuid::new_v4().simple(), Uuid::new_v4().simple());
    let expires = std::time::Instant::now() + std::time::Duration::from_secs(30);
    // Sprzątanie wygasłych ticketów przy okazji wydawania nowego.
    state
        .ws_tickets
        .retain(|_, (_, exp)| *exp > std::time::Instant::now());
    state
        .ws_tickets
        .insert(auth::token_hash(&ticket), (actor.id, expires));
    Ok(Json(json!({ "ticket": ticket, "expires_in": 30 })))
}

async fn ws_upgrade(
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(query): Query<WsQuery>,
    upgrade: WebSocketUpgrade,
) -> Result<impl IntoResponse, AppError> {
    // Nagłówek Authorization (klienci natywni) albo jednorazowy ticket
    // w query (web). Access token w URL nie jest już przyjmowany.
    let header_token = headers
        .get(axum::http::header::AUTHORIZATION)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.strip_prefix("Bearer "))
        .map(str::to_string);
    let user_id = if let Some(token) = header_token {
        let actor = auth::authenticate(&state, &token).await?;
        if actor.must_change_password {
            return Err(AppError::PasswordChangeRequired);
        }
        actor.id
    } else if let Some(ticket) = query.ticket {
        let Some((_, (user_id, expires))) = state.ws_tickets.remove(&auth::token_hash(&ticket))
        else {
            return Err(AppError::Unauthorized);
        };
        if expires <= std::time::Instant::now() {
            return Err(AppError::Unauthorized);
        }
        user_id
    } else {
        return Err(AppError::Unauthorized);
    };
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
        r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes,
                  title, location_type, location_name, session_type, starts_at_time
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
        title: head.title,
        location_label: sessions::location_label(&head.location_type),
        location_type: head.location_type,
        location_name: head.location_name,
        session_type_label: sessions::session_type_label(&head.session_type),
        session_type: head.session_type,
        starts_at_time: head.starts_at_time,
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
    // Rekord klubu sprawdzamy tylko, gdy aktywny rekord rwania/podrzutu
    // faktycznie urósł (row.2 = waga sprzed edycji, row.3 = archived_at).
    let club_check = row.3.is_none()
        && matches!(row.1.as_str(), "snatch" | "clean_and_jerk")
        && weight.is_some_and(|new_weight| new_weight > row.2 + 0.001);
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update personal_records
           set weight_kg = coalesce($2, weight_kg),
               achieved_on = coalesce($3, achieved_on)
           where id = $1"#,
        id,
        weight,
        date
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1}),
    )
    .await?;
    tx.commit().await?;
    if club_check {
        club_record_check_logged(&state, row.0).await;
    }
    Ok(Json(json!({"ok": true})))
}

async fn archive_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update personal_records set archived_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "archive",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

async fn restore_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update personal_records set archived_at = null where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "restore",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

/// (athlete_id, lift, weight_kg, archived_at) rekordu.
async fn record_owner(
    state: &AppState,
    id: Uuid,
) -> Result<(Uuid, String, f64, Option<chrono::DateTime<chrono::Utc>>), AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String, f64, Option<chrono::DateTime<chrono::Utc>>),
        "select athlete_id, lift, weight_kg, archived_at from personal_records where id = $1",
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
    let mut tx = state.pool.begin().await?;
    let comment_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into workout_comments (log_id, author_id, body) values ($1, $2, $3) returning id",
        id,
        actor.id,
        &text
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "workout_comment",
        Some(comment_id),
        json!({"log_id": id, "athlete_id": log.athlete_id}),
    )
    .await?;
    tx.commit().await?;
    if let Err(err) = notify::notify_user(
        &state,
        log.athlete_id,
        "comment",
        "Komentarz trenera",
        &text,
        Some(notify::EntityRef::workout_log(id)),
    )
    .await
    {
        tracing::warn!(error = %err, "powiadomienie o komentarzu nie wyszło");
    }
    Ok(Json(json!({"ok": true, "id": comment_id})))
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
        (NaiveDate, String, Option<String>),
        r#"select pa.assigned_date, p.name, e.name
           from plan_assignments pa
           join plans p on p.id = pa.plan_id and p.archived_at is null
           left join plan_items pi on pi.plan_id = p.id
           left join exercises e on e.id = pi.exercise_id and e.archived_at is null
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
            if let Some(exercise) = exercise {
                today_items.push(exercise);
            }
        } else {
            tomorrow_plan = Some(plan);
            if let Some(exercise) = exercise {
                tomorrow_items.push(exercise);
            }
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
    let staff_view = actor.is_staff() && actor.preview_as.is_none();
    let athletes = if staff_view {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String),
            r#"select a.user_id, u.display_name
               from athletes a
               join users u on u.id = a.user_id
               where u.archived_at is null and u.blocked = false
                 and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
                 and ($3::text is null or u.display_name ilike $3 escape '\' or u.login ilike $3 escape '\')
               order by u.display_name limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern
        )?
    } else {
        Vec::new()
    };
    let plans = if staff_view {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String),
            r#"select id, name from plans
               where archived_at is null and ($1::bool or coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = coach_id))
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
    let logs = if staff_view {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String, NaiveDate),
            r#"select l.id, u.display_name, l.session_date
               from workout_logs l
               join users u on u.id = l.athlete_id
               join athletes a on a.user_id = l.athlete_id
               where ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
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

// ---------------------------------------------------------------------------
// Forma zawodnika, alerty trenera i rankingi okresowe (premium P1).

#[derive(sqlx::FromRow)]
struct ScopedAthlete {
    user_id: Uuid,
    display_name: String,
    sex: Option<String>,
    #[allow(dead_code)]
    group_id: Option<Uuid>,
}

/// Zawodnicy w zakresie aktora: trener — swoi, superadmin — wszyscy,
/// zawodnik/podgląd — grupa oglądanego zawodnika (albo tylko on).
async fn scoped_athletes(state: &AppState, actor: &Actor) -> Result<Vec<ScopedAthlete>, AppError> {
    let athlete_mode = !actor.is_staff() || actor.preview_as.is_some();
    let group_filter = if athlete_mode {
        require_athlete(state, actor, actor.effective_id())
            .await?
            .group_id
    } else {
        None
    };
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ScopedAthlete,
        r#"select a.user_id, u.display_name, u.sex, a.group_id
           from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($3::uuid is null or a.group_id = $3)
             and (not $4::bool or $3::uuid is not null or a.user_id = $5)
           order by u.display_name"#,
        actor.is_superadmin() || athlete_mode,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    Ok(rows)
}

async fn athlete_form(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete = require_athlete(&state, &actor, id).await?;
    let prs = current_prs(&state, id).await?;
    let body = latest_body(&state, id).await?;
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
        (String, f64, NaiveDate),
        r#"select lift, weight_kg, achieved_on from personal_records
           where athlete_id = $1 and archived_at is null
           order by achieved_on, created_at"#,
        id
    )?;
    // Trend dwuboju: najlepszy łączny wynik na koniec każdego z 6 miesięcy.
    let today = rules::warsaw_now().date_naive();
    let mut trend = Vec::new();
    for back in (0..6).rev() {
        let month_start = first_of_month(today, -back);
        let month_end = first_of_month(today, -back + 1) - chrono::Duration::days(1);
        let best = |lift: &str| {
            history
                .iter()
                .filter(|(name, _, date)| name == lift && *date <= month_end)
                .map(|(_, kg, _)| *kg)
                .fold(None::<f64>, |acc, kg| Some(acc.map_or(kg, |a| a.max(kg))))
        };
        let month_total = best("snatch")
            .zip(best("clean_and_jerk"))
            .map(|(a, b)| rules::round2(a + b));
        trend.push(json!({
            "month": month_start.format("%Y-%m").to_string(),
            "total": month_total,
            "sinclair": match (month_total, body, athlete.sex.as_deref().and_then(Sex::parse)) {
                (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
                _ => None,
            },
        }));
    }
    let recent_prs: Vec<serde_json::Value> = history
        .iter()
        .rev()
        .filter(|(lift, _, _)| lift != "total")
        .take(5)
        .map(|(lift, kg, date)| json!({"lift": lift, "weight_kg": kg, "achieved_on": date}))
        .collect();
    let since = today - chrono::Duration::days(182);
    let marks = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool, bool, bool),
        r#"select session_date, present, late, excused from attendance
           where athlete_id = $1 and session_date >= $2 order by session_date"#,
        id,
        since
    )?;
    let summary = rules::attendance_summary(today, &marks);
    Ok(Json(json!({
        "athlete_id": id,
        "display_name": athlete.display_name,
        "sex": athlete.sex,
        "current": {
            "snatch": prs.get("snatch"),
            "clean_and_jerk": prs.get("clean_and_jerk"),
            "total": total,
            "body_weight_kg": body,
            "sinclair": sinclair,
        },
        "trend": trend,
        "recent_prs": recent_prs,
        "attendance": {
            "summary": summary,
            "heatmap": marks.into_iter().map(|(date, present, late, excused)| json!({
                "date": date, "present": present, "late": late, "excused": excused
            })).collect::<Vec<_>>(),
        },
    })))
}

fn first_of_month(today: NaiveDate, offset: i32) -> NaiveDate {
    let total = today.year() * 12 + today.month() as i32 - 1 + offset;
    let year = total.div_euclid(12);
    let month = (total.rem_euclid(12) + 1) as u32;
    NaiveDate::from_ymd_opt(year, month, 1).unwrap_or(today)
}

#[derive(serde::Serialize)]
struct AlertOut {
    athlete_id: Uuid,
    display_name: String,
    kind: &'static str,
    severity: &'static str,
    title: String,
    detail: String,
    date: Option<NaiveDate>,
}

async fn compute_alerts(state: &AppState, actor: &Actor) -> Result<Vec<AlertOut>, AppError> {
    let athletes = scoped_athletes(state, actor).await?;
    let today = rules::warsaw_now().date_naive();
    let mut out = Vec::new();
    for athlete in athletes {
        // 1) Brak dziennika z 2 ostatnich zaplanowanych treningów z rzędu.
        let planned = dbq!(
            fetch_all,
            pool & state.pool,
            (NaiveDate, bool),
            r#"select pa.assigned_date,
                      exists(select 1 from workout_logs wl
                              where wl.athlete_id = pa.athlete_id
                                and wl.session_date = pa.assigned_date) as logged
               from plan_assignments pa
               join plans p on p.id = pa.plan_id and p.archived_at is null
               where pa.athlete_id = $1 and pa.archived_at is null
                 and pa.assigned_date < $2
               order by pa.assigned_date desc limit 6"#,
            athlete.user_id,
            today
        )?;
        let missed = planned.iter().take_while(|(_, logged)| !logged).count();
        if missed >= 2 {
            out.push(AlertOut {
                athlete_id: athlete.user_id,
                display_name: athlete.display_name.clone(),
                kind: "missed_logs",
                severity: "warn",
                title: "Brak dziennika".into(),
                detail: format!(
                    "{}: brak wpisu z {missed} ostatnich zaplanowanych treningów",
                    athlete.display_name
                ),
                date: planned.first().map(|(date, _)| *date),
            });
        }
        // 2) Nowy PR w ostatnich 7 dniach + 3) spadek formy.
        let records = dbq!(
            fetch_all,
            pool & state.pool,
            (String, f64, NaiveDate),
            r#"select lift, weight_kg, achieved_on from personal_records
               where athlete_id = $1 and archived_at is null
               order by achieved_on desc"#,
            athlete.user_id
        )?;
        let mut seen_lifts = std::collections::HashSet::new();
        for (lift, kg, date) in &records {
            if !seen_lifts.insert(lift.clone()) {
                continue;
            }
            if lift != "total" && *date >= today - chrono::Duration::days(7) {
                out.push(AlertOut {
                    athlete_id: athlete.user_id,
                    display_name: athlete.display_name.clone(),
                    kind: "new_pr",
                    severity: "good",
                    title: "Nowy rekord".into(),
                    detail: format!("{}: nowy rekord {lift} {kg} kg", athlete.display_name),
                    date: Some(*date),
                });
            }
        }
        let totals: Vec<(f64, NaiveDate)> = records
            .iter()
            .filter(|(lift, _, _)| lift == "total")
            .map(|(_, kg, date)| (*kg, *date))
            .collect();
        let peak = totals.iter().map(|(kg, _)| *kg).fold(0.0_f64, f64::max);
        let recent = totals
            .iter()
            .filter(|(_, date)| *date >= today - chrono::Duration::days(45))
            .map(|(kg, _)| *kg)
            .fold(0.0_f64, f64::max);
        let last_total_date = totals.iter().map(|(_, date)| *date).max();
        if peak > 0.0
            && recent > 0.0
            && recent < peak * 0.97
            && last_total_date.is_some_and(|date| date < today - chrono::Duration::days(21))
        {
            out.push(AlertOut {
                athlete_id: athlete.user_id,
                display_name: athlete.display_name.clone(),
                kind: "form_drop",
                severity: "warn",
                title: "Spadek formy".into(),
                detail: format!(
                    "{}: dwubój {recent} kg wobec rekordu {peak} kg i brak poprawy od 3 tygodni",
                    athlete.display_name
                ),
                date: last_total_date,
            });
        }
        // 4) Ból/zmęczenie z dziennika (samopoczucie i notatki).
        let last_log = dbq!(
            fetch_optional,
            pool & state.pool,
            (NaiveDate, Option<i16>, String),
            r#"select session_date, wellbeing, notes from workout_logs
               where athlete_id = $1 and session_date >= $2
               order by session_date desc, created_at desc limit 1"#,
            athlete.user_id,
            today - chrono::Duration::days(7)
        )?;
        if let Some((date, wellbeing, notes)) = last_log {
            let lowered = notes.to_lowercase();
            let pain = ["ból", "bol", "kontuzj", "zmęczen", "zmeczen", "uraz"]
                .iter()
                .any(|word| lowered.contains(word));
            if wellbeing.is_some_and(|value| value <= 2) || pain {
                out.push(AlertOut {
                    athlete_id: athlete.user_id,
                    display_name: athlete.display_name.clone(),
                    kind: "fatigue",
                    severity: "danger",
                    title: "Ból / zmęczenie".into(),
                    detail: format!(
                        "{}: {} (samopoczucie {})",
                        athlete.display_name,
                        if pain {
                            "notatka o bólu/zmęczeniu"
                        } else {
                            "niskie samopoczucie"
                        },
                        wellbeing
                            .map(|v| v.to_string())
                            .unwrap_or_else(|| "—".into())
                    ),
                    date: Some(date),
                });
            }
        }
        // 5) Gotowość z codziennego check-inu (dziś/wczoraj): ból >= 4,
        // sen < 5 h albo zmęczenie >= 4.
        let checkin = dbq!(
            fetch_optional,
            pool & state.pool,
            (NaiveDate, f64, i16, i16, i16, i32),
            r#"select checkin_date, sleep_hours, sleep_quality, pain, fatigue, score
               from readiness_checkins
               where athlete_id = $1 and checkin_date >= $2
               order by checkin_date desc limit 1"#,
            athlete.user_id,
            today - chrono::Duration::days(1)
        )?;
        if let Some((date, sleep_hours, quality, pain, fatigue, score)) = checkin {
            let result = crate::stage2::readiness(
                sleep_hours,
                i32::from(quality),
                i32::from(pain),
                i32::from(fatigue),
            );
            if result.alert {
                out.push(AlertOut {
                    athlete_id: athlete.user_id,
                    display_name: athlete.display_name.clone(),
                    kind: "readiness",
                    severity: "danger",
                    title: "Niska gotowość".into(),
                    detail: format!(
                        "{}: wynik gotowości {score}/100 ({})",
                        athlete.display_name,
                        result.reasons.join(", ")
                    ),
                    date: Some(date),
                });
            }
        }
    }
    Ok(out)
}

async fn alerts(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    Ok(Json(
        json!({"alerts": compute_alerts(&state, &actor).await?}),
    ))
}

/// Wysyła alerty jako powiadomienia do trenera (w aplikacji + push FCM,
/// jeśli skonfigurowany). Bez dubli tego samego dnia.
async fn alerts_notify(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let found = compute_alerts(&state, &actor).await?;
    let today = rules::warsaw_now().date_naive();
    let sent_today: Vec<String> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select body from notifications
           where user_id = $1 and kind = 'alert' and created_at >= $2"#,
        actor.id,
        today.and_hms_opt(0, 0, 0).expect("północ").and_utc()
    )?;
    let mut sent = 0_i64;
    for alert in &found {
        if sent_today.contains(&alert.detail) {
            continue;
        }
        notify::notify_user(
            &state,
            actor.id,
            "alert",
            &alert.title,
            &alert.detail,
            Some(notify::EntityRef::athlete(alert.athlete_id)),
        )
        .await?;
        sent += 1;
    }
    Ok(Json(json!({"alerts": found.len(), "sent": sent})))
}

#[derive(Deserialize)]
struct PeriodQuery {
    period: Option<String>,
    from: Option<String>,
    to: Option<String>,
}

async fn ranking_period(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<PeriodQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let today = rules::warsaw_now().date_naive();
    let (from, to) = match (query.from.as_deref(), query.to.as_deref()) {
        (Some(from), Some(to)) => (validate::date(from)?, validate::date(to)?),
        _ => match query.period.as_deref() {
            Some("90d") => (today - chrono::Duration::days(89), today),
            Some("30d") => (today - chrono::Duration::days(29), today),
            _ => (first_of_month(today, 0), today),
        },
    };
    if from > to {
        return Err(AppError::validation("Zakres dat jest odwrócony".into()));
    }
    let athletes = scoped_athletes(&state, &actor).await?;
    let mut rows = Vec::new();
    for athlete in athletes {
        let records = dbq!(
            fetch_all,
            pool & state.pool,
            (String, f64, NaiveDate),
            r#"select lift, weight_kg, achieved_on from personal_records
               where athlete_id = $1 and archived_at is null and lift in ('snatch', 'clean_and_jerk')
               order by achieved_on"#,
            athlete.user_id
        )?;
        let best_until = |lift: &str, until: NaiveDate| {
            records
                .iter()
                .filter(|(name, _, date)| name == lift && *date <= until)
                .map(|(_, kg, _)| *kg)
                .fold(None::<f64>, |acc, kg| Some(acc.map_or(kg, |a| a.max(kg))))
        };
        let total_at = |until: NaiveDate| {
            best_until("snatch", until)
                .zip(best_until("clean_and_jerk", until))
                .map(|(a, b)| rules::round2(a + b))
        };
        let before = total_at(from - chrono::Duration::days(1));
        let end = total_at(to);
        let progress = match (before, end) {
            (Some(before), Some(end)) => Some(rules::round2(end - before)),
            (None, Some(end)) => Some(end),
            _ => None,
        };
        let improved = progress.is_some_and(|value| value > 0.0);
        let body = latest_body(&state, athlete.user_id).await?;
        let sinclair = match (end, body, athlete.sex.as_deref().and_then(Sex::parse)) {
            (Some(total), Some(body), Some(sex)) if improved => {
                Some(rules::sinclair_total(total, body, sex))
            }
            _ => None,
        };
        let marks = dbq!(
            fetch_all,
            pool & state.pool,
            (NaiveDate, bool, bool, bool),
            r#"select session_date, present, late, excused from attendance
               where athlete_id = $1 and session_date between $2 and $3"#,
            athlete.user_id,
            from,
            to
        )?;
        let summary = rules::attendance_summary(today, &marks);
        rows.push(json!({
            "athlete_id": athlete.user_id,
            "display_name": athlete.display_name,
            "total_before": before,
            "total": end,
            "progress_kg": progress,
            "sinclair": sinclair,
            "attendance_rate": summary.rate_percent,
            "attendance_total": summary.total,
            "present": summary.present,
        }));
    }
    Ok(Json(json!({"from": from, "to": to, "rows": rows})))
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
