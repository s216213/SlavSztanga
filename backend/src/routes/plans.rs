use crate::access::require_staff;
use crate::error::AppError;
use crate::extract::Ready;
use crate::notify;
use crate::state::AppState;
use crate::validate::{self, notes};
use axum::{
    Json, Router,
    extract::{Path, State},
    routing::{get, post},
};
use chrono::{Datelike, Duration, Weekday};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/plans", get(list_plans).post(create_plan))
        .route(
            "/plans/{id}",
            get(get_plan).patch(patch_plan).delete(archive_plan),
        )
        .route("/plans/{id}/items", axum::routing::put(replace_items))
        .route("/plans/{id}/copy", post(copy_plan))
        .route("/plans/{id}/assign", post(assign_plan))
        .route("/week-templates", get(list_templates).post(create_template))
        .route(
            "/week-templates/{id}",
            axum::routing::patch(patch_template).delete(delete_template),
        )
        .route("/week-templates/{id}/copy", post(copy_template))
        .route("/week-templates/{id}/assign", post(assign_template))
        .route("/groups", get(list_groups).post(create_group))
        .route("/groups/{id}", axum::routing::patch(patch_group))
        .route("/athletes", get(list_athletes).post(create_athlete))
        .route("/athletes/{id}", get(get_athlete).patch(patch_athlete))
        .route(
            "/athletes/{id}/reset-password",
            post(reset_athlete_password),
        )
}

#[derive(Deserialize)]
struct NewPlan {
    name: String,
    kind: Option<String>,
    notes: Option<String>,
}

#[derive(Deserialize)]
struct PatchPlan {
    name: Option<String>,
    notes: Option<String>,
    kind: Option<String>,
}

#[derive(Deserialize)]
struct ItemIn {
    exercise_id: Uuid,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    percent_basis: Option<String>,
    rest_seconds: Option<i32>,
    notes: Option<String>,
}

#[derive(Deserialize)]
struct ItemsBody {
    items: Vec<ItemIn>,
}

#[derive(Deserialize)]
struct CopyBody {
    name: Option<String>,
}

#[derive(Deserialize)]
struct AssignBody {
    date: String,
    athlete_ids: Vec<Uuid>,
    group_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct TemplateDayIn {
    weekday: i32,
    plan_id: Uuid,
}

#[derive(Deserialize)]
struct NewTemplate {
    name: String,
    days: Vec<TemplateDayIn>,
}

#[derive(Deserialize)]
struct WeekAssign {
    week_start: String,
    athlete_ids: Vec<Uuid>,
    group_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct NewGroup {
    name: String,
    coach_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct PatchGroup {
    name: String,
}

#[derive(Deserialize)]
struct NewAthlete {
    login: String,
    display_name: String,
    password: Option<String>,
    sex: String,
    weight_category: Option<String>,
    group_id: Option<Uuid>,
    plan_visibility: Option<String>,
    coach_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct PatchAthlete {
    display_name: Option<String>,
    sex: Option<String>,
    weight_category: Option<String>,
    group_id: Option<Uuid>,
    plan_visibility: Option<String>,
    coach_id: Option<Uuid>,
}

#[derive(Serialize)]
struct PlanItemDto {
    id: Uuid,
    exercise_id: Uuid,
    exercise_name: String,
    category: String,
    record_lift: Option<String>,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    percent_basis: Option<String>,
    rest_seconds: i32,
    notes: String,
}

#[derive(Serialize)]
struct PlanDto {
    id: Uuid,
    name: String,
    kind: String,
    notes: String,
    archived: bool,
    items: Vec<PlanItemDto>,
}

#[derive(Serialize)]
struct PlanListItem {
    id: Uuid,
    name: String,
    kind: String,
    notes: String,
    archived: bool,
    item_count: i64,
}

#[derive(Serialize)]
struct CreatedAthlete {
    user: crate::state::UserDto,
    temporary_password: String,
}

#[derive(sqlx::FromRow)]
struct PlanRow {
    id: Uuid,
    coach_id: Uuid,
    name: String,
    kind: String,
    notes: String,
    archived_at: Option<chrono::DateTime<chrono::Utc>>,
}

#[derive(sqlx::FromRow)]
struct ItemRow {
    id: Uuid,
    exercise_id: Uuid,
    exercise_name: String,
    category: String,
    record_lift: Option<String>,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    percent_basis: Option<String>,
    rest_seconds: i32,
    notes: String,
}

async fn own_plan(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<PlanRow, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        PlanRow,
        r#"select id, coach_id, name, kind, notes, archived_at from plans where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.is_superadmin() || row.coach_id == actor.id {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

async fn list_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<PlanListItem>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            Option<chrono::DateTime<chrono::Utc>>,
            i64,
        ),
        r#"select p.id, p.name, p.kind, p.notes, p.archived_at,
                  (select count(*) from plan_items i where i.plan_id = p.id)
           from plans p
           where ($1::bool or p.coach_id = $2) and p.archived_at is null
           order by p.updated_at desc"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(
        rows.into_iter()
            .map(
                |(id, name, kind, notes, archived_at, item_count)| PlanListItem {
                    id,
                    name,
                    kind,
                    notes,
                    archived: archived_at.is_some(),
                    item_count,
                },
            )
            .collect(),
    ))
}

async fn create_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Json(body): Json<NewPlan>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa planu")?;
    let kind = plan_kind(body.kind.as_deref().unwrap_or("day"))?;
    let notes = notes(body.notes.as_deref().unwrap_or(""))?;
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into plans (coach_id, name, kind, notes) values ($1, $2, $3, $4) returning id"#,
        actor.id,
        name,
        kind,
        notes
    )?;
    load_plan(&state, id).await.map(Json)
}

async fn get_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    load_plan(&state, id).await.map(Json)
}

async fn patch_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<PatchPlan>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    let name = match body.name {
        Some(value) => Some(validate::trimmed(&value, 2, 120, "Nazwa planu")?),
        None => None,
    };
    let notes = match body.notes {
        Some(value) => Some(notes(&value)?),
        None => None,
    };
    let kind = match body.kind {
        Some(value) => Some(plan_kind(&value)?),
        None => None,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update plans set
             name = coalesce($2, name),
             notes = coalesce($3, notes),
             kind = coalesce($4, kind),
             updated_at = now()
           where id = $1"#,
        id,
        name,
        notes,
        kind
    )?;
    load_plan(&state, id).await.map(Json)
}

async fn archive_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    dbq!(
        execute,
        pool & state.pool,
        "update plans set archived_at = now(), updated_at = now() where id = $1",
        id
    )?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn replace_items(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<ItemsBody>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    if body.items.len() > 40 {
        return Err(AppError::validation("Plan może mieć do 40 ćwiczeń".into()));
    }
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "delete from plan_items where plan_id = $1", id)?;
    for (index, item) in body.items.iter().enumerate() {
        validate_item(item)?;
        let exists: Option<Uuid> = dbq!(scalar_opt, tx tx, "select id from exercises where id = $1 and archived_at is null", item.exercise_id)?;
        if exists.is_none() {
            return Err(AppError::validation(
                "Ćwiczenie nie istnieje albo jest w archiwum".into(),
            ));
        }
        dbq!(execute, tx tx, r#"insert into plan_items
               (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, rest_seconds, notes)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)"#, id, item.exercise_id, i32::try_from(index).unwrap_or(0), item.sets, item.reps, &item.load_type, crate::rules::round2(item.load_value), item.percent_basis.as_deref(), item.rest_seconds.unwrap_or(0), notes(item.notes.as_deref().unwrap_or(""))?)?;
    }
    dbq!(execute, tx tx, "update plans set updated_at = now() where id = $1", id)?;
    tx.commit().await?;
    load_plan(&state, id).await.map(Json)
}

async fn copy_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<CopyBody>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let source = own_plan(&state, &actor, id).await?;
    let name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 120, "Nazwa planu")?,
        None => format!("{} (kopia)", source.name),
    };
    let new_id = duplicate_plan(&state, &source, actor.id, &name, "day").await?;
    load_plan(&state, new_id).await.map(Json)
}

async fn assign_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<AssignBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    let date = validate::date(&body.date)?;
    let plan_id = if plan.kind == "template" {
        duplicate_plan(&state, &plan, actor.id, &plan.name, "day").await?
    } else {
        plan.id
    };
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, body.group_id).await?;
    let mut created = 0_i64;
    for athlete_id in athletes {
        let exists: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            r#"select id from plan_assignments
               where plan_id = $1 and athlete_id = $2 and assigned_date = $3"#,
            plan_id,
            athlete_id,
            date
        )?;
        if exists.is_some() {
            continue;
        }
        dbq!(
            execute,
            pool & state.pool,
            r#"insert into plan_assignments (plan_id, athlete_id, assigned_date, group_id)
               values ($1, $2, $3, $4)"#,
            plan_id,
            athlete_id,
            date,
            body.group_id
        )?;
        notify::notify_user(
            &state,
            athlete_id,
            "plan",
            "Nowy plan",
            &format!("{} · {}", plan.name, date.format("%Y-%m-%d")),
        )
        .await?;
        created += 1;
    }
    Ok(Json(
        serde_json::json!({"assigned": created, "plan_id": plan_id}),
    ))
}

async fn list_templates(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<serde_json::Value>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select id, name from week_templates
           where ($1::bool or coach_id = $2)
           order by name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut out = Vec::new();
    for (id, name) in rows {
        let days = template_days(&state, id).await?;
        out.push(serde_json::json!({"id": id, "name": name, "days": days}));
    }
    Ok(Json(out))
}

async fn create_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Json(body): Json<NewTemplate>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa szablonu")?;
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        "insert into week_templates (coach_id, name) values ($1, $2) returning id",
        actor.id,
        name
    )?;
    save_template_days(&state, &actor, id, &body.days).await?;
    Ok(Json(serde_json::json!({"id": id})))
}

async fn patch_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<NewTemplate>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa szablonu")?;
    dbq!(
        execute,
        pool & state.pool,
        "update week_templates set name = $2 where id = $1",
        id,
        name
    )?;
    save_template_days(&state, &actor, id, &body.days).await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn delete_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    dbq!(
        execute,
        pool & state.pool,
        "delete from week_templates where id = $1",
        id
    )?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn copy_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<CopyBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (coach_id, name) = require_template(&state, &actor, id).await?;
    let _ = coach_id;
    let copy_name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 80, "Nazwa szablonu")?,
        None => format!("{name} (kopia)"),
    };
    let new_id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        "insert into week_templates (coach_id, name) values ($1, $2) returning id",
        actor.id,
        copy_name
    )?;
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid),
        "select weekday, plan_id from week_template_days where template_id = $1",
        id
    )?;
    for (weekday, plan_id) in days {
        let source = own_plan(&state, &actor, plan_id).await?;
        let copied = duplicate_plan(&state, &source, actor.id, &source.name, &source.kind).await?;
        dbq!(
            execute,
            pool & state.pool,
            "insert into week_template_days (template_id, weekday, plan_id) values ($1, $2, $3)",
            new_id,
            weekday,
            copied
        )?;
    }
    Ok(Json(serde_json::json!({"id": new_id})))
}

async fn assign_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<WeekAssign>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    let start = validate::date(&body.week_start)?;
    if start.weekday() != Weekday::Mon {
        return Err(AppError::validation(
            "Tydzień musi zaczynać się w poniedziałek".into(),
        ));
    }
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid),
        "select weekday, plan_id from week_template_days where template_id = $1",
        id
    )?;
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, body.group_id).await?;
    let mut created = 0_i64;
    for (weekday, plan_id) in days {
        let plan = own_plan(&state, &actor, plan_id).await?;
        let date = start + Duration::days(i64::from(weekday - 1));
        let snapshot = duplicate_plan(
            &state,
            &plan,
            actor.id,
            &format!("{} · {}", plan.name, date.format("%Y-%m-%d")),
            "day",
        )
        .await?;
        for athlete_id in &athletes {
            dbq!(
                execute,
                pool & state.pool,
                r#"insert into plan_assignments (plan_id, athlete_id, assigned_date, group_id)
                   values ($1, $2, $3, $4)"#,
                snapshot,
                athlete_id,
                date,
                body.group_id
            )?;
            notify::notify_user(
                &state,
                *athlete_id,
                "plan",
                "Nowy plan",
                &format!("{} · {}", plan.name, date.format("%Y-%m-%d")),
            )
            .await?;
            created += 1;
        }
    }
    Ok(Json(serde_json::json!({"assigned": created})))
}

async fn list_groups(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<serde_json::Value>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String),
        r#"select id, coach_id, name from groups
           where ($1::bool or coach_id = $2)
           order by name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(
        rows.into_iter()
            .map(|(id, coach_id, name)| serde_json::json!({"id": id, "coach_id": coach_id, "name": name}))
            .collect(),
    ))
}

async fn create_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Json(body): Json<NewGroup>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let coach_id = if actor.is_superadmin() {
        body.coach_id.unwrap_or(actor.id)
    } else {
        actor.id
    };
    if !actor.is_superadmin() && coach_id != actor.id {
        return Err(AppError::NotFound);
    }
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa grupy")?;
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        "insert into groups (coach_id, name) values ($1, $2) returning id",
        coach_id,
        &name
    )?;
    Ok(Json(
        serde_json::json!({"id": id, "name": name, "coach_id": coach_id}),
    ))
}

async fn patch_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<PatchGroup>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let owner: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select coach_id from groups where id = $1",
        id
    )?;
    let Some(owner) = owner else {
        return Err(AppError::NotFound);
    };
    if !actor.is_superadmin() && owner != actor.id {
        return Err(AppError::NotFound);
    }
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa grupy")?;
    dbq!(
        execute,
        pool & state.pool,
        "update groups set name = $2 where id = $1",
        id,
        &name
    )?;
    Ok(Json(serde_json::json!({"id": id, "name": name})))
}

async fn list_athletes(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<crate::access::AthleteRow>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        crate::access::AthleteRow,
        r#"select a.user_id, a.coach_id, a.group_id, a.weight_category, a.plan_visibility,
                  u.display_name, u.login, u.sex, g.name as group_name
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           where ($1::bool or a.coach_id = $2) and u.blocked = false
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(rows))
}

async fn get_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<crate::access::AthleteRow>, AppError> {
    Ok(Json(
        crate::access::require_athlete(&state, &actor, id).await?,
    ))
}

async fn create_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Json(body): Json<NewAthlete>,
) -> Result<Json<CreatedAthlete>, AppError> {
    require_staff(&actor)?;
    let coach_id = if actor.is_superadmin() {
        body.coach_id.unwrap_or(actor.id)
    } else if body.coach_id.is_some_and(|id| id != actor.id) {
        return Err(AppError::NotFound);
    } else {
        actor.id
    };
    let password = match body.password {
        Some(value) => value,
        None => crate::auth::generate_password(),
    };
    let user = crate::accounts::create_user(
        &state,
        crate::accounts::NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "athlete".into(),
            sex: Some(body.sex),
            must_change_password: true,
            has_athlete_profile: true,
        },
    )
    .await?;
    crate::accounts::ensure_athlete(
        &state,
        user.id,
        coach_id,
        body.group_id,
        body.weight_category,
        body.plan_visibility,
    )
    .await?;
    if actor.is_superadmin() {
        crate::access::audit(
            &state,
            actor.id,
            "create",
            "user",
            Some(user.id),
            serde_json::json!({"role": "athlete"}),
        )
        .await?;
    }
    Ok(Json(CreatedAthlete {
        user: crate::state::UserDto::from(&user),
        temporary_password: password,
    }))
}

async fn patch_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    Json(body): Json<PatchAthlete>,
) -> Result<Json<crate::access::AthleteRow>, AppError> {
    let current = crate::access::require_athlete(&state, &actor, id).await?;
    if actor.id == id && !actor.is_staff() {
        if body.group_id.is_some() || body.plan_visibility.is_some() || body.coach_id.is_some() {
            return Err(AppError::Forbidden);
        }
    } else {
        require_staff(&actor)?;
    }
    if let Some(name) = body.display_name {
        let name = validate::trimmed(&name, 2, 80, "Imię i nazwisko")?;
        dbq!(
            execute,
            pool & state.pool,
            "update users set display_name = $2, updated_at = now() where id = $1",
            id,
            name
        )?;
    }
    if let Some(sex) = body.sex {
        if sex != "male" && sex != "female" {
            return Err(AppError::validation("Płeć: male albo female".into()));
        }
        dbq!(
            execute,
            pool & state.pool,
            "update users set sex = $2, updated_at = now() where id = $1",
            id,
            sex
        )?;
    }
    let coach_id = if actor.is_superadmin() {
        body.coach_id.unwrap_or(current.coach_id)
    } else {
        current.coach_id
    };
    crate::accounts::ensure_athlete(
        &state,
        id,
        coach_id,
        body.group_id.or(current.group_id),
        body.weight_category.or(current.weight_category),
        body.plan_visibility.or(Some(current.plan_visibility)),
    )
    .await?;
    get_athlete(State(state), Ready(actor), Path(id)).await
}

async fn reset_athlete_password(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    crate::access::require_athlete(&state, &actor, id).await?;
    let password = crate::auth::generate_password();
    crate::accounts::set_password(&state, id, &password, true).await?;
    if actor.is_superadmin() {
        crate::access::audit(
            &state,
            actor.id,
            "reset_password",
            "user",
            Some(id),
            serde_json::json!({}),
        )
        .await?;
    }
    Ok(Json(serde_json::json!({"temporary_password": password})))
}

async fn load_plan(state: &AppState, id: Uuid) -> Result<PlanDto, AppError> {
    let plan = dbq!(
        fetch_optional,
        pool & state.pool,
        PlanRow,
        "select id, coach_id, name, kind, notes, archived_at from plans where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let items = dbq!(
        fetch_all,
        pool & state.pool,
        ItemRow,
        r#"select i.id, i.exercise_id, e.name as exercise_name, e.category, e.record_lift,
                  i.sets, i.reps, i.load_type, i.load_value, i.percent_basis, i.rest_seconds, i.notes
           from plan_items i
           join exercises e on e.id = i.exercise_id
           where i.plan_id = $1
           order by i.sort_order"#,
        id
    )?;
    Ok(PlanDto {
        id: plan.id,
        name: plan.name,
        kind: plan.kind,
        notes: plan.notes,
        archived: plan.archived_at.is_some(),
        items: items
            .into_iter()
            .map(|item| PlanItemDto {
                id: item.id,
                exercise_id: item.exercise_id,
                exercise_name: item.exercise_name,
                category: item.category,
                record_lift: item.record_lift,
                sets: item.sets,
                reps: item.reps,
                load_type: item.load_type,
                load_value: item.load_value,
                percent_basis: item.percent_basis,
                rest_seconds: item.rest_seconds,
                notes: item.notes,
            })
            .collect(),
    })
}

async fn duplicate_plan(
    state: &AppState,
    source: &PlanRow,
    coach_id: Uuid,
    name: &str,
    kind: &str,
) -> Result<Uuid, AppError> {
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(scalar_one, tx tx, r#"insert into plans (coach_id, name, kind, notes)
           values ($1, $2, $3, $4) returning id"#, coach_id, name, kind, &source.notes)?;
    dbq!(execute, tx tx, r#"insert into plan_items
           (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, rest_seconds, notes)
           select $2, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, rest_seconds, notes
           from plan_items where plan_id = $1"#, source.id, id)?;
    tx.commit().await?;
    Ok(id)
}

async fn resolve_athletes(
    state: &AppState,
    actor: &crate::auth::Actor,
    athlete_ids: &[Uuid],
    group_id: Option<Uuid>,
) -> Result<Vec<Uuid>, AppError> {
    let mut ids = athlete_ids.to_vec();
    if let Some(group_id) = group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from groups where id = $1",
            group_id
        )?;
        let Some(owner) = owner else {
            return Err(AppError::NotFound);
        };
        if !actor.is_superadmin() && owner != actor.id {
            return Err(AppError::NotFound);
        }
        let members: Vec<Uuid> = dbq!(
            scalar_all,
            pool & state.pool,
            "select user_id from athletes where group_id = $1",
            group_id
        )?;
        ids.extend(members);
    }
    if ids.is_empty() {
        return Err(AppError::validation("Wskaż zawodnika albo grupę".into()));
    }
    ids.sort();
    ids.dedup();
    for id in &ids {
        crate::access::require_athlete(state, actor, *id).await?;
    }
    Ok(ids)
}

async fn require_template(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<(Uuid, String), AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String),
        "select coach_id, name from week_templates where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.is_superadmin() || row.0 == actor.id {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

async fn save_template_days(
    state: &AppState,
    actor: &crate::auth::Actor,
    template_id: Uuid,
    days: &[TemplateDayIn],
) -> Result<(), AppError> {
    if days.len() > 3 {
        return Err(AppError::validation(
            "Szablon tygodnia obejmuje poniedziałek, środę i piątek".into(),
        ));
    }
    dbq!(
        execute,
        pool & state.pool,
        "delete from week_template_days where template_id = $1",
        template_id
    )?;
    for day in days {
        if !matches!(day.weekday, 1 | 3 | 5) {
            return Err(AppError::validation(
                "Dzień szablonu to 1 (pon), 3 (śr) albo 5 (pt)".into(),
            ));
        }
        own_plan(state, actor, day.plan_id).await?;
        dbq!(
            execute,
            pool & state.pool,
            "insert into week_template_days (template_id, weekday, plan_id) values ($1, $2, $3)",
            template_id,
            day.weekday,
            day.plan_id
        )?;
    }
    Ok(())
}

async fn template_days(state: &AppState, id: Uuid) -> Result<Vec<serde_json::Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String),
        r#"select d.weekday, d.plan_id, p.name
           from week_template_days d
           join plans p on p.id = d.plan_id
           where d.template_id = $1
           order by d.weekday"#,
        id
    )?;
    Ok(rows
        .into_iter()
        .map(|(weekday, plan_id, name)| {
            serde_json::json!({"weekday": weekday, "plan_id": plan_id, "plan_name": name})
        })
        .collect())
}

fn plan_kind(value: &str) -> Result<String, AppError> {
    if matches!(value, "day" | "template") {
        Ok(value.to_string())
    } else {
        Err(AppError::validation(
            "Rodzaj planu: day albo template".into(),
        ))
    }
}

fn validate_item(item: &ItemIn) -> Result<(), AppError> {
    if !(1..=50).contains(&item.sets) || !(0..=100).contains(&item.reps) {
        return Err(AppError::validation("Serie 1–50, powtórzenia 0–100".into()));
    }
    let rest = item.rest_seconds.unwrap_or(0);
    if !(0..=3600).contains(&rest) {
        return Err(AppError::validation("Przerwa 0–3600 sekund".into()));
    }
    if item.load_type != "kg" && item.load_type != "percent" {
        return Err(AppError::validation("Obciążenie: kg albo percent".into()));
    }
    validate::kg(item.load_value, "Obciążenie")?;
    if item.load_type == "percent" && item.load_value > 200.0 {
        return Err(AppError::validation(
            "Procent rekordu może mieć do 200".into(),
        ));
    }
    if let Some(basis) = &item.percent_basis {
        validate::record_lift(basis)?;
    }
    Ok(())
}
