//! Harmonogram treningów klubu/grupy i automatyczne nieobecności
//! (migracja 022). Tick co 30 s: sesja z harmonogramu, której koniec
//! i 3 h po nim minęły (dziś i wczoraj, Europe/Warsaw), oznacza
//! nieobecność zawodnikom klubu/grupy bez wpisu obecności i bez dziennika na ten
//! dzień (attendance.auto). Trener poprawia przez PUT /attendance.
//! Powiadomienie zbiorcze kind=auto_absence raz na sesję i trenera
//! (dedup w auto_absence_notifications).

use crate::access::{self, require_staff};
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify;
use crate::rules;
use crate::state::AppState;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::get,
};
use chrono::{DateTime, Datelike, NaiveDate, NaiveTime, TimeZone};
use chrono_tz::Europe::Warsaw;
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

mod tick;

pub use self::tick::{auto_absence_run_at, auto_absence_tick, auto_absence_tick_at};

pub fn router() -> Router<AppState> {
    Router::new()
        .route(
            "/training-schedule",
            get(list_schedule).post(create_schedule),
        )
        .route("/training-schedule/mine", get(my_schedule))
        .route(
            "/training-schedule/{id}",
            axum::routing::patch(patch_schedule).delete(delete_schedule),
        )
}

#[derive(sqlx::FromRow)]
pub(super) struct ScheduleRow {
    pub(super) id: Uuid,
    pub(super) club_id: Uuid,
    pub(super) group_id: Option<Uuid>,
    pub(super) weekday: i16,
    pub(super) start_time: String,
    pub(super) end_time: String,
    pub(super) active: bool,
}

fn schedule_json(row: &ScheduleRow) -> serde_json::Value {
    json!({
        "id": row.id,
        "club_id": row.club_id,
        "group_id": row.group_id,
        "weekday": row.weekday,
        "start_time": row.start_time,
        "end_time": row.end_time,
        "active": row.active,
    })
}

pub(super) const SCHEDULE_SELECT: &str = "select id, club_id, group_id, weekday, start_time, end_time, active \
                               from training_schedule";

/// Zarządzanie harmonogramem: superadmin albo admin klubu (jak inne
/// zasoby klubu). Zwykły trener klubu widzi listę, ale nie edytuje.
fn require_schedule_admin(actor: &Actor, club_id: Uuid) -> Result<(), AppError> {
    if actor.is_superadmin() || actor.is_club_admin(Some(club_id)) {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

fn parse_time(raw: &str, label: &str) -> Result<NaiveTime, AppError> {
    NaiveTime::parse_from_str(raw.trim(), "%H:%M")
        .map_err(|_| AppError::validation(format!("{label} podaj w formacie GG:MM, np. 15:00")))
}

fn validate_entry(
    weekday: i16,
    start_time: &str,
    end_time: &str,
) -> Result<(String, String), AppError> {
    if !(1..=7).contains(&weekday) {
        return Err(AppError::validation(
            "Dzień tygodnia ma być liczbą 1–7 (1 = poniedziałek, 7 = niedziela)".into(),
        ));
    }
    let start = parse_time(start_time, "Godzinę rozpoczęcia")?;
    let end = parse_time(end_time, "Godzinę zakończenia")?;
    if end <= start {
        return Err(AppError::validation(
            "Godzina zakończenia musi być późniejsza niż rozpoczęcia".into(),
        ));
    }
    Ok((
        start.format("%H:%M").to_string(),
        end.format("%H:%M").to_string(),
    ))
}

async fn validate_club_group(
    state: &AppState,
    club_id: Uuid,
    group_id: Option<Uuid>,
) -> Result<(), AppError> {
    let club: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select id from clubs where id = $1 and archived_at is null",
        club_id
    )?;
    if club.is_none() {
        return Err(AppError::validation("Wybrany klub nie istnieje".into()));
    }
    if let Some(group_id) = group_id {
        let group_club: Option<Option<Uuid>> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select club_id from groups where id = $1",
            group_id
        )?;
        match group_club {
            Some(Some(owner)) if owner == club_id => {}
            Some(_) => {
                return Err(AppError::validation(
                    "Wybrana grupa nie należy do tego klubu".into(),
                ));
            }
            None => return Err(AppError::validation("Wybrana grupa nie istnieje".into())),
        }
    }
    Ok(())
}

#[derive(Deserialize)]
struct ScheduleQuery {
    club_id: Option<Uuid>,
}

async fn list_schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ScheduleRow,
        &format!(
            "{SCHEDULE_SELECT} where ($1::uuid is null or club_id = $1) \
             order by club_id, weekday, start_time"
        ),
        query.club_id
    )?;
    // Trener widzi harmonogramy klubów, w których jest trenerem/adminem;
    // superadmin wszystkie.
    let visible: Vec<serde_json::Value> = rows
        .iter()
        .filter(|row| {
            actor.is_superadmin()
                || matches!(actor.club_role(row.club_id), Some("club_admin" | "coach"))
        })
        .map(schedule_json)
        .collect();
    Ok(Json(json!({"schedule": visible})))
}

#[derive(sqlx::FromRow)]
struct MyScheduleRow {
    id: Uuid,
    club_id: Uuid,
    club_name: String,
    group_id: Option<Uuid>,
    group_name: Option<String>,
    weekday: i16,
    start_time: String,
    end_time: String,
    active: bool,
}

/// Harmonogram dla ekranu Dziś zawodnika: tylko aktywne wpisy jego
/// klubu (i jego grupy albo całego klubu), ustalane przez trenera.
/// Podgląd jako zawodnik pokazuje harmonogram oglądanego zawodnika.
async fn my_schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        MyScheduleRow,
        r#"select ts.id, ts.club_id, c.name as club_name, ts.group_id,
                  g.name as group_name, ts.weekday, ts.start_time,
                  ts.end_time, ts.active
           from athletes a
           join training_schedule ts
             on ts.club_id = a.club_id and ts.active
            and (ts.group_id is null or ts.group_id = a.group_id
                 or exists (select 1 from athlete_groups ag
                            where ag.athlete_id = a.user_id and ag.group_id = ts.group_id))
           join clubs c on c.id = ts.club_id and c.archived_at is null
           left join groups g on g.id = ts.group_id
           where a.user_id = $1
           order by ts.weekday, ts.start_time"#,
        actor.effective_id()
    )?;
    let schedule: Vec<serde_json::Value> = rows
        .iter()
        .map(|row| {
            json!({
                "id": row.id,
                "club_id": row.club_id,
                "club_name": row.club_name,
                "group_id": row.group_id,
                "group_name": row.group_name,
                "weekday": row.weekday,
                "start_time": row.start_time,
                "end_time": row.end_time,
                "active": row.active,
            })
        })
        .collect();
    Ok(Json(json!({"schedule": schedule})))
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct NewSchedule {
    club_id: Uuid,
    group_id: Option<Uuid>,
    weekday: i16,
    start_time: String,
    end_time: String,
    active: Option<bool>,
}

async fn create_schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewSchedule>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_schedule_admin(&actor, body.club_id)?;
    let (start_time, end_time) = validate_entry(body.weekday, &body.start_time, &body.end_time)?;
    validate_club_group(&state, body.club_id, body.group_id).await?;
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into training_schedule
           (club_id, group_id, weekday, start_time, end_time, active, created_by)
           values ($1, $2, $3, $4, $5, $6, $7)
           returning id"#,
        body.club_id,
        body.group_id,
        body.weekday,
        start_time,
        end_time,
        body.active.unwrap_or(true),
        actor.id
    )?;
    access::audit(
        &state,
        actor.id,
        "create",
        "training_schedule",
        Some(id),
        json!({"club_id": body.club_id, "weekday": body.weekday}),
    )
    .await?;
    let row = load_schedule(&state, id).await?;
    Ok(Json(schedule_json(&row)))
}

async fn load_schedule(state: &AppState, id: Uuid) -> Result<ScheduleRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        ScheduleRow,
        &format!("{SCHEDULE_SELECT} where id = $1"),
        id
    )?
    .ok_or(AppError::NotFound)
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct PatchSchedule {
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    group_id: Option<Option<Uuid>>,
    weekday: Option<i16>,
    start_time: Option<String>,
    end_time: Option<String>,
    active: Option<bool>,
}

async fn patch_schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchSchedule>,
) -> Result<Json<serde_json::Value>, AppError> {
    let current = load_schedule(&state, id).await?;
    require_schedule_admin(&actor, current.club_id)?;
    let weekday = body.weekday.unwrap_or(current.weekday);
    let (start_time, end_time) = validate_entry(
        weekday,
        body.start_time.as_deref().unwrap_or(&current.start_time),
        body.end_time.as_deref().unwrap_or(&current.end_time),
    )?;
    let group_id = body.group_id.unwrap_or(current.group_id);
    validate_club_group(&state, current.club_id, group_id).await?;
    dbq!(
        execute,
        pool & state.pool,
        r#"update training_schedule
           set group_id = $2, weekday = $3, start_time = $4, end_time = $5,
               active = $6, updated_at = now()
           where id = $1"#,
        id,
        group_id,
        weekday,
        start_time,
        end_time,
        body.active.unwrap_or(current.active)
    )?;
    access::audit(
        &state,
        actor.id,
        "update",
        "training_schedule",
        Some(id),
        json!({"club_id": current.club_id, "weekday": weekday}),
    )
    .await?;
    let row = load_schedule(&state, id).await?;
    Ok(Json(schedule_json(&row)))
}

async fn delete_schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let current = load_schedule(&state, id).await?;
    require_schedule_admin(&actor, current.club_id)?;
    dbq!(
        execute,
        pool & state.pool,
        "delete from training_schedule where id = $1",
        id
    )?;
    access::audit(
        &state,
        actor.id,
        "delete",
        "training_schedule",
        Some(id),
        json!({"club_id": current.club_id, "weekday": current.weekday}),
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}
