//! Etap A: sesje treningowe z miejscem.
//! - POST /sessions/own — zawodnik dodaje własny trening (miejsce + ćwiczenia);
//!   sesja pozaklubowa czeka na potwierdzenie trenera (pending).
//! - GET /sessions/pending — trener: sesje do potwierdzenia.
//! - PATCH /assignments/{id}/confirm — trener potwierdza/odrzuca sesję.
//! - GET /sessions?from&to&location_type&athlete_id — lista sesji z filtrami
//!   (kalendarz weba/aplikacji, kolory miejsca).
//! - GET /stats/by-location — frekwencja i objętość wg miejsca treningu.

use crate::access::{require_athlete, require_staff};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify;
use crate::rules::{self, PlanVisibility};
use crate::sessions::{self, SessionFields};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, patch, post},
};
use chrono::NaiveDate;
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/sessions", get(list_sessions))
        .route("/sessions/own", post(create_own_session))
        .route("/sessions/pending", get(pending_sessions))
        .route("/assignments/{id}/confirm", patch(confirm_session))
        .route("/stats/by-location", get(stats_by_location))
}

#[derive(Deserialize)]
struct OwnItem {
    exercise_id: Uuid,
    sets: i32,
    reps: i32,
    #[serde(default)]
    load_type: Option<String>,
    #[serde(default)]
    load_value: Option<f64>,
    #[serde(default)]
    notes: Option<String>,
}

#[derive(Deserialize)]
struct OwnSessionBody {
    date: String,
    #[serde(default)]
    title: Option<String>,
    #[serde(flatten)]
    fields: SessionFields,
    #[serde(default)]
    items: Vec<OwnItem>,
}

async fn create_own_session(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<OwnSessionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let athlete_id = actor.id;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let date = validate::date(&body.date)?;
    let today = rules::warsaw_now().date_naive();
    if date < today - chrono::Duration::days(31) || date > today + chrono::Duration::days(62) {
        return Err(AppError::validation(
            "Własny trening można dodać od miesiąca wstecz do dwóch miesięcy w przód".into(),
        ));
    }
    let mut meta = sessions::validate(&body.fields)?;
    if meta.session_type == "club" && meta.is_off_club() {
        meta.session_type = "own".into();
    }
    if meta.session_type == "club" {
        meta.session_type = "own".into();
    }
    let title = match body.title.as_deref().map(str::trim) {
        Some(value) if !value.is_empty() => validate::trimmed(value, 2, 120, "Tytuł treningu")?,
        _ => format!(
            "{} · {}",
            sessions::session_type_label(&meta.session_type),
            date.format("%Y-%m-%d")
        ),
    };
    if body.items.len() > 40 {
        return Err(AppError::validation("Za dużo ćwiczeń w treningu".into()));
    }
    for item in &body.items {
        validate::positive_int(item.sets, 1, 50, "Serie")?;
        validate::positive_int(item.reps, 1, 100, "Powtórzenia")?;
        let load_type = item.load_type.as_deref().unwrap_or("kg");
        if load_type != "kg" && load_type != "percent" {
            return Err(AppError::validation("Obciążenie: kg albo percent".into()));
        }
        let load_value = item.load_value.unwrap_or(0.0);
        if load_type == "percent" {
            validate::percent_load(load_value, true)?;
        } else if load_value < 0.0 || load_value > 500.0 {
            return Err(AppError::validation("Obciążenie w kg od 0 do 500".into()));
        }
    }
    // Ćwiczenia muszą istnieć i nie być w archiwum (przed zapisem).
    for item in &body.items {
        let found: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from exercises where id = $1 and archived_at is null",
            item.exercise_id
        )?;
        if found.is_none() {
            return Err(AppError::validation(
                "Nieznane albo zarchiwizowane ćwiczenie w treningu".into(),
            ));
        }
    }
    // Anty-duplikat: ta sama sesja własna (data+miejsce+godzina+tytuł) raz.
    let duplicate: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select pa.id from plan_assignments pa
           join plans p on p.id = pa.plan_id
           where pa.athlete_id = $1 and pa.assigned_date = $2 and pa.archived_at is null
             and pa.source = 'athlete' and pa.location_type = $3
             and coalesce(pa.starts_at_time, '') = coalesce($4, '')
             and p.name = $5"#,
        athlete_id,
        date,
        &meta.location_type,
        &meta.starts_at_time,
        &title
    )?;
    if let Some(existing) = duplicate {
        return Ok(Json(json!({
            "assignment_id": existing,
            "duplicate": true,
            "confirmation_status": "pending_or_confirmed",
        })));
    }
    let confirmation = if meta.is_off_club() {
        "pending"
    } else {
        "confirmed"
    };
    let mut tx = state.pool.begin().await?;
    let plan_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into plans (coach_id, name, kind, notes) values ($1, $2, 'day', '') returning id",
        athlete_id,
        &title
    )?;
    for (index, item) in body.items.iter().enumerate() {
        let load_type = item.load_type.as_deref().unwrap_or("kg");
        let load_value = item.load_value.unwrap_or(0.0);
        let item_notes = validate::notes(item.notes.as_deref().unwrap_or(""))?;
        dbq!(
            execute,
            tx tx,
            r#"insert into plan_items
               (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, notes)
               values ($1, $2, $3, $4, $5, $6, $7, $8)"#,
            plan_id,
            item.exercise_id,
            i32::try_from(index).unwrap_or(0),
            item.sets,
            item.reps,
            load_type,
            load_value,
            &item_notes
        )?;
    }
    let assignment_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into plan_assignments
           (plan_id, athlete_id, assigned_date, location_type, location_name,
            session_type, starts_at_time, source, confirmation_status, created_by)
           values ($1, $2, $3, $4, $5, $6, $7, 'athlete', $8, $9)
           returning id"#,
        plan_id,
        athlete_id,
        date,
        &meta.location_type,
        &meta.location_name,
        &meta.session_type,
        &meta.starts_at_time,
        confirmation,
        athlete_id
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create_own_session",
        "plan_assignment",
        Some(assignment_id),
        json!({
            "date": date, "location_type": meta.location_type,
            "session_type": meta.session_type, "confirmation_status": confirmation,
        }),
    )
    .await?;
    tx.commit().await?;
    // Powiadomienie personalne do trenera (pozaklubowe do potwierdzenia,
    // klubowe informacyjnie), bez powiadamiania samego siebie.
    if athlete.coach_id != athlete_id {
        let (title_n, body_n) = if confirmation == "pending" {
            (
                "Sesja pozaklubowa do potwierdzenia",
                format!(
                    "{} · {} · {}",
                    athlete.display_name,
                    meta.label(),
                    date.format("%Y-%m-%d")
                ),
            )
        } else {
            (
                "Własny trening zawodnika",
                format!(
                    "{} · {} · {}",
                    athlete.display_name,
                    meta.label(),
                    date.format("%Y-%m-%d")
                ),
            )
        };
        if let Err(err) = notify::notify_user_from(
            &state,
            athlete.coach_id,
            "session_confirmation",
            title_n,
            &body_n,
            Some(notify::EntityRef::athlete(athlete_id)),
            Some(athlete_id),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie o własnej sesji nie wyszło");
        }
    }
    Ok(Json(json!({
        "assignment_id": assignment_id,
        "plan_id": plan_id,
        "date": date,
        "location_type": meta.location_type,
        "location_name": meta.location_name,
        "session_type": meta.session_type,
        "starts_at_time": meta.starts_at_time,
        "confirmation_status": confirmation,
    })))
}

#[derive(Deserialize)]
struct ConfirmBody {
    /// "confirmed" albo "rejected".
    status: String,
}

async fn confirm_session(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ConfirmBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    if body.status != "confirmed" && body.status != "rejected" {
        return Err(AppError::validation(
            "Status potwierdzenia: confirmed albo rejected".into(),
        ));
    }
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, Uuid, NaiveDate, String, String, String),
        r#"select pa.athlete_id, a.coach_id, pa.assigned_date,
                  pa.location_type, pa.location_name, p.name
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           join plans p on p.id = pa.plan_id
           where pa.id = $1 and pa.archived_at is null"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let (athlete_id, coach_id, date, location_type, location_name, plan_name) = row;
    if !actor.can_manage_coach(coach_id) {
        return Err(AppError::NotFound);
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update plan_assignments set confirmation_status = $2 where id = $1",
        id,
        &body.status
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "confirm_session",
        "plan_assignment",
        Some(id),
        json!({"status": body.status, "athlete_id": athlete_id}),
    )
    .await?;
    tx.commit().await?;
    if athlete_id != actor.id {
        let place = if location_name.is_empty() {
            sessions::location_label(&location_type).to_string()
        } else {
            format!(
                "{} · {}",
                sessions::location_label(&location_type),
                location_name
            )
        };
        let (title, text) = if body.status == "confirmed" {
            (
                "Sesja potwierdzona",
                format!("{plan_name} · {place} · {}", date.format("%Y-%m-%d")),
            )
        } else {
            (
                "Sesja odrzucona",
                format!("{plan_name} · {place} · {}", date.format("%Y-%m-%d")),
            )
        };
        if let Err(err) = notify::notify_user(
            &state,
            athlete_id,
            "session_confirmation",
            title,
            &text,
            Some(notify::EntityRef::plan_assignment(id, date)),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie o potwierdzeniu sesji nie wyszło");
        }
    }
    Ok(Json(
        json!({"ok": true, "confirmation_status": body.status}),
    ))
}

async fn pending_sessions(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            NaiveDate,
            String,
            String,
            String,
            Option<String>,
            String
        ),
        r#"select pa.id, pa.athlete_id, u.display_name, pa.assigned_date,
                  pa.location_type, pa.location_name, pa.session_type,
                  pa.starts_at_time, p.name
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           join users u on u.id = pa.athlete_id
           join plans p on p.id = pa.plan_id
           where pa.confirmation_status = 'pending' and pa.archived_at is null
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by pa.assigned_date, pa.starts_at_time
           limit 200"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(json!({
        "sessions": rows.into_iter().map(|(id, athlete_id, display_name, date, location_type, location_name, session_type, starts_at_time, plan_name)| json!({
            "assignment_id": id,
            "athlete_id": athlete_id,
            "display_name": display_name,
            "date": date,
            "plan_name": plan_name,
            "location_type": location_type,
            "location_label": sessions::location_label(&location_type),
            "location_name": location_name,
            "session_type": session_type,
            "session_type_label": sessions::session_type_label(&session_type),
            "starts_at_time": starts_at_time,
            "confirmation_status": "pending",
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
struct SessionsQuery {
    from: Option<String>,
    to: Option<String>,
    location_type: Option<String>,
    session_type: Option<String>,
    athlete_id: Option<Uuid>,
}

async fn list_sessions(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<SessionsQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let today = rules::warsaw_now().date_naive();
    let from = match &query.from {
        Some(value) => validate::date(value)?,
        None => today - chrono::Duration::days(7),
    };
    let to = match &query.to {
        Some(value) => validate::date(value)?,
        None => today + chrono::Duration::days(28),
    };
    if from > to || (to - from).num_days() > 400 {
        return Err(AppError::validation(
            "Zakres sesji: maksymalnie 400 dni, od nie później niż do".into(),
        ));
    }
    if let Some(location) = &query.location_type {
        if !sessions::LOCATION_TYPES.contains(&location.as_str()) {
            return Err(AppError::validation("Nieznane miejsce treningu".into()));
        }
    }
    if let Some(kind) = &query.session_type {
        if !sessions::SESSION_TYPES.contains(&kind.as_str()) {
            return Err(AppError::validation("Nieznany typ sesji".into()));
        }
    }
    // Zawodnik widzi tylko swoje sesje i tylko w zakresie widoczności planu;
    // trener swoich zawodników (albo jednego wskazanego), superadmin wszystkich.
    let (athlete_filter, vis_from, vis_to) = if actor.is_staff() && actor.preview_as.is_none() {
        if let Some(athlete_id) = query.athlete_id {
            require_athlete(&state, &actor, athlete_id).await?;
        }
        (query.athlete_id, from, to)
    } else {
        let athlete_id = actor.preview_as.unwrap_or(actor.id);
        let athlete = require_athlete(&state, &actor, athlete_id).await?;
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        let (v_from, v_to) = rules::visible_range(visibility, rules::warsaw_now());
        // Własne sesje zawodnik widzi zawsze (sam je dodał); ograniczenie
        // widoczności dotyczy planów od trenera — egzekwowane w SQL przez
        // warunek na source, więc zakres zapytania zostaje pełny.
        let _ = (v_from, v_to);
        (Some(athlete_id), v_from, v_to)
    };
    let restrict_visibility = !(actor.is_staff() && actor.preview_as.is_none());
    #[derive(sqlx::FromRow)]
    struct SessionListRow {
        id: Uuid,
        athlete_id: Uuid,
        display_name: String,
        assigned_date: NaiveDate,
        plan_id: Uuid,
        plan_name: String,
        location_type: String,
        location_name: String,
        session_type: String,
        starts_at_time: Option<String>,
        source: String,
        confirmation_status: String,
        has_log: bool,
        program_id: Option<Uuid>,
        program_week_no: Option<i32>,
        program_status: Option<String>,
        program_visibility: Option<String>,
        program_block_status: Option<String>,
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        SessionListRow,
        r#"select pa.id, pa.athlete_id, u.display_name, pa.assigned_date,
                  pa.plan_id, p.name as plan_name, pa.location_type, pa.location_name,
                  pa.session_type, pa.starts_at_time, pa.source,
                  pa.confirmation_status,
                  exists(select 1 from workout_logs wl where wl.assignment_id = pa.id) as has_log,
                  pa.program_id, pa.program_week_no,
                  pr.status as program_status, pr.visibility as program_visibility,
                  pb.status as program_block_status
           from plan_assignments pa
           left join programs pr on pr.id = pa.program_id
           left join program_blocks pb on pb.id = pa.program_block_id
           join athletes a on a.user_id = pa.athlete_id
           join users u on u.id = pa.athlete_id
           join plans p on p.id = pa.plan_id and p.archived_at is null
           where pa.archived_at is null
             and pa.assigned_date between $1 and $2
             and ($3::uuid is null or pa.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($6::text is null or pa.location_type = $6)
             and ($7::text is null or pa.session_type = $7)
             and (not $8::bool or pa.source = 'athlete' or pa.program_id is not null
                  or pa.assigned_date between $9 and $10)
           order by pa.assigned_date, pa.starts_at_time, pa.created_at
           limit 1000"#,
        from,
        to,
        athlete_filter,
        actor.is_superadmin() || !actor.is_staff(),
        actor.id,
        &query.location_type,
        &query.session_type,
        restrict_visibility,
        vis_from,
        vis_to
    )?;
    let rows: Vec<SessionListRow> = if restrict_visibility {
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
    Ok(Json(json!({
        "from": from,
        "to": to,
        "sessions": rows.into_iter().map(|row| json!({
            "assignment_id": row.id,
            "athlete_id": row.athlete_id,
            "display_name": row.display_name,
            "date": row.assigned_date,
            "plan_id": row.plan_id,
            "plan_name": row.plan_name,
            "location_type": row.location_type,
            "location_label": sessions::location_label(&row.location_type),
            "location_name": row.location_name,
            "session_type": row.session_type,
            "session_type_label": sessions::session_type_label(&row.session_type),
            "starts_at_time": row.starts_at_time,
            "source": row.source,
            "confirmation_status": row.confirmation_status,
            "has_log": row.has_log,
            "program_id": row.program_id,
            "program_week_no": row.program_week_no,
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
struct StatsQuery {
    from: Option<String>,
    to: Option<String>,
    athlete_id: Option<Uuid>,
}

/// Frekwencja (sesje zaplanowane/wykonane/obecność) i objętość (kg z serii)
/// osobno dla każdego miejsca treningu — scenariusz 3× klub + 3× siłownia.
async fn stats_by_location(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<StatsQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let today = rules::warsaw_now().date_naive();
    let from = match &query.from {
        Some(value) => validate::date(value)?,
        None => today - chrono::Duration::days(83),
    };
    let to = match &query.to {
        Some(value) => validate::date(value)?,
        None => today,
    };
    if from > to || (to - from).num_days() > 800 {
        return Err(AppError::validation(
            "Zakres statystyk: maksymalnie 800 dni".into(),
        ));
    }
    let athlete_filter = if actor.is_staff() && actor.preview_as.is_none() {
        if let Some(athlete_id) = query.athlete_id {
            require_athlete(&state, &actor, athlete_id).await?;
        }
        query.athlete_id
    } else {
        Some(actor.preview_as.unwrap_or(actor.id))
    };
    let scope_all = actor.is_superadmin() || !actor.is_staff();
    // Zaplanowane sesje i wykonane wpisy per miejsce.
    let planned = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, i64),
        r#"select pa.location_type, count(*),
                  sum(case when exists(select 1 from workout_logs wl where wl.assignment_id = pa.id)
                           then 1 else 0 end)
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           where pa.archived_at is null and pa.confirmation_status != 'rejected'
             and pa.assigned_date between $1 and $2
             and ($3::uuid is null or pa.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by pa.location_type"#,
        from,
        to,
        athlete_filter,
        scope_all,
        actor.id
    )?;
    // Objętość i liczba wpisów dziennika per miejsce (snapshot wpisu).
    let volume = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, f64, i64),
        r#"select wl.location_type, count(distinct wl.id),
                  coalesce(sum(case when ls.skipped = false then ls.reps * ls.weight_kg else 0 end), 0),
                  coalesce(sum(case when ls.skipped = false then ls.reps else 0 end), 0)
           from workout_logs wl
           join athletes a on a.user_id = wl.athlete_id
           left join log_sets ls on ls.log_id = wl.id
           where wl.session_date between $1 and $2
             and ($3::uuid is null or wl.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by wl.location_type"#,
        from,
        to,
        athlete_filter,
        scope_all,
        actor.id
    )?;
    // Obecność oznaczona per sesja/dzień, snapshot miejsca.
    let attendance = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, i64),
        r#"select att.location_type, count(*),
                  sum(case when att.present then 1 else 0 end)
           from attendance att
           join athletes a on a.user_id = att.athlete_id
           where att.session_date between $1 and $2
             and ($3::uuid is null or att.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by att.location_type"#,
        from,
        to,
        athlete_filter,
        scope_all,
        actor.id
    )?;
    let mut out = Vec::new();
    for location in sessions::LOCATION_TYPES {
        let (planned_count, done_count) = planned
            .iter()
            .find(|(key, _, _)| key == location)
            .map(|(_, planned, done)| (*planned, *done))
            .unwrap_or((0, 0));
        let (log_count, volume_kg, reps) = volume
            .iter()
            .find(|(key, _, _, _)| key == location)
            .map(|(_, logs, kg, reps)| (*logs, *kg, *reps))
            .unwrap_or((0, 0.0, 0));
        let (marked, present) = attendance
            .iter()
            .find(|(key, _, _)| key == location)
            .map(|(_, marked, present)| (*marked, *present))
            .unwrap_or((0, 0));
        out.push(json!({
            "location_type": location,
            "location_label": sessions::location_label(location),
            "planned_sessions": planned_count,
            "completed_sessions": done_count,
            "completion_percent": if planned_count > 0 {
                (done_count as f64 * 100.0 / planned_count as f64).round()
            } else { 0.0 },
            "log_entries": log_count,
            "volume_kg": (volume_kg * 10.0).round() / 10.0,
            "total_reps": reps,
            "attendance_marked": marked,
            "attendance_present": present,
            "attendance_percent": if marked > 0 {
                (present as f64 * 100.0 / marked as f64).round()
            } else { 0.0 },
        }));
    }
    Ok(Json(json!({"from": from, "to": to, "by_location": out})))
}
