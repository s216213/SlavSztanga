use crate::access::require_staff;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify;
use crate::sessions::{self, SessionFields};
use crate::state::AppState;
use crate::validate::{self, notes};
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use chrono::{Datelike, Duration, NaiveDate, Weekday};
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
        .route("/plans/{id}/restore", post(restore_plan))
        .route("/assignments", get(list_assignments))
        .route("/assignments/copy-week", post(copy_week))
        .route(
            "/assignments/{id}",
            axum::routing::patch(patch_assignment).delete(archive_assignment),
        )
        .route("/assignments/{id}/restore", post(restore_assignment))
        .route("/week-templates", get(list_templates).post(create_template))
        .route(
            "/week-templates/{id}",
            axum::routing::patch(patch_template).delete(delete_template),
        )
        .route("/week-templates/{id}/copy", post(copy_template))
        .route("/week-templates/{id}/assign", post(assign_template))
        .route("/week-templates/{id}/preview", post(preview_template))
        .route("/groups", get(list_groups).post(create_group))
        .route(
            "/groups/{id}",
            axum::routing::patch(patch_group).delete(delete_group),
        )
        .route(
            "/groups/{id}/members",
            axum::routing::put(set_group_members),
        )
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
    /// Idempotencja kolejki offline: ponowna wysyłka zwraca ten sam plan.
    #[serde(default)]
    client_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct PatchPlan {
    name: Option<String>,
    notes: Option<String>,
    kind: Option<String>,
    /// Wersja planu, na której oparto edycję (offline). Gdy serwer ma
    /// nowszą, zapis z kolejki dostaje 409 — serwer wygrywa, szkic
    /// zostaje na telefonie do ręcznego rozstrzygnięcia.
    #[serde(default)]
    base_updated_at: Option<String>,
}

#[derive(Deserialize)]
struct ItemIn {
    exercise_id: Uuid,
    sets: i32,
    reps: i32,
    load_type: String,
    load_value: f64,
    percent_basis: Option<String>,
    #[serde(default)]
    percent_exercise_id: Option<Uuid>,
    rest_seconds: Option<i32>,
    notes: Option<String>,
    #[serde(default)]
    tempo: Option<String>,
    #[serde(default)]
    complex_key: Option<String>,
    #[serde(default)]
    set_loads: Option<Vec<f64>>,
    /// Sekcja planu dnia: "warmup" (rozgrzewka) albo "main" (trening
    /// główny, domyślnie — stary klient bez pola działa bez zmian).
    #[serde(default)]
    section: Option<String>,
}

#[derive(Deserialize)]
struct ItemsBody {
    items: Vec<ItemIn>,
    #[serde(default)]
    base_updated_at: Option<String>,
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
    /// Idempotencja kolejki offline przypisania.
    #[serde(default)]
    client_id: Option<Uuid>,
    #[serde(flatten)]
    fields: SessionFields,
}

#[derive(Deserialize)]
struct TemplateDayIn {
    weekday: i32,
    plan_id: Uuid,
    #[serde(flatten, default)]
    fields: SessionFields,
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
    /// Liczba kolejnych tygodni 1–16 (brak = 1, jak dotychczas).
    #[serde(default)]
    weeks: Option<i32>,
}

#[derive(Deserialize)]
struct WeekPreview {
    week_start: String,
    #[serde(default)]
    weeks: Option<i32>,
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
struct GroupMembers {
    athlete_ids: Vec<Uuid>,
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
    #[serde(default)]
    birth_date: Option<String>,
    #[serde(default)]
    training_days: Option<String>,
}

#[derive(Deserialize)]
struct PatchAthlete {
    display_name: Option<String>,
    sex: Option<String>,
    weight_category: Option<String>,
    group_id: Option<Uuid>,
    plan_visibility: Option<String>,
    coach_id: Option<Uuid>,
    #[serde(default)]
    birth_date: Option<String>,
    #[serde(default)]
    training_days: Option<String>,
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
    percent_exercise_id: Option<Uuid>,
    percent_exercise_name: Option<String>,
    rest_seconds: i32,
    notes: String,
    tempo: String,
    complex_key: String,
    set_loads: Vec<f64>,
    section: String,
}

#[derive(Serialize)]
struct PlanDto {
    id: Uuid,
    name: String,
    kind: String,
    notes: String,
    archived: bool,
    /// Wersja do wykrywania konfliktów edycji offline (base_updated_at).
    updated_at: chrono::DateTime<chrono::Utc>,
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
    updated_at: chrono::DateTime<chrono::Utc>,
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
    updated_at: chrono::DateTime<chrono::Utc>,
}

/// Konflikt edycji offline: serwer ma nowszą wersję planu niż ta,
/// na której trener oparł szkic. Sekunda tolerancji na zaokrąglenia
/// zapisu czasu (SQLite trzyma milisekundy).
fn check_base_version(plan: &PlanRow, base: Option<&str>) -> Result<(), AppError> {
    let Some(base) = base else { return Ok(()) };
    let Ok(base) = chrono::DateTime::parse_from_rfc3339(base) else {
        return Ok(());
    };
    if plan.updated_at > base.with_timezone(&chrono::Utc) + chrono::Duration::seconds(1) {
        return Err(AppError::conflict(
            "Plan zmienił się na serwerze, gdy byłeś offline. Szkic został na telefonie — otwórz plan i zapisz ponownie, jeśli Twoja wersja ma wygrać.".into(),
        ));
    }
    Ok(())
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
    percent_exercise_id: Option<Uuid>,
    percent_exercise_name: Option<String>,
    rest_seconds: i32,
    notes: String,
    tempo: String,
    complex_key: String,
    set_loads: String,
    section: String,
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
        r#"select id, coach_id, name, kind, notes, archived_at, updated_at from plans where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.can_manage_coach(row.coach_id) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

#[derive(Deserialize)]
struct PlanQuery {
    archived: Option<bool>,
    include_archived: Option<bool>,
}

async fn list_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<PlanQuery>,
) -> Result<Json<Vec<PlanListItem>>, AppError> {
    require_staff(&actor)?;
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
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
            chrono::DateTime<chrono::Utc>,
        ),
        r#"select p.id, p.name, p.kind, p.notes, p.archived_at,
                  (select count(*) from plan_items i where i.plan_id = p.id), p.updated_at
           from plans p
           where ($1::bool or p.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))
             and (($3::bool and p.archived_at is null) or ($4::bool and p.archived_at is not null))
           order by p.updated_at desc"#,
        actor.is_superadmin(),
        actor.id,
        filter.show_active,
        filter.show_archived
    )?;
    Ok(Json(
        rows.into_iter()
            .map(
                |(id, name, kind, notes, archived_at, item_count, updated_at)| PlanListItem {
                    id,
                    name,
                    kind,
                    notes,
                    archived: archived_at.is_some(),
                    item_count,
                    updated_at,
                },
            )
            .collect(),
    ))
}

async fn create_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewPlan>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa planu")?;
    let kind = plan_kind(body.kind.as_deref().unwrap_or("day"))?;
    let notes = notes(body.notes.as_deref().unwrap_or(""))?;
    // Kolejka offline: ten sam client_id = ten sam plan, bez duplikatu.
    if let Some(client_id) = body.client_id {
        if let Some(existing) = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from plans where coach_id = $1 and client_id = $2",
            actor.id,
            client_id
        )? {
            return load_plan(&state, existing).await.map(Json);
        }
    }
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into plans (coach_id, name, kind, notes, client_id) values ($1, $2, $3, $4, $5) returning id"#,
        actor.id,
        &name,
        &kind,
        notes,
        body.client_id
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "plan",
        Some(id),
        serde_json::json!({"name": name, "kind": kind}),
    )
    .await?;
    tx.commit().await?;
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
    ValidatedJson(body): ValidatedJson<PatchPlan>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    check_base_version(&plan, body.base_updated_at.as_deref())?;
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
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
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
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "plan",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, id).await.map(Json)
}

async fn archive_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plans set archived_at = now(), updated_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "archive",
        "plan",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn restore_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plans set archived_at = null, updated_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "restore",
        "plan",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn replace_items(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ItemsBody>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    check_base_version(&plan, body.base_updated_at.as_deref())?;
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
        let basis = resolve_basis(&mut tx, item).await?;
        let loads = encode_loads(item)?;
        let tempo = notes(item.tempo.as_deref().unwrap_or(""))?;
        if tempo.chars().count() > 20 {
            return Err(AppError::validation("Tempo może mieć do 20 znaków".into()));
        }
        let section = match item.section.as_deref() {
            None | Some("main") => "main",
            Some("warmup") => "warmup",
            _ => {
                return Err(AppError::validation(
                    "Sekcja ćwiczenia to rozgrzewka albo trening główny".into(),
                ));
            }
        };
        let complex = item.complex_key.clone().unwrap_or_default();
        if complex.chars().count() > 20 {
            return Err(AppError::validation(
                "Oznaczenie kompleksu może mieć do 20 znaków".into(),
            ));
        }
        dbq!(execute, tx tx, r#"insert into plan_items
               (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis,
                rest_seconds, notes, percent_exercise_id, tempo, complex_key, set_loads, section)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15)"#, id, item.exercise_id, i32::try_from(index).unwrap_or(0), item.sets, item.reps, &item.load_type, crate::rules::round2(item.load_value), basis.as_deref(), item.rest_seconds.unwrap_or(0), notes(item.notes.as_deref().unwrap_or(""))?, item.percent_exercise_id, tempo, complex, loads, section)?;
    }
    dbq!(execute, tx tx, "update plans set updated_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update_items",
        "plan",
        Some(id),
        serde_json::json!({"items": body.items.len()}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, id).await.map(Json)
}

async fn copy_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CopyBody>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let source = own_plan(&state, &actor, id).await?;
    let name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 120, "Nazwa planu")?,
        None => format!("{} (kopia)", source.name),
    };
    let mut tx = state.pool.begin().await?;
    let new_id = duplicate_plan_tx(&mut tx, &source, actor.id, &name, "day").await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "copy",
        "plan",
        Some(new_id),
        serde_json::json!({"source_id": id, "name": name}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, new_id).await.map(Json)
}

async fn assign_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<AssignBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    if plan.archived_at.is_some() {
        return Err(AppError::validation(
            "Plan jest w archiwum — przywróć go przed przypisaniem".into(),
        ));
    }
    let date = validate::date(&body.date)?;
    let meta = sessions::validate(&body.fields)?;
    // Zawodników rozwiązujemy przed zapisem: błąd nie zostawia kopii planu
    // ani części przypisań.
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, body.group_id).await?;
    // Kolejka offline: przypisanie z tym client_id już doszło — nie
    // dublujemy przypisań ani powiadomień (ważne przy planie-szablonie,
    // który przy każdym przypisaniu tworzy kopię dnia).
    if let Some(client_id) = body.client_id {
        let done: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from plan_assignments where client_id = $1 limit 1",
            client_id
        )?;
        if done.is_some() {
            return Ok(Json(
                serde_json::json!({"assigned": 0, "plan_id": plan.id, "duplicate": true}),
            ));
        }
    }
    let mut tx = state.pool.begin().await?;
    let plan_id = if plan.kind == "template" {
        duplicate_plan_tx(&mut tx, &plan, actor.id, &plan.name, "day").await?
    } else {
        plan.id
    };
    let mut created: Vec<(Uuid, Uuid)> = Vec::new();
    for athlete_id in athletes {
        let exists: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
            r#"select id from plan_assignments
               where plan_id = $1 and athlete_id = $2 and assigned_date = $3
                 and archived_at is null and session_type = $4
                 and coalesce(starts_at_time, '') = coalesce($5, '')"#,
            plan_id,
            athlete_id,
            date,
            &meta.session_type,
            &meta.starts_at_time
        )?;
        if exists.is_some() {
            continue;
        }
        let assignment_id: Uuid = dbq!(
            scalar_one,
            tx tx,
            r#"insert into plan_assignments
               (plan_id, athlete_id, assigned_date, group_id, location_type, location_name,
                session_type, starts_at_time, source, created_by, client_id)
               values ($1, $2, $3, $4, $5, $6, $7, $8, 'coach', $9, $10) returning id"#,
            plan_id,
            athlete_id,
            date,
            body.group_id,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time,
            actor.id,
            body.client_id
        )?;
        created.push((athlete_id, assignment_id));
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "assign",
        "plan",
        Some(plan_id),
        serde_json::json!({
            "date": date, "assigned": created.len(),
            "location_type": meta.location_type, "session_type": meta.session_type,
        }),
    )
    .await?;
    tx.commit().await?;
    for (athlete_id, assignment_id) in &created {
        if let Err(err) = notify::notify_user(
            &state,
            *athlete_id,
            "plan",
            "Nowy plan",
            &format!(
                "{} · {} · {}",
                plan.name,
                meta.label(),
                date.format("%Y-%m-%d")
            ),
            Some(notify::EntityRef::plan_assignment(*assignment_id, date)),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie o planie nie wyszło");
        }
    }
    Ok(Json(
        serde_json::json!({"assigned": created.len(), "plan_id": plan_id}),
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
           where ($1::bool or coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = coach_id))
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
    ValidatedJson(body): ValidatedJson<NewTemplate>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa szablonu")?;
    validate_template_days(&body.days)?;
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into week_templates (coach_id, name) values ($1, $2) returning id",
        actor.id,
        &name
    )?;
    save_template_days_tx(&mut tx, &actor, id, &body.days).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "week_template",
        Some(id),
        serde_json::json!({"name": name, "days": body.days.len()}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"id": id})))
}

async fn patch_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<NewTemplate>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa szablonu")?;
    validate_template_days(&body.days)?;
    // Nazwa i dni w jednej transakcji: błąd nie niszczy poprzedniego szablonu.
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update week_templates set name = $2 where id = $1",
        id,
        &name
    )?;
    save_template_days_tx(&mut tx, &actor, id, &body.days).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "week_template",
        Some(id),
        serde_json::json!({"name": name, "days": body.days.len()}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn delete_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "delete from week_templates where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "week_template",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn copy_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CopyBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_coach_id, name) = require_template(&state, &actor, id).await?;
    let copy_name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 80, "Nazwa szablonu")?,
        None => format!("{name} (kopia)"),
    };
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, Option<String>),
        r#"select weekday, plan_id, location_type, location_name, session_type, starts_at_time
           from week_template_days where template_id = $1 order by weekday, sort_order"#,
        id
    )?;
    let mut sources = Vec::new();
    for (weekday, plan_id, location_type, location_name, session_type, starts_at_time) in days {
        sources.push((
            weekday,
            own_plan(&state, &actor, plan_id).await?,
            location_type,
            location_name,
            session_type,
            starts_at_time,
        ));
    }
    let mut tx = state.pool.begin().await?;
    let new_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into week_templates (coach_id, name) values ($1, $2) returning id",
        actor.id,
        &copy_name
    )?;
    for (index, (weekday, source, location_type, location_name, session_type, starts_at_time)) in
        sources.iter().enumerate()
    {
        let copied =
            duplicate_plan_tx(&mut tx, source, actor.id, &source.name, &source.kind).await?;
        dbq!(
            execute,
            tx tx,
            r#"insert into week_template_days
               (template_id, weekday, plan_id, location_type, location_name,
                session_type, starts_at_time, sort_order)
               values ($1, $2, $3, $4, $5, $6, $7, $8)"#,
            new_id,
            weekday,
            copied,
            location_type,
            location_name,
            session_type,
            starts_at_time,
            i32::try_from(index).unwrap_or(0)
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "copy",
        "week_template",
        Some(new_id),
        serde_json::json!({"source_id": id, "name": copy_name}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"id": new_id})))
}

fn template_weeks(weeks: Option<i32>) -> Result<i32, AppError> {
    let weeks = weeks.unwrap_or(1);
    if !(1..=16).contains(&weeks) {
        return Err(AppError::validation(
            "Szablon można przypisać na 1–16 tygodni".into(),
        ));
    }
    Ok(weeks)
}

fn template_week_start(raw: &str) -> Result<NaiveDate, AppError> {
    let start = validate::date(raw)?;
    if start.weekday() != Weekday::Mon {
        return Err(AppError::validation(
            "Tydzień musi zaczynać się w poniedziałek".into(),
        ));
    }
    Ok(start)
}

/// Podgląd dat zastosowania szablonu na N tygodni (bez zapisu): trener widzi
/// dokładne daty sesji przed przypisaniem.
async fn preview_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<WeekPreview>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name) = require_template(&state, &actor, id).await?;
    let start = template_week_start(&body.week_start)?;
    let weeks = template_weeks(body.weeks)?;
    let days = template_days(&state, id).await?;
    if days.is_empty() {
        return Err(AppError::validation("Szablon nie ma żadnego dnia".into()));
    }
    let mut sessions_out = Vec::new();
    for week in 0..weeks {
        let week_start = start + Duration::days(i64::from(week) * 7);
        for day in &days {
            let weekday = day["weekday"].as_i64().unwrap_or(1);
            let date = week_start + Duration::days(weekday - 1);
            sessions_out.push(serde_json::json!({
                "week": week + 1,
                "week_start": week_start,
                "date": date,
                "weekday": weekday,
                "plan_id": day["plan_id"],
                "plan_name": day["plan_name"],
                "location_type": day["location_type"],
                "location_label": day["location_label"],
                "location_name": day["location_name"],
                "session_type": day["session_type"],
                "starts_at_time": day["starts_at_time"],
            }));
        }
    }
    Ok(Json(serde_json::json!({
        "template_id": id,
        "template_name": name,
        "week_start": start,
        "weeks": weeks,
        "sessions_per_week": days.len(),
        "total_sessions": sessions_out.len(),
        "sessions": sessions_out,
    })))
}

/// Przypisanie szablonu tygodnia na 1–16 tygodni. Anty-duplikat: ten sam
/// szablon + zawodnik + poniedziałek tygodnia jest stosowany tylko raz
/// (week_template_applications); pominięte tygodnie raportujemy w odpowiedzi.
/// Zawodnik dostaje JEDNO powiadomienie zbiorcze, nie per sesja.
async fn assign_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<WeekAssign>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, template_name) = require_template(&state, &actor, id).await?;
    let start = template_week_start(&body.week_start)?;
    let weeks = template_weeks(body.weeks)?;
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, Option<String>),
        r#"select weekday, plan_id, location_type, location_name, session_type, starts_at_time
           from week_template_days where template_id = $1 order by weekday, sort_order"#,
        id
    )?;
    if days.is_empty() {
        return Err(AppError::validation("Szablon nie ma żadnego dnia".into()));
    }
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, body.group_id).await?;
    let mut plans = Vec::new();
    for (weekday, plan_id, location_type, location_name, session_type, starts_at_time) in days {
        let plan = own_plan(&state, &actor, plan_id).await?;
        if plan.archived_at.is_some() {
            return Err(AppError::validation(format!(
                "Plan „{}” z szablonu jest w archiwum",
                plan.name
            )));
        }
        plans.push((
            weekday,
            plan,
            sessions::SessionMeta {
                location_type,
                location_name,
                session_type,
                starts_at_time,
            },
        ));
    }
    let mut tx = state.pool.begin().await?;
    let mut created_per_athlete: Vec<(Uuid, usize, NaiveDate)> = Vec::new();
    let mut skipped_weeks = 0_i64;
    let mut assigned = 0_i64;
    for athlete_id in &athletes {
        let mut athlete_created = 0_usize;
        let mut first_date: Option<NaiveDate> = None;
        for week in 0..weeks {
            let week_start = start + Duration::days(i64::from(week) * 7);
            let already: Option<Uuid> = dbq!(
                scalar_opt,
                tx tx,
                r#"select id from week_template_applications
                   where template_id = $1 and athlete_id = $2 and week_start = $3"#,
                id,
                athlete_id,
                week_start
            )?;
            if already.is_some() {
                skipped_weeks += 1;
                continue;
            }
            dbq!(
                execute,
                tx tx,
                r#"insert into week_template_applications
                   (template_id, athlete_id, week_start, weeks, created_by)
                   values ($1, $2, $3, $4, $5)"#,
                id,
                athlete_id,
                week_start,
                weeks,
                actor.id
            )?;
            for (weekday, plan, meta) in &plans {
                let date = week_start + Duration::days(i64::from(weekday - 1));
                let snapshot = duplicate_plan_tx(
                    &mut tx,
                    plan,
                    actor.id,
                    &format!("{} · {}", plan.name, date.format("%Y-%m-%d")),
                    "day",
                )
                .await?;
                dbq!(
                    execute,
                    tx tx,
                    r#"insert into plan_assignments
                       (plan_id, athlete_id, assigned_date, group_id, location_type,
                        location_name, session_type, starts_at_time, source, created_by)
                       values ($1, $2, $3, $4, $5, $6, $7, $8, 'template', $9)"#,
                    snapshot,
                    athlete_id,
                    date,
                    body.group_id,
                    &meta.location_type,
                    &meta.location_name,
                    &meta.session_type,
                    &meta.starts_at_time,
                    actor.id
                )?;
                athlete_created += 1;
                assigned += 1;
                first_date = Some(first_date.map_or(date, |current| current.min(date)));
            }
        }
        if athlete_created > 0 {
            created_per_athlete.push((*athlete_id, athlete_created, first_date.unwrap_or(start)));
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "assign",
        "week_template",
        Some(id),
        serde_json::json!({
            "week_start": start, "weeks": weeks,
            "assigned": assigned, "skipped_weeks": skipped_weeks,
        }),
    )
    .await?;
    tx.commit().await?;
    for (athlete_id, count, first_date) in &created_per_athlete {
        let weeks_label = if weeks == 1 {
            "1 tydzień".to_string()
        } else {
            format!("{weeks} tygodni")
        };
        if let Err(err) = notify::notify_user(
            &state,
            *athlete_id,
            "plan",
            "Nowy plan treningowy",
            &format!(
                "{template_name} · {count} sesji · {weeks_label} od {}",
                start.format("%Y-%m-%d")
            ),
            Some(notify::EntityRef::schedule(*first_date)),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie zbiorcze o szablonie nie wyszło");
        }
    }
    Ok(Json(serde_json::json!({
        "assigned": assigned,
        "weeks": weeks,
        "skipped_weeks": skipped_weeks,
        "athletes": created_per_athlete.len(),
    })))
}

async fn list_groups(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<serde_json::Value>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, Option<Uuid>, String),
        r#"select g.id, g.coach_id, g.name, g.club_id, u.display_name from groups g
           join users u on u.id = g.coach_id
           where ($1::bool or g.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = g.coach_id))
           order by g.name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    // Członkowie grup w jednym zapytaniu (bez N+1), zakres jak lista grup.
    let members = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        r#"select a.group_id, a.user_id from athletes a
           join groups g on g.id = a.group_id
           join users u on u.id = a.user_id
           where ($1::bool or g.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = g.coach_id))
             and u.blocked = false and u.archived_at is null
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(
        rows.into_iter()
            .map(|(id, coach_id, name, club_id, coach_name)| {
                let athlete_ids: Vec<Uuid> = members
                    .iter()
                    .filter(|(group_id, _)| *group_id == id)
                    .map(|(_, athlete_id)| *athlete_id)
                    .collect();
                serde_json::json!({
                    "id": id,
                    "coach_id": coach_id,
                    "coach_name": coach_name,
                    "club_id": club_id,
                    "name": name,
                    "athlete_count": athlete_ids.len(),
                    "athlete_ids": athlete_ids,
                })
            })
            .collect(),
    ))
}

async fn create_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewGroup>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    // Trener tworzy grupę dla siebie; admin klubu także dla trenerów
    // swojego klubu, superadmin dla każdego.
    let coach_id = body.coach_id.unwrap_or(actor.id);
    if !actor.can_manage_coach(coach_id) {
        return Err(AppError::NotFound);
    }
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa grupy")?;
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into groups (coach_id, name, club_id)
           values ($1, $2, (select club_id from club_members where user_id = $1
                            order by case club_role when 'club_admin' then 0 when 'coach' then 1 else 2 end
                            limit 1))
           returning id"#,
        coach_id,
        &name
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "group",
        Some(id),
        serde_json::json!({"name": name, "coach_id": coach_id}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(
        serde_json::json!({"id": id, "name": name, "coach_id": coach_id}),
    ))
}

async fn patch_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchGroup>,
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
    if !actor.can_manage_coach(owner) {
        return Err(AppError::NotFound);
    }
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa grupy")?;
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update groups set name = $2 where id = $1",
        id,
        &name
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "group",
        Some(id),
        serde_json::json!({"name": name}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"id": id, "name": name})))
}

/// Grupa widoczna dla aktora: właściciel albo superadmin, inaczej 404
/// (nie zdradzamy cudzych grup).
async fn own_group(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<(Uuid, String), AppError> {
    let row: Option<(Uuid, String)> = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String),
        "select coach_id, name from groups where id = $1",
        id
    )?;
    let Some((owner, name)) = row else {
        return Err(AppError::NotFound);
    };
    if !actor.can_manage_coach(owner) {
        return Err(AppError::NotFound);
    }
    Ok((owner, name))
}

/// Usunięcie grupy NIE kasuje zawodników: odpinamy ich od grupy
/// (group_id = null), a przypisania planów/wydarzenia tracą tylko
/// powiązanie z grupą (FK on delete set null).
async fn delete_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name) = own_group(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    let detached = dbq!(
        execute,
        tx tx,
        "update athletes set group_id = null where group_id = $1",
        id
    )?
    .rows_affected();
    dbq!(execute, tx tx, "delete from groups where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "group",
        Some(id),
        serde_json::json!({"name": name, "detached_athletes": detached}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(
        serde_json::json!({"ok": true, "detached_athletes": detached}),
    ))
}

/// Ustawia skład grupy dokładnie na podaną listę: dopisani trafiają do
/// grupy, pominięci dotychczasowi członkowie zostają odpięci (konto i
/// dziennik bez zmian). Trener może przypisywać tylko swoich zawodników,
/// superadmin — wszystkich; cudzy zawodnik = błąd walidacji po polsku.
async fn set_group_members(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<GroupMembers>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (owner, name) = own_group(&state, &actor, id).await?;
    if body.athlete_ids.len() > 200 {
        return Err(AppError::validation(
            "Grupa może mieć co najwyżej 200 zawodników".into(),
        ));
    }
    let mut wanted: Vec<Uuid> = Vec::new();
    for athlete_id in &body.athlete_ids {
        if !wanted.contains(athlete_id) {
            wanted.push(*athlete_id);
        }
    }
    // Weryfikacja przed zapisem: każdy zawodnik istnieje i należy do
    // trenera grupy (superadmin może przypisać każdego).
    for athlete_id in &wanted {
        let coach: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from athletes where user_id = $1",
            athlete_id
        )?;
        match coach {
            None => {
                return Err(AppError::validation(
                    "Jeden z wybranych zawodników nie istnieje".into(),
                ));
            }
            Some(coach_id) if coach_id != owner && !actor.can_manage_coach(coach_id) => {
                return Err(AppError::validation(
                    "Możesz przypisać do grupy tylko swoich zawodników".into(),
                ));
            }
            _ => {}
        }
    }
    let mut tx = state.pool.begin().await?;
    let current: Vec<Uuid> = dbq!(
        fetch_all,
        tx tx,
        (Uuid,),
        "select user_id from athletes where group_id = $1",
        id
    )?
    .into_iter()
    .map(|(user_id,)| user_id)
    .collect();
    for athlete_id in &current {
        if !wanted.contains(athlete_id) {
            dbq!(
                execute,
                tx tx,
                "update athletes set group_id = null where user_id = $1 and group_id = $2",
                athlete_id,
                id
            )?;
        }
    }
    for athlete_id in &wanted {
        dbq!(
            execute,
            tx tx,
            "update athletes set group_id = $2 where user_id = $1",
            athlete_id,
            id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "set_members",
        "group",
        Some(id),
        serde_json::json!({"name": name, "athlete_ids": wanted}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({
        "id": id,
        "name": name,
        "athlete_count": wanted.len(),
        "athlete_ids": wanted,
    })))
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
                  u.display_name, u.login, u.sex, g.name as group_name,
                  a.birth_date, a.training_days, a.club_id, c.name as club_name
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           left join clubs c on c.id = a.club_id
           where ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id)) and u.blocked = false and u.archived_at is null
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
    ValidatedJson(body): ValidatedJson<NewAthlete>,
) -> Result<Json<CreatedAthlete>, AppError> {
    require_staff(&actor)?;
    // Trener zakłada zawodnika tylko pod siebie; admin klubu pod
    // dowolnego trenera swojego klubu, superadmin pod każdego.
    let coach_id = body.coach_id.unwrap_or(actor.id);
    if !actor.can_manage_coach(coach_id) {
        return Err(AppError::NotFound);
    }
    let password = match body.password {
        Some(value) => value,
        None => crate::auth::generate_password(),
    };
    // Profil walidujemy przed założeniem konta; konto, profil i audyt
    // powstają potem w jednej transakcji.
    let birth_date = parse_birth_date(body.birth_date.as_deref())?;
    let training_days = parse_training_days(body.training_days.as_deref())?;
    let user = crate::accounts::create_account(
        &state,
        crate::accounts::NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "athlete".into(),
            sex: Some(body.sex),
            must_change_password: true,
            has_athlete_profile: true,
            club_id: None,
            club_role: None,
        },
        Some(crate::accounts::AthleteSetup {
            coach_id: Some(coach_id),
            group_id: body.group_id,
            weight_category: body.weight_category,
            plan_visibility: body.plan_visibility,
            birth_date,
            training_days,
            club_id: None,
        }),
        Some((actor.id, serde_json::json!({"role": "athlete"}))),
    )
    .await?;
    Ok(Json(CreatedAthlete {
        user: crate::state::UserDto::from(&user),
        temporary_password: password,
    }))
}

async fn patch_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchAthlete>,
) -> Result<Json<crate::access::AthleteRow>, AppError> {
    let current = crate::access::require_athlete(&state, &actor, id).await?;
    if actor.id == id && !actor.is_staff() {
        if body.group_id.is_some() || body.plan_visibility.is_some() || body.coach_id.is_some() {
            return Err(AppError::Forbidden);
        }
    } else {
        require_staff(&actor)?;
    }
    let name = match body.display_name {
        Some(value) => Some(validate::trimmed(&value, 2, 80, "Imię i nazwisko")?),
        None => None,
    };
    if let Some(sex) = &body.sex {
        if sex != "male" && sex != "female" {
            return Err(AppError::validation("Płeć: male albo female".into()));
        }
    }
    let birth_date = match body.birth_date.as_deref() {
        Some(raw) => Some(parse_birth_date(Some(raw))?),
        None => None,
    };
    let training_days = parse_training_days(body.training_days.as_deref())?;
    // Przeniesienie zawodnika do innego trenera: superadmin zawsze,
    // admin klubu w obrębie klubu; zwykły trener nie przenosi.
    let coach_id = match body.coach_id {
        Some(next) if next != current.coach_id => {
            if actor.can_manage_coach(next)
                && (actor.is_superadmin() || actor.is_club_admin(current.club_id))
            {
                next
            } else {
                return Err(AppError::Forbidden);
            }
        }
        _ => current.coach_id,
    };
    let visibility_change = body.plan_visibility.clone();
    let mut tx = state.pool.begin().await?;
    if let Some(name) = name {
        dbq!(
            execute,
            tx tx,
            "update users set display_name = $2, updated_at = now() where id = $1",
            id,
            name
        )?;
    }
    if let Some(sex) = body.sex {
        dbq!(
            execute,
            tx tx,
            "update users set sex = $2, updated_at = now() where id = $1",
            id,
            sex
        )?;
    }
    crate::accounts::ensure_athlete_tx(
        &mut tx,
        id,
        coach_id,
        body.group_id.or(current.group_id),
        body.weight_category.or(current.weight_category),
        body.plan_visibility.or(Some(current.plan_visibility)),
        None,
    )
    .await?;
    crate::accounts::save_profile_tx(&mut tx, id, birth_date, training_days).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "athlete",
        Some(id),
        serde_json::json!({"plan_visibility": visibility_change}),
    )
    .await?;
    tx.commit().await?;
    get_athlete(State(state), Ready(actor), Path(id)).await
}

fn parse_birth_date(raw: Option<&str>) -> Result<Option<NaiveDate>, AppError> {
    match raw {
        Some(raw) if !raw.trim().is_empty() => Ok(Some(validate::date(raw)?)),
        _ => Ok(None),
    }
}

fn parse_training_days(raw: Option<&str>) -> Result<Option<String>, AppError> {
    match raw {
        Some(raw) => Ok(Some(validate::training_days(raw)?)),
        None => Ok(None),
    }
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
    crate::access::audit(
        &state,
        actor.id,
        "reset_password",
        "user",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    Ok(Json(serde_json::json!({"temporary_password": password})))
}

async fn load_plan(state: &AppState, id: Uuid) -> Result<PlanDto, AppError> {
    let plan = dbq!(
        fetch_optional,
        pool & state.pool,
        PlanRow,
        "select id, coach_id, name, kind, notes, archived_at, updated_at from plans where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let items = dbq!(
        fetch_all,
        pool & state.pool,
        ItemRow,
        r#"select i.id, i.exercise_id, e.name as exercise_name, e.category, e.record_lift,
                  i.sets, i.reps, i.load_type, i.load_value, i.percent_basis,
                  i.percent_exercise_id, src.name as percent_exercise_name,
                  i.rest_seconds, i.notes, i.tempo, i.complex_key, i.set_loads, i.section
           from plan_items i
           join exercises e on e.id = i.exercise_id
           left join exercises src on src.id = i.percent_exercise_id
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
        updated_at: plan.updated_at,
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
                percent_exercise_id: item.percent_exercise_id,
                percent_exercise_name: item.percent_exercise_name,
                rest_seconds: item.rest_seconds,
                notes: item.notes,
                tempo: item.tempo,
                complex_key: item.complex_key,
                set_loads: decode_loads(&item.set_loads),
                section: item.section,
            })
            .collect(),
    })
}

async fn duplicate_plan_tx(
    tx: &mut crate::pg::Tx<'_>,
    source: &PlanRow,
    coach_id: Uuid,
    name: &str,
    kind: &str,
) -> Result<Uuid, AppError> {
    let id: Uuid = dbq!(scalar_one, tx tx, r#"insert into plans (coach_id, name, kind, notes)
           values ($1, $2, $3, $4) returning id"#, coach_id, name, kind, &source.notes)?;
    dbq!(execute, tx tx, r#"insert into plan_items
           (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, rest_seconds, notes,
            percent_exercise_id, tempo, complex_key, set_loads, section)
           select $2, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, rest_seconds, notes,
                  percent_exercise_id, tempo, complex_key, set_loads, section
           from plan_items where plan_id = $1"#, source.id, id)?;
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
        if !actor.can_manage_coach(owner) {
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
    if actor.can_manage_coach(row.0) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

/// Szablon tygodnia: 1–21 sesji; tego samego dnia może być kilka sesji
/// (np. rano klub, wieczorem siłownia publiczna), każda z własnym miejscem.
fn validate_template_days(days: &[TemplateDayIn]) -> Result<(), AppError> {
    if days.is_empty() || days.len() > 21 {
        return Err(AppError::validation(
            "Szablon tygodnia ma od 1 do 21 sesji".into(),
        ));
    }
    for day in days {
        if !(1..=7).contains(&day.weekday) {
            return Err(AppError::validation(
                "Dzień szablonu to liczba 1 (poniedziałek) – 7 (niedziela)".into(),
            ));
        }
        sessions::validate(&day.fields)?;
    }
    Ok(())
}

async fn save_template_days_tx(
    tx: &mut crate::pg::Tx<'_>,
    actor: &crate::auth::Actor,
    template_id: Uuid,
    days: &[TemplateDayIn],
) -> Result<(), AppError> {
    validate_template_days(days)?;
    // Najpierw sprawdzamy wszystkie plany, dopiero potem kasujemy stare dni;
    // całość w transakcji wywołującego, więc błąd niczego nie niszczy.
    for day in days {
        let coach: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
            "select coach_id from plans where id = $1 and archived_at is null",
            day.plan_id
        )?;
        match coach {
            Some(coach) if actor.can_manage_coach(coach) => {}
            _ => {
                return Err(AppError::validation(
                    "Plan dnia szablonu nie istnieje, jest w archiwum albo należy do innego trenera"
                        .into(),
                ));
            }
        }
    }
    dbq!(
        execute,
        tx tx,
        "delete from week_template_days where template_id = $1",
        template_id
    )?;
    for (index, day) in days.iter().enumerate() {
        let meta = sessions::validate(&day.fields)?;
        dbq!(
            execute,
            tx tx,
            r#"insert into week_template_days
               (template_id, weekday, plan_id, location_type, location_name,
                session_type, starts_at_time, sort_order)
               values ($1, $2, $3, $4, $5, $6, $7, $8)"#,
            template_id,
            day.weekday,
            day.plan_id,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time,
            i32::try_from(index).unwrap_or(0)
        )?;
    }
    Ok(())
}

async fn template_days(state: &AppState, id: Uuid) -> Result<Vec<serde_json::Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, String, Option<String>),
        r#"select d.weekday, d.plan_id, p.name, d.location_type, d.location_name,
                  d.session_type, d.starts_at_time
           from week_template_days d
           join plans p on p.id = d.plan_id
           where d.template_id = $1
           order by d.weekday, d.sort_order"#,
        id
    )?;
    Ok(rows
        .into_iter()
        .map(
            |(
                weekday,
                plan_id,
                name,
                location_type,
                location_name,
                session_type,
                starts_at_time,
            )| {
                serde_json::json!({
                    "weekday": weekday, "plan_id": plan_id, "plan_name": name,
                    "location_type": location_type,
                    "location_label": sessions::location_label(&location_type),
                    "location_name": location_name,
                    "session_type": session_type,
                    "session_type_label": sessions::session_type_label(&session_type),
                    "starts_at_time": starts_at_time,
                })
            },
        )
        .collect())
}

#[derive(Deserialize)]
struct AssignmentQuery {
    archived: Option<bool>,
    include_archived: Option<bool>,
    athlete_id: Option<Uuid>,
    plan_id: Option<Uuid>,
}

#[derive(Deserialize)]
struct PatchAssignment {
    date: String,
    #[serde(flatten, default)]
    fields: SessionFields,
}

#[derive(Deserialize)]
struct CopyWeekBody {
    from: String,
    /// Poniedziałek tygodnia docelowego; brak = następny tydzień (jak dotychczas).
    #[serde(default)]
    to: Option<String>,
    athlete_ids: Vec<Uuid>,
}

async fn list_assignments(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AssignmentQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            Uuid,
            String,
            NaiveDate,
            Option<chrono::DateTime<chrono::Utc>>,
            String,
            String,
            String,
            Option<String>,
            String,
            String
        ),
        r#"select pa.id, pa.plan_id, p.name, pa.athlete_id, u.display_name, pa.assigned_date, pa.archived_at,
                  pa.location_type, pa.location_name, pa.session_type, pa.starts_at_time,
                  pa.source, pa.confirmation_status
           from plan_assignments pa
           join plans p on p.id = pa.plan_id
           join users u on u.id = pa.athlete_id
           where ($1::bool or p.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))
             and (($3::bool and pa.archived_at is null) or ($4::bool and pa.archived_at is not null))
             and ($5::uuid is null or pa.athlete_id = $5)
             and ($6::uuid is null or pa.plan_id = $6)
           order by pa.assigned_date desc
           limit 400"#,
        actor.is_superadmin(),
        actor.id,
        filter.show_active,
        filter.show_archived,
        query.athlete_id,
        query.plan_id
    )?;
    Ok(Json(serde_json::json!({
        "assignments": rows.into_iter().map(|(id, plan_id, plan_name, athlete_id, display_name, date, archived_at, location_type, location_name, session_type, starts_at_time, source, confirmation_status)| {
            serde_json::json!({
                "id": id,
                "plan_id": plan_id,
                "plan_name": plan_name,
                "athlete_id": athlete_id,
                "display_name": display_name,
                "date": date,
                "archived": archived_at.is_some(),
                "location_type": location_type,
                "location_label": sessions::location_label(&location_type),
                "location_name": location_name,
                "session_type": session_type,
                "session_type_label": sessions::session_type_label(&session_type),
                "starts_at_time": starts_at_time,
                "source": source,
                "confirmation_status": confirmation_status,
            })
        }).collect::<Vec<_>>()
    })))
}

async fn own_assignment(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<(), AppError> {
    let coach: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select p.coach_id from plan_assignments pa
           join plans p on p.id = pa.plan_id
           where pa.id = $1"#,
        id
    )?;
    let Some(coach) = coach else {
        return Err(AppError::NotFound);
    };
    if actor.can_manage_coach(coach) {
        Ok(())
    } else {
        Err(AppError::NotFound)
    }
}

async fn patch_assignment(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchAssignment>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_assignment(&state, &actor, id).await?;
    let date = validate::date(&body.date)?;
    let has_fields = body.fields.location_type.is_some()
        || body.fields.session_type.is_some()
        || body.fields.starts_at_time.is_some()
        || body.fields.location_name.is_some();
    let meta = sessions::validate(&body.fields)?;
    let mut tx = state.pool.begin().await?;
    if has_fields {
        dbq!(
            execute,
            tx tx,
            r#"update plan_assignments
               set assigned_date = $2, location_type = $3, location_name = $4,
                   session_type = $5, starts_at_time = $6
               where id = $1"#,
            id,
            date,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time
        )?;
    } else {
        dbq!(
            execute,
            tx tx,
            "update plan_assignments set assigned_date = $2 where id = $1",
            id,
            date
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "plan_assignment",
        Some(id),
        serde_json::json!({"date": date}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn archive_assignment(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_assignment(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plan_assignments set archived_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "archive",
        "plan_assignment",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn restore_assignment(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_assignment(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plan_assignments set archived_at = null where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "restore",
        "plan_assignment",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

async fn copy_week(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<CopyWeekBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    // Daty normalizujemy do poniedziałku tygodnia (aplikacja trenera
    // wysyła dzień z pickera, web — poniedziałek).
    let monday =
        |date: NaiveDate| date - Duration::days(i64::from(date.weekday().num_days_from_monday()));
    let start = monday(validate::date(&body.from)?);
    let target = match &body.to {
        Some(raw) => monday(validate::date(raw)?),
        None => start + Duration::days(7),
    };
    if target == start {
        return Err(AppError::validation(
            "Tydzień docelowy musi być inny niż źródłowy".into(),
        ));
    }
    let offset = target - start;
    let end = start + Duration::days(6);
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, None).await?;
    let mut tx = state.pool.begin().await?;
    let mut copied = 0_i64;
    let mut skipped = 0_i64;
    for athlete_id in &athletes {
        let rows = dbq!(
            fetch_all,
            tx tx,
            (Uuid, NaiveDate, Option<Uuid>, String, String, String, Option<String>),
            r#"select pa.plan_id, pa.assigned_date, pa.group_id,
                      pa.location_type, pa.location_name, pa.session_type, pa.starts_at_time
               from plan_assignments pa
               join plans p on p.id = pa.plan_id and p.archived_at is null
               where pa.athlete_id = $1 and pa.archived_at is null
                 and pa.assigned_date between $2 and $3
                 and ($4::bool or p.coach_id = $5 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $5 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))"#,
            athlete_id,
            start,
            end,
            actor.is_superadmin(),
            actor.id
        )?;
        for (plan_id, date, group_id, location_type, location_name, session_type, starts_at_time) in
            rows
        {
            let next = date + offset;
            let exists: Option<Uuid> = dbq!(
                scalar_opt,
                tx tx,
                r#"select id from plan_assignments
                   where plan_id = $1 and athlete_id = $2 and assigned_date = $3 and archived_at is null"#,
                plan_id,
                athlete_id,
                next
            )?;
            if exists.is_some() {
                // Konflikt: ten plan jest już przypisany temu zawodnikowi
                // w tygodniu docelowym — pomijamy i raportujemy licznik.
                skipped += 1;
                continue;
            }
            dbq!(
                execute,
                tx tx,
                r#"insert into plan_assignments
                   (plan_id, athlete_id, assigned_date, group_id, location_type,
                    location_name, session_type, starts_at_time, source, created_by)
                   values ($1, $2, $3, $4, $5, $6, $7, $8, 'coach', $9)"#,
                plan_id,
                athlete_id,
                next,
                group_id,
                &location_type,
                &location_name,
                &session_type,
                &starts_at_time,
                actor.id
            )?;
            copied += 1;
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "copy_week",
        "plan_assignment",
        None,
        serde_json::json!({
            "from": start, "to": target, "athletes": athletes.len(),
            "copied": copied, "skipped": skipped
        }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(
        serde_json::json!({"copied": copied, "skipped": skipped, "from": start, "to": target}),
    ))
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
    validate::positive_int(item.sets, 1, 50, "Serie")?;
    validate::positive_int(item.reps, 1, 100, "Powtórzenia")?;
    let rest = item.rest_seconds.unwrap_or(0);
    if !(0..=3600).contains(&rest) {
        return Err(AppError::validation(
            "Przerwa: liczba całkowita od 0 do 3600 sekund".into(),
        ));
    }
    if item.load_type != "kg" && item.load_type != "percent" {
        return Err(AppError::validation("Obciążenie: kg albo percent".into()));
    }
    if item.load_type == "percent" {
        let same = item
            .percent_exercise_id
            .is_none_or(|source| source == item.exercise_id);
        validate::percent_load(item.load_value, same)?;
    } else {
        let kg = validate::kg(item.load_value, "Obciążenie")?;
        if kg <= 0.0 {
            return Err(AppError::validation(
                "Obciążenie w kg musi być większe od zera".into(),
            ));
        }
    }
    if let Some(basis) = &item.percent_basis {
        validate::record_lift(basis)?;
    }
    if let Some(loads) = &item.set_loads {
        if loads.len() > 50 {
            return Err(AppError::validation(
                "Za dużo obciążeń poszczególnych serii".into(),
            ));
        }
        for load in loads {
            if item.load_type == "percent" {
                let same = item
                    .percent_exercise_id
                    .is_none_or(|source| source == item.exercise_id);
                validate::percent_load(*load, same)?;
            } else {
                let kg = validate::kg(*load, "Obciążenie serii")?;
                if kg <= 0.0 {
                    return Err(AppError::validation(
                        "Obciążenie serii musi być większe od zera".into(),
                    ));
                }
            }
        }
    }
    Ok(())
}

fn encode_loads(item: &ItemIn) -> Result<String, AppError> {
    match &item.set_loads {
        Some(loads) if !loads.is_empty() => serde_json::to_string(loads)
            .map_err(|_| AppError::validation("Niepoprawne obciążenia serii".into())),
        _ => Ok(String::new()),
    }
}

fn decode_loads(raw: &str) -> Vec<f64> {
    if raw.trim().is_empty() {
        return Vec::new();
    }
    serde_json::from_str(raw).unwrap_or_default()
}

async fn resolve_basis(
    tx: &mut crate::pg::Tx<'_>,
    item: &ItemIn,
) -> Result<Option<String>, AppError> {
    if let Some(source) = item.percent_exercise_id {
        let row: Option<(Uuid, Option<String>)> = dbq!(
            fetch_optional,
            tx tx,
            (Uuid, Option<String>),
            "select id, record_lift from exercises where id = $1 and archived_at is null",
            source
        )?;
        let Some((_, lift)) = row else {
            return Err(AppError::validation(
                "Ćwiczenie źródłowe procentu nie istnieje albo jest w archiwum".into(),
            ));
        };
        if item.load_type == "percent" && lift.is_none() && item.percent_basis.is_none() {
            return Err(AppError::validation(
                "Ćwiczenie źródłowe nie ma przypisanego rekordu. Ustaw bazę procentu albo inne ćwiczenie.".into(),
            ));
        }
        if item.percent_basis.is_none() {
            return Ok(lift);
        }
    }
    Ok(item.percent_basis.clone())
}

#[cfg(test)]
mod tests {
    use super::{TemplateDayIn, validate_template_days};
    use uuid::Uuid;

    fn days(weekdays: &[i32]) -> Vec<TemplateDayIn> {
        weekdays
            .iter()
            .map(|weekday| TemplateDayIn {
                weekday: *weekday,
                plan_id: Uuid::new_v4(),
                fields: Default::default(),
            })
            .collect()
    }

    #[test]
    fn template_accepts_any_one_to_seven_days() {
        assert!(validate_template_days(&days(&[2])).is_ok());
        assert!(validate_template_days(&days(&[1, 2, 3, 4, 5, 6, 7])).is_ok());
        assert!(validate_template_days(&days(&[6, 7])).is_ok());
    }

    #[test]
    fn template_allows_two_sessions_same_day() {
        // Rano klub + wieczorem siłownia publiczna tego samego dnia.
        assert!(validate_template_days(&days(&[1, 1, 3, 3, 5, 5])).is_ok());
    }

    #[test]
    fn template_rejects_empty_and_out_of_range() {
        assert!(validate_template_days(&days(&[])).is_err());
        assert!(validate_template_days(&days(&[0])).is_err());
        assert!(validate_template_days(&days(&[8])).is_err());
    }
}
