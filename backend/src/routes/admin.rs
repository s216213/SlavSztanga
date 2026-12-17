use crate::accounts::{self, NewAccount};
use crate::auth::{self, generate_password};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::rules::{self, AchievementRule};
use crate::state::{AppState, UserDto};
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/admin/users", get(list_users).post(create_user))
        .route("/admin/users/{id}", axum::routing::patch(patch_user))
        .route("/admin/users/{id}/block", post(block_user))
        .route("/admin/users/{id}/archive", post(archive_user))
        .route("/admin/users/{id}/restore", post(restore_user))
        .route("/admin/users/{id}/reset-password", post(reset_password))
        .route(
            "/admin/users/{id}/temporary-password",
            get(temporary_password),
        )
        .route("/admin/audit", get(audit))
        .route(
            "/admin/archive/{kind}/{id}",
            axum::routing::delete(delete_archived),
        )
        .route("/admin/stats", get(stats))
        .route("/admin/settings", get(admin_settings).patch(patch_settings))
        .route(
            "/admin/achievements",
            get(list_achievements).post(create_achievement),
        )
        .route(
            "/admin/achievements/{id}",
            axum::routing::patch(patch_achievement).delete(archive_achievement),
        )
        .route(
            "/admin/achievements/{id}/restore",
            post(restore_achievement),
        )
        .route("/admin/export", get(export))
        .route("/admin/import", post(import_catalog))
        .route("/admin/cleanup-test", post(cleanup_test))
        .route("/admin/devices", get(list_devices))
        .route("/admin/notifications/test", post(test_notification))
        .route("/settings", get(public_settings))
        .route("/settings/reminders", axum::routing::patch(patch_reminders))
}

fn require_admin(actor: &crate::auth::Actor) -> Result<(), AppError> {
    if actor.is_superadmin() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

const SETTING_KEYS: &[&str] = &[
    "platform_name",
    "club_name",
    "club_url",
    "training_start",
    "training_end",
    "reminder_enabled",
    "reminder_hour",
    "reminder_minute",
    "default_plan_visibility",
];

#[derive(Deserialize)]
struct UserQuery {
    q: Option<String>,
    role: Option<String>,
    archived: Option<bool>,
    include_archived: Option<bool>,
    limit: Option<i64>,
    offset: Option<i64>,
}

#[derive(Deserialize)]
struct NewUser {
    login: String,
    display_name: String,
    password: Option<String>,
    role: String,
    sex: Option<String>,
    has_athlete_profile: Option<bool>,
    coach_id: Option<Uuid>,
    group_id: Option<Uuid>,
    weight_category: Option<String>,
    plan_visibility: Option<String>,
}

#[derive(Deserialize)]
struct PatchUser {
    display_name: Option<String>,
    role: Option<String>,
    sex: Option<Option<String>>,
    blocked: Option<bool>,
    has_athlete_profile: Option<bool>,
    coach_id: Option<Uuid>,
    group_id: Option<Uuid>,
    weight_category: Option<String>,
    plan_visibility: Option<String>,
}

#[derive(Deserialize)]
struct BlockBody {
    blocked: bool,
}

#[derive(Deserialize)]
struct SettingsBody {
    values: std::collections::HashMap<String, Value>,
}

#[derive(Deserialize)]
struct ReminderBody {
    enabled: Option<bool>,
    hour: Option<i64>,
    minute: Option<i64>,
}

#[derive(Deserialize)]
struct NewAchievement {
    name: String,
    description: String,
    category: String,
    rule: Value,
    active: Option<bool>,
}

#[derive(Deserialize)]
struct PatchAchievement {
    name: Option<String>,
    description: Option<String>,
    category: Option<String>,
    rule: Option<Value>,
    active: Option<bool>,
}

async fn list_users(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<UserQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let pattern = query
        .q
        .as_deref()
        .map(str::trim)
        .filter(|q| !q.is_empty())
        .map(validate::like_contains);
    let limit = query.limit.unwrap_or(50).clamp(1, 100);
    let offset = query.offset.unwrap_or(0).max(0);
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let role = query.role.filter(|role| !role.is_empty());
    let total: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from users
           where ($1::text is null or login ilike $1 escape '\' or display_name ilike $1 escape '\')
             and (($2::bool and archived_at is null) or ($3::bool and archived_at is not null))
             and ($4::text is null or role = $4)"#,
        pattern,
        filter.show_active,
        filter.show_archived,
        role
    )?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        UserAdminRow,
        r#"select id, login, display_name, role, sex,
                  must_change_password, blocked, has_athlete_profile, archived_at
           from users
           where ($1::text is null or login ilike $1 escape '\' or display_name ilike $1 escape '\')
             and (($2::bool and archived_at is null) or ($3::bool and archived_at is not null))
             and ($4::text is null or role = $4)
           order by display_name
           limit $5 offset $6"#,
        pattern,
        filter.show_active,
        filter.show_archived,
        role,
        limit,
        offset
    )?;
    Ok(Json(json!({
        "total": total,
        "users": rows.into_iter().map(|row| json!({
            "id": row.id,
            "login": row.login,
            "display_name": row.display_name,
            "role": row.role,
            "sex": row.sex,
            "has_athlete_profile": row.has_athlete_profile,
            "must_change_password": row.must_change_password,
            "blocked": row.blocked,
            "archived": row.archived_at.is_some(),
        })).collect::<Vec<_>>()
    })))
}

#[derive(sqlx::FromRow)]
struct UserAdminRow {
    id: Uuid,
    login: String,
    display_name: String,
    role: String,
    sex: Option<String>,
    must_change_password: bool,
    blocked: bool,
    has_athlete_profile: bool,
    archived_at: Option<chrono::DateTime<chrono::Utc>>,
}

async fn create_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewUser>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let password = body.password.unwrap_or_else(generate_password);
    let has_athlete = body.has_athlete_profile.unwrap_or(body.role == "athlete");
    if has_athlete && body.role == "athlete" && body.coach_id.is_none() {
        return Err(AppError::validation("Wybierz trenera zawodnika.".into()));
    }
    let athlete = has_athlete.then_some(accounts::AthleteSetup {
        coach_id: body.coach_id,
        group_id: body.group_id,
        weight_category: body.weight_category,
        plan_visibility: body.plan_visibility,
        birth_date: None,
        training_days: None,
    });
    let user = accounts::create_account(
        &state,
        NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: body.role.clone(),
            sex: body.sex,
            must_change_password: true,
            has_athlete_profile: has_athlete,
        },
        athlete,
        Some((actor.id, json!({"role": body.role}))),
    )
    .await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "temporary_password": password,
    })))
}

async fn patch_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchUser>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let user = auth::load_user_by_id(&state, id)
        .await
        .map_err(|_| AppError::NotFound)?;
    // Walidacja wszystkiego przed pierwszą zmianą, potem jedna transakcja:
    // błąd nie zostawia konta w połowie zaktualizowanego.
    let name = match body.display_name {
        Some(value) => Some(validate::trimmed(&value, 2, 80, "Imię i nazwisko")?),
        None => None,
    };
    if let Some(role) = &body.role {
        if !matches!(role.as_str(), "superadmin" | "coach" | "athlete") {
            return Err(AppError::validation("Nieznana rola".into()));
        }
        if user.id == actor.id && role != "superadmin" {
            return Err(AppError::validation(
                "Nie można odebrać sobie roli superadmina".into(),
            ));
        }
    }
    if let Some(Some(sex)) = &body.sex {
        if sex != "male" && sex != "female" {
            return Err(AppError::validation("Płeć: male albo female".into()));
        }
    }
    if body.blocked == Some(true) && id == actor.id {
        return Err(AppError::validation(
            "Nie można zablokować własnego konta".into(),
        ));
    }
    let has_athlete = body.has_athlete_profile.unwrap_or(user.has_athlete_profile);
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
    if let Some(role) = body.role {
        dbq!(
            execute,
            tx tx,
            "update users set role = $2, updated_at = now() where id = $1",
            id,
            role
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
    if let Some(blocked) = body.blocked {
        dbq!(
            execute,
            tx tx,
            r#"update users
               set blocked = $2, session_version = session_version + 1, updated_at = now()
               where id = $1"#,
            id,
            blocked
        )?;
    }
    if has_athlete {
        accounts::ensure_athlete_tx(
            &mut tx,
            id,
            body.coach_id.unwrap_or(id),
            body.group_id,
            body.weight_category,
            body.plan_visibility,
        )
        .await?;
    }
    crate::access::audit_tx(&mut tx, actor.id, "update", "user", Some(id), json!({})).await?;
    tx.commit().await?;
    if body.blocked.is_some() {
        auth::revoke_all(&state, id).await?;
    }
    let fresh = auth::load_user_by_id(&state, id).await?;
    Ok(Json(json!({"user": UserDto::from(&fresh)})))
}

async fn block_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<BlockBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    apply_block(&state, &actor, id, body.blocked).await?;
    Ok(Json(json!({"ok": true})))
}

async fn apply_block(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
    blocked: bool,
) -> Result<(), AppError> {
    if id == actor.id && blocked {
        return Err(AppError::validation(
            "Nie można zablokować własnego konta".into(),
        ));
    }
    let updated = dbq!(
        execute,
        pool & state.pool,
        r#"update users
           set blocked = $2, session_version = session_version + 1, updated_at = now()
           where id = $1"#,
        id,
        blocked
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    auth::revoke_all(state, id).await?;
    crate::access::audit(
        state,
        actor.id,
        if blocked { "block" } else { "unblock" },
        "user",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(())
}

async fn reset_password(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let user = auth::load_user_by_id(&state, id)
        .await
        .map_err(|_| AppError::NotFound)?;
    let password = generate_password();
    accounts::set_password(&state, id, &password, true).await?;
    crate::access::audit(
        &state,
        actor.id,
        "reset_password",
        "user",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(
        json!({"temporary_password": password, "login": user.login}),
    ))
}

/// Podejrzenie hasła tymczasowego — tylko superadmin, tylko do pierwszego
/// logowania użytkownika. Każde podejrzenie ląduje w audycie.
async fn temporary_password(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (bool, Option<String>, String),
        "select must_change_password, temp_password_enc, login from users where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let (must_change, stored, login) = row;
    if !must_change {
        return Err(AppError::validation(
            "Użytkownik ustawił już własne hasło — hasło tymczasowe nie istnieje".into(),
        ));
    }
    let Some(stored) = stored else {
        return Err(AppError::validation(
            "Brak zapisanego hasła tymczasowego dla tego konta (utworzone przed tą funkcją?) — zresetuj hasło".into(),
        ));
    };
    let password = crate::temp_password::decrypt(&state.config, &stored)?;
    crate::access::audit(
        &state,
        actor.id,
        "view_temporary_password",
        "user",
        Some(id),
        json!({"login": login}),
    )
    .await?;
    Ok(Json(
        json!({"temporary_password": password, "login": login}),
    ))
}

async fn archive_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    if id == actor.id {
        return Err(AppError::validation(
            "Nie można zarchiwizować własnego konta".into(),
        ));
    }
    let updated = dbq!(
        execute,
        pool & state.pool,
        r#"update users
           set archived_at = now(), session_version = session_version + 1, updated_at = now()
           where id = $1 and archived_at is null"#,
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    auth::revoke_all(&state, id).await?;
    crate::access::audit(&state, actor.id, "archive", "user", Some(id), json!({})).await?;
    Ok(Json(json!({"ok": true})))
}

async fn restore_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update users set archived_at = null, updated_at = now() where id = $1",
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(&state, actor.id, "restore", "user", Some(id), json!({})).await?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
struct AuditQuery {
    limit: Option<i64>,
    offset: Option<i64>,
}

/// Trwałe usunięcie zarchiwizowanej pozycji (tylko superadmin).
/// Działa wyłącznie na wierszach z archived_at — aktywnych danych
/// nie da się tak skasować. Powiązania sprząta kaskadowo, a operacja
/// trafia do audytu. Rodzaje: user, plan, assignment, exercise, tag,
/// achievement, record.
async fn delete_archived(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((kind, id)): Path<(String, Uuid)>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_admin(&actor)?;
    let (table, entity) = match kind.as_str() {
        "user" => ("users", "user"),
        "plan" => ("plans", "plan"),
        "assignment" => ("plan_assignments", "assignment"),
        "exercise" => ("exercises", "exercise"),
        "tag" => ("tags", "tag"),
        "achievement" => ("achievements", "achievement"),
        "record" => ("personal_records", "record"),
        _ => return Err(AppError::NotFound),
    };
    let mut tx = state.pool.begin().await?;
    // Tylko zarchiwizowane pozycje; aktywne zostają nietknięte.
    let archived: Option<bool> = match table {
        "users" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from users where id = $1", id)?
        }
        "plans" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from plans where id = $1", id)?
        }
        "plan_assignments" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from plan_assignments where id = $1", id)?
        }
        "exercises" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from exercises where id = $1", id)?
        }
        "tags" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from tags where id = $1", id)?
        }
        "achievements" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from achievements where id = $1", id)?
        }
        _ => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from personal_records where id = $1", id)?
        }
    };
    match archived {
        None => return Err(AppError::NotFound),
        Some(false) => {
            return Err(AppError::validation(
                "Najpierw zarchiwizuj pozycję, dopiero potem można ją usunąć na stałe".into(),
            ));
        }
        Some(true) => {}
    }
    // Sprzątanie powiązań blokujących kasowanie (FK restrict).
    match table {
        "users" => {
            // Konto TEST mogło oznaczać obecność i pisać komentarze.
            dbq!(execute, tx tx, "delete from attendance where marked_by = $1", id)?;
            dbq!(execute, tx tx, "delete from workout_comments where author_id = $1", id)?;
            let coached: i64 = dbq!(
                scalar_one,
                tx tx,
                "select count(*) from athletes where coach_id = $1 and user_id <> $1",
                id
            )?;
            if coached > 0 {
                return Err(AppError::validation(
                    "Konto jest trenerem innych zawodników — najpierw usuń lub przenieś ich konta"
                        .into(),
                ));
            }
            dbq!(execute, tx tx, "delete from users where id = $1", id)?;
        }
        "plans" => {
            dbq!(execute, tx tx, "delete from week_template_days where plan_id = $1", id)?;
            dbq!(execute, tx tx, "delete from plans where id = $1", id)?;
        }
        "plan_assignments" => {
            dbq!(execute, tx tx, "delete from plan_assignments where id = $1", id)?;
        }
        "exercises" => {
            dbq!(execute, tx tx, "delete from plan_items where exercise_id = $1", id)?;
            dbq!(execute, tx tx, "delete from log_sets where exercise_id = $1", id)?;
            dbq!(execute, tx tx, "delete from exercises where id = $1", id)?;
        }
        "tags" => {
            dbq!(execute, tx tx, "delete from tags where id = $1", id)?;
        }
        "achievements" => {
            dbq!(execute, tx tx, "delete from achievements where id = $1", id)?;
        }
        _ => {
            dbq!(execute, tx tx, "delete from personal_records where id = $1", id)?;
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete_permanent",
        entity,
        Some(id),
        json!({"kind": kind}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

async fn audit(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AuditQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let limit = query.limit.unwrap_or(100).clamp(1, 500);
    let offset = query.offset.unwrap_or(0).clamp(0, 100_000);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AuditRow,
        r#"select a.id, a.actor_id, u.login as actor_login, a.action, a.entity, a.entity_id, a.details, a.created_at
           from audit_log a
           left join users u on u.id = a.actor_id
           order by a.created_at desc
           limit $1 offset $2"#,
        limit,
        offset
    )?;
    Ok(Json(json!({"entries": rows})))
}

#[derive(serde::Serialize, sqlx::FromRow)]
struct AuditRow {
    id: Uuid,
    actor_id: Option<Uuid>,
    actor_login: Option<String>,
    action: String,
    entity: String,
    entity_id: Option<Uuid>,
    details: sqlx::types::Json<Value>,
    created_at: chrono::DateTime<chrono::Utc>,
}

async fn stats(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let users: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from users where archived_at is null"
    )?;
    let athletes: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from athletes a
           join users u on u.id = a.user_id
           where u.archived_at is null"#
    )?;
    let logs: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from workout_logs"
    )?;
    let exercises: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from exercises where archived_at is null"
    )?;
    let since = rules::warsaw_now().date_naive() - chrono::Duration::days(13);
    let series = dbq!(
        fetch_all,
        pool & state.pool,
        (chrono::NaiveDate, i64, i64),
        r#"select d.session_date,
                  (select count(*) from workout_logs l where l.session_date = d.session_date),
                  (select count(*) from attendance a where a.session_date = d.session_date and a.present)
           from (
             select session_date from workout_logs where session_date >= $1
             union
             select session_date from attendance where session_date >= $1
           ) d
           order by d.session_date"#,
        since
    )?;
    Ok(Json(json!({
        "users": users,
        "athletes": athletes,
        "logs": logs,
        "exercises": exercises,
        "series": series.into_iter().map(|(date, logs, present)| json!({
            "date": date, "logs": logs, "present": present
        })).collect::<Vec<_>>(),
    })))
}

async fn admin_settings(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    Ok(Json(load_settings(&state).await?))
}

async fn public_settings(
    State(state): State<AppState>,
    Ready(_actor): Ready,
) -> Result<Json<Value>, AppError> {
    Ok(Json(load_settings(&state).await?))
}

async fn load_settings(state: &AppState) -> Result<Value, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, sqlx::types::Json<Value>),
        "select key, value from platform_settings order by key"
    )?;
    let mut map = serde_json::Map::new();
    for (key, value) in rows {
        map.insert(key, value.0);
    }
    Ok(Value::Object(map))
}

async fn patch_settings(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<SettingsBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    save_settings(&state, &body.values).await?;
    crate::access::audit(
        &state,
        actor.id,
        "update",
        "settings",
        None,
        json!({"keys": body.values.keys().collect::<Vec<_>>()}),
    )
    .await?;
    Ok(Json(load_settings(&state).await?))
}

async fn patch_reminders(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ReminderBody>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let mut values = std::collections::HashMap::new();
    if let Some(enabled) = body.enabled {
        values.insert("reminder_enabled".into(), json!(enabled));
    }
    if let Some(hour) = body.hour {
        if !(0..=23).contains(&hour) {
            return Err(AppError::validation("Godzina przypomnienia: 0–23".into()));
        }
        values.insert("reminder_hour".into(), json!(hour));
    }
    if let Some(minute) = body.minute {
        if !(0..=59).contains(&minute) {
            return Err(AppError::validation("Minuta przypomnienia: 0–59".into()));
        }
        values.insert("reminder_minute".into(), json!(minute));
    }
    save_settings(&state, &values).await?;
    crate::access::audit(
        &state,
        actor.id,
        "update",
        "settings",
        None,
        json!({"reminders": true}),
    )
    .await?;
    Ok(Json(load_settings(&state).await?))
}

async fn save_settings(
    state: &AppState,
    values: &std::collections::HashMap<String, Value>,
) -> Result<(), AppError> {
    // Najpierw walidacja całości, potem jedna transakcja — błąd nie zapisuje
    // połowy ustawień.
    for (key, value) in values {
        if !SETTING_KEYS.contains(&key.as_str()) {
            return Err(AppError::validation(format!("Nieznane ustawienie {key}")));
        }
        if key == "default_plan_visibility" {
            let Some(raw) = value.as_str() else {
                return Err(AppError::validation(
                    "Widoczność planu musi być tekstem".into(),
                ));
            };
            if rules::PlanVisibility::parse(raw).is_none() {
                return Err(AppError::validation("Nieznana widoczność planu".into()));
            }
        }
        if key == "club_url" {
            if let Some(url) = value.as_str() {
                validate::https_url(url)?;
            }
        }
    }
    let mut tx = state.pool.begin().await?;
    for (key, value) in values {
        dbq!(
            execute,
            tx tx,
            r#"insert into platform_settings (key, value) values ($1, $2)
               on conflict (key) do update set value = excluded.value"#,
            key,
            sqlx::types::Json(value)
        )?;
    }
    tx.commit().await?;
    Ok(())
}

#[derive(Deserialize)]
struct AchListQuery {
    archived: Option<bool>,
    include_archived: Option<bool>,
}

async fn list_achievements(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AchListQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AchRow,
        r#"select id, name, description, category, rule, active, sort_order, archived_at
           from achievements
           where (($1::bool and archived_at is null) or ($2::bool and archived_at is not null))
           order by sort_order"#,
        filter.show_active,
        filter.show_archived
    )?;
    Ok(Json(json!({
        "achievements": rows.into_iter().map(|row| json!({
            "id": row.id,
            "name": row.name,
            "description": row.description,
            "category": row.category,
            "rule": row.rule,
            "active": row.active,
            "sort_order": row.sort_order,
            "archived": row.archived_at.is_some(),
        })).collect::<Vec<_>>()
    })))
}

#[derive(serde::Serialize, sqlx::FromRow)]
struct AchRow {
    id: Uuid,
    name: String,
    description: String,
    category: String,
    rule: sqlx::types::Json<Value>,
    active: bool,
    sort_order: i32,
    archived_at: Option<chrono::DateTime<chrono::Utc>>,
}

async fn create_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewAchievement>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa")?;
    let description = validate::notes(&body.description)?;
    let category = validate::trimmed(&body.category, 2, 40, "Kategoria")?;
    parse_rule(&body.rule)?;
    let sort: i32 = dbq!(
        scalar_one,
        pool & state.pool,
        "select coalesce(max(sort_order), 0) + 1 from achievements"
    )?;
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into achievements (name, description, category, rule, active, sort_order)
           values ($1, $2, $3, $4, $5, $6) returning id"#,
        &name,
        description,
        category,
        &body.rule,
        body.active.unwrap_or(true),
        sort
    )?;
    crate::access::audit(
        &state,
        actor.id,
        "create",
        "achievement",
        Some(id),
        json!({"name": name}),
    )
    .await?;
    Ok(Json(json!({"id": id})))
}

async fn patch_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchAchievement>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let exists: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select id from achievements where id = $1",
        id
    )?;
    if exists.is_none() {
        return Err(AppError::NotFound);
    }
    if let Some(rule) = &body.rule {
        parse_rule(rule)?;
    }
    let name = match body.name {
        Some(value) => Some(validate::trimmed(&value, 2, 80, "Nazwa")?),
        None => None,
    };
    let description = match body.description {
        Some(value) => Some(validate::notes(&value)?),
        None => None,
    };
    let category = match body.category {
        Some(value) => Some(validate::trimmed(&value, 2, 40, "Kategoria")?),
        None => None,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update achievements set
             name = coalesce($2, name),
             description = coalesce($3, description),
             category = coalesce($4, category),
             rule = coalesce($5, rule),
             active = coalesce($6, active)
           where id = $1"#,
        id,
        name,
        description,
        category,
        sqlx::types::Json(body.rule),
        body.active
    )?;
    crate::access::audit(
        &state,
        actor.id,
        "update",
        "achievement",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}

async fn archive_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update achievements set archived_at = now(), active = false where id = $1",
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(
        &state,
        actor.id,
        "archive",
        "achievement",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}

async fn restore_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update achievements set archived_at = null, active = true where id = $1",
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(
        &state,
        actor.id,
        "restore",
        "achievement",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
struct ImportExercise {
    name: String,
    category: String,
    record_lift: Option<String>,
    description: Option<String>,
}

#[derive(Deserialize)]
struct ImportBody {
    description: Option<String>,
    csv: Option<String>,
    exercises: Option<Vec<ImportExercise>>,
}

async fn import_catalog(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ImportBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let mut rows = body.exercises.unwrap_or_default();
    if let Some(csv) = body.csv.as_deref() {
        rows.extend(parse_exercise_csv(csv)?);
    }
    if rows.is_empty() {
        return Err(AppError::validation(
            "Podaj ćwiczenia w JSON albo CSV: nazwa,kategoria,boj".into(),
        ));
    }
    // Walidacja całości przed zapisem, potem jedna transakcja: zły wiersz
    // na końcu nie zostawia częściowego importu.
    let mut prepared = Vec::with_capacity(rows.len());
    for row in rows {
        let name = validate::trimmed(&row.name, 2, 80, "Nazwa")?;
        let category = validate::category(&row.category)?;
        let record = match row
            .record_lift
            .as_deref()
            .map(str::trim)
            .filter(|v| !v.is_empty())
        {
            Some(value) => Some(validate::record_lift(value)?),
            None => None,
        };
        let description = validate::notes(row.description.as_deref().unwrap_or(""))?;
        prepared.push((name, description, category, record));
    }
    let mut tx = state.pool.begin().await?;
    let mut imported = 0_i64;
    for (name, description, category, record) in prepared {
        let inserted = dbq!(
            execute,
            tx tx,
            r#"insert into exercises (name, description, category, record_lift, created_by)
               select $1, $2, $3, $4, $5
               where not exists (
                 select 1 from exercises where lower(name) = lower($1) and archived_at is null
               )"#,
            name,
            description,
            category,
            record,
            actor.id
        )?;
        imported += inserted.rows_affected() as i64;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "import",
        "exercise",
        None,
        json!({"imported": imported, "description": body.description.unwrap_or_default()}),
    )
    .await?;
    tx.commit().await?;
    crate::state::bump_catalog(&state).await;
    Ok(Json(json!({
        "imported": imported,
        "description": "Dodane zostały tylko nowe ćwiczenia. Istniejące nazwy zostały pominięte.",
    })))
}

fn parse_exercise_csv(csv: &str) -> Result<Vec<ImportExercise>, AppError> {
    let mut rows = Vec::new();
    for (index, line) in csv.lines().enumerate() {
        let line = line.trim();
        if line.is_empty() {
            continue;
        }
        if index == 0 && line.to_lowercase().starts_with("nazwa") {
            continue;
        }
        let parts: Vec<&str> = line.split(',').map(str::trim).collect();
        if parts.len() < 2 {
            return Err(AppError::validation(format!(
                "Wiersz {}: nazwa,kategoria,boj",
                index + 1
            )));
        }
        rows.push(ImportExercise {
            name: parts[0].to_string(),
            category: parts[1].to_string(),
            record_lift: parts
                .get(2)
                .filter(|v| !v.is_empty())
                .map(|v| (*v).to_string()),
            description: None,
        });
    }
    Ok(rows)
}

async fn cleanup_test(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let plans = dbq!(
        execute,
        pool & state.pool,
        r#"update plans set archived_at = now()
           where archived_at is null
             and name in ('TEST Plan Audyt', 'TEST Plan Audyt (kopia)', 'TEST Retest Plan')"#,
    )?;
    let assignments = dbq!(
        execute,
        pool & state.pool,
        r#"update plan_assignments set archived_at = now()
           where archived_at is null
             and plan_id in (
               select id from plans
               where name in ('TEST Plan Audyt', 'TEST Plan Audyt (kopia)', 'TEST Retest Plan')
             )"#,
    )?;
    let tags = dbq!(
        execute,
        pool & state.pool,
        r#"update tags set archived_at = now()
           where archived_at is null and name in ('TEST-tag-audyt', 'TEST-tag-retest')"#,
    )?;
    let achievements = dbq!(
        execute,
        pool & state.pool,
        r#"update achievements set archived_at = now(), active = false
           where archived_at is null and name = 'TEST'"#,
    )?;
    crate::access::audit(
        &state,
        actor.id,
        "archive",
        "test_data",
        None,
        json!({
            "plans": plans.rows_affected(),
            "assignments": assignments.rows_affected(),
            "tags": tags.rows_affected(),
            "achievements": achievements.rows_affected(),
        }),
    )
    .await?;
    Ok(Json(json!({
        "plans": plans.rows_affected(),
        "assignments": assignments.rows_affected(),
        "tags": tags.rows_affected(),
        "achievements": achievements.rows_affected(),
    })))
}

fn parse_rule(value: &Value) -> Result<AchievementRule, AppError> {
    serde_json::from_value(value.clone())
        .map_err(|_| AppError::validation("Niepoprawna reguła osiągnięcia".into()))
}

/// Kompletny eksport platformy: wszystkie dane domenowe poza sekretami
/// (hasła, tokeny odświeżania i urządzeń oraz szyfrogramy haseł
/// tymczasowych nie wychodzą w eksporcie).
async fn export(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let users = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            Option<String>,
            bool,
            bool,
            bool,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, login, display_name, role, sex, must_change_password, blocked,
                  has_athlete_profile, archived_at
           from users order by login"#
    )?;
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Option<Uuid>,
            Option<String>,
            String,
            Option<chrono::NaiveDate>,
            String
        ),
        r#"select user_id, coach_id, group_id, weight_category, plan_visibility,
                  birth_date, training_days
           from athletes order by user_id"#
    )?;
    let groups = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String),
        "select id, coach_id, name from groups order by name"
    )?;
    let tags = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<chrono::DateTime<chrono::Utc>>),
        "select id, name, archived_at from tags order by name"
    )?;
    let exercises = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            Option<String>,
            Option<String>,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, name, description, category, video_url, record_lift, archived_at
           from exercises order by name"#
    )?;
    let exercise_tags = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        "select exercise_id, tag_id from exercise_tags order by exercise_id, tag_id"
    )?;
    let plans = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            String,
            String,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        "select id, coach_id, name, kind, notes, archived_at from plans order by created_at"
    )?;
    let plan_items = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            i32,
            i32,
            i32,
            String,
            f64,
            Option<String>,
            Option<Uuid>,
            i32,
            String,
            String,
            String,
            String
        ),
        r#"select id, plan_id, exercise_id, sort_order, sets, reps, load_type, load_value,
                  percent_basis, percent_exercise_id, rest_seconds, notes, tempo, complex_key,
                  set_loads
           from plan_items order by plan_id, sort_order"#
    )?;
    let assignments = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            chrono::NaiveDate,
            Option<Uuid>,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, plan_id, athlete_id, assigned_date, group_id, archived_at
           from plan_assignments order by assigned_date"#
    )?;
    let templates = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String),
        "select id, coach_id, name from week_templates order by name"
    )?;
    let template_days = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, i32, Uuid),
        "select template_id, weekday, plan_id from week_template_days order by template_id, weekday"
    )?;
    let logs = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            chrono::NaiveDate,
            Option<Uuid>,
            Option<i16>,
            String
        ),
        r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes
           from workout_logs order by session_date, created_at"#
    )?;
    let log_sets = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            i32,
            i32,
            f64,
            Option<f64>,
            bool,
            bool,
            String
        ),
        r#"select id, log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, success, notes
           from log_sets order by log_id, set_index"#
    )?;
    let comments = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, Uuid, String, chrono::DateTime<chrono::Utc>),
        "select id, log_id, author_id, body, created_at from workout_comments order by created_at"
    )?;
    let records = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            f64,
            chrono::NaiveDate,
            Option<Uuid>,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, athlete_id, lift, weight_kg, achieved_on, log_set_id, archived_at
           from personal_records order by achieved_on"#
    )?;
    let body_weight = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, f64, chrono::NaiveDate),
        "select id, athlete_id, weight_kg, recorded_on from body_weight_entries order by recorded_on"
    )?;
    let attendance = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, chrono::NaiveDate, bool, bool, bool, String, Uuid),
        r#"select athlete_id, session_date, present, late, excused, note, marked_by
           from attendance order by session_date"#
    )?;
    let achievements = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            sqlx::types::Json<Value>,
            bool,
            i32,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, name, description, category, rule, active, sort_order, archived_at
           from achievements order by sort_order"#
    )?;
    let earned = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, chrono::DateTime<chrono::Utc>),
        "select athlete_id, achievement_id, earned_at from athlete_achievements order by earned_at"
    )?;
    let notifications = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            String,
            String,
            Option<String>,
            Option<Uuid>,
            Option<String>,
            Option<chrono::DateTime<chrono::Utc>>,
            chrono::DateTime<chrono::Utc>
        ),
        r#"select id, user_id, kind, title, body, entity_type, entity_id, deep_link,
                  read_at, created_at
           from notifications order by created_at"#
    )?;
    let audit_log = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Option<Uuid>,
            String,
            String,
            Option<Uuid>,
            sqlx::types::Json<Value>,
            chrono::DateTime<chrono::Utc>
        ),
        r#"select id, actor_id, action, entity, entity_id, details, created_at
           from audit_log order by created_at"#
    )?;
    let log_count = i64::try_from(logs.len()).unwrap_or(i64::MAX);
    crate::access::audit(&state, actor.id, "export", "platform", None, json!({})).await?;
    Ok(Json(json!({
        "platform": "SlavSztanga",
        "exported_at": chrono::Utc::now(),
        "log_count": log_count,
        "settings": load_settings(&state).await?,
        "users": users.into_iter().map(|(id, login, display_name, role, sex, must_change_password, blocked, has_athlete_profile, archived_at)| json!({
            "id": id, "login": login, "display_name": display_name, "role": role, "sex": sex,
            "must_change_password": must_change_password, "blocked": blocked,
            "has_athlete_profile": has_athlete_profile, "archived": archived_at.is_some(),
            "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "athletes": athletes.into_iter().map(|(user_id, coach_id, group_id, weight_category, plan_visibility, birth_date, training_days)| json!({
            "user_id": user_id, "coach_id": coach_id, "group_id": group_id,
            "weight_category": weight_category, "plan_visibility": plan_visibility,
            "birth_date": birth_date, "training_days": training_days
        })).collect::<Vec<_>>(),
        "groups": groups.into_iter().map(|(id, coach_id, name)| json!({
            "id": id, "coach_id": coach_id, "name": name
        })).collect::<Vec<_>>(),
        "tags": tags.into_iter().map(|(id, name, archived_at)| json!({
            "id": id, "name": name, "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "exercises": exercises.into_iter().map(|(id, name, description, category, video_url, record_lift, archived_at)| json!({
            "id": id, "name": name, "description": description, "category": category,
            "video_url": video_url, "record_lift": record_lift,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "exercise_tags": exercise_tags.into_iter().map(|(exercise_id, tag_id)| json!({
            "exercise_id": exercise_id, "tag_id": tag_id
        })).collect::<Vec<_>>(),
        "plans": plans.into_iter().map(|(id, coach_id, name, kind, notes, archived_at)| json!({
            "id": id, "coach_id": coach_id, "name": name, "kind": kind, "notes": notes,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "plan_items": plan_items.into_iter().map(|(id, plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, percent_exercise_id, rest_seconds, notes, tempo, complex_key, set_loads)| json!({
            "id": id, "plan_id": plan_id, "exercise_id": exercise_id, "sort_order": sort_order,
            "sets": sets, "reps": reps, "load_type": load_type, "load_value": load_value,
            "percent_basis": percent_basis, "percent_exercise_id": percent_exercise_id,
            "rest_seconds": rest_seconds, "notes": notes, "tempo": tempo,
            "complex_key": complex_key, "set_loads": set_loads
        })).collect::<Vec<_>>(),
        "plan_assignments": assignments.into_iter().map(|(id, plan_id, athlete_id, assigned_date, group_id, archived_at)| json!({
            "id": id, "plan_id": plan_id, "athlete_id": athlete_id,
            "assigned_date": assigned_date, "group_id": group_id,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "week_templates": templates.into_iter().map(|(id, coach_id, name)| json!({
            "id": id, "coach_id": coach_id, "name": name
        })).collect::<Vec<_>>(),
        "week_template_days": template_days.into_iter().map(|(template_id, weekday, plan_id)| json!({
            "template_id": template_id, "weekday": weekday, "plan_id": plan_id
        })).collect::<Vec<_>>(),
        "workout_logs": logs.into_iter().map(|(id, athlete_id, session_date, assignment_id, wellbeing, notes)| json!({
            "id": id, "athlete_id": athlete_id, "session_date": session_date,
            "assignment_id": assignment_id, "wellbeing": wellbeing, "notes": notes
        })).collect::<Vec<_>>(),
        "log_sets": log_sets.into_iter().map(|(id, log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, success, notes)| json!({
            "id": id, "log_id": log_id, "exercise_id": exercise_id, "set_index": set_index,
            "reps": reps, "weight_kg": weight_kg, "rpe": rpe, "skipped": skipped,
            "success": success, "notes": notes
        })).collect::<Vec<_>>(),
        "workout_comments": comments.into_iter().map(|(id, log_id, author_id, body, created_at)| json!({
            "id": id, "log_id": log_id, "author_id": author_id, "body": body,
            "created_at": created_at
        })).collect::<Vec<_>>(),
        "personal_records": records.into_iter().map(|(id, athlete_id, lift, weight_kg, achieved_on, log_set_id, archived_at)| json!({
            "id": id, "athlete_id": athlete_id, "lift": lift, "weight_kg": weight_kg,
            "achieved_on": achieved_on, "log_set_id": log_set_id,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "body_weight_entries": body_weight.into_iter().map(|(id, athlete_id, weight_kg, recorded_on)| json!({
            "id": id, "athlete_id": athlete_id, "weight_kg": weight_kg, "recorded_on": recorded_on
        })).collect::<Vec<_>>(),
        "attendance": attendance.into_iter().map(|(athlete_id, session_date, present, late, excused, note, marked_by)| json!({
            "athlete_id": athlete_id, "session_date": session_date, "present": present,
            "late": late, "excused": excused, "note": note, "marked_by": marked_by
        })).collect::<Vec<_>>(),
        "achievements": achievements.into_iter().map(|(id, name, description, category, rule, active, sort_order, archived_at)| json!({
            "id": id, "name": name, "description": description, "category": category,
            "rule": rule.0, "active": active, "sort_order": sort_order,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "athlete_achievements": earned.into_iter().map(|(athlete_id, achievement_id, earned_at)| json!({
            "athlete_id": athlete_id, "achievement_id": achievement_id, "earned_at": earned_at
        })).collect::<Vec<_>>(),
        "notifications": notifications.into_iter().map(|(id, user_id, kind, title, body, entity_type, entity_id, deep_link, read_at, created_at)| json!({
            "id": id, "user_id": user_id, "kind": kind, "title": title, "body": body,
            "entity_type": entity_type, "entity_id": entity_id, "deep_link": deep_link,
            "read_at": read_at, "created_at": created_at
        })).collect::<Vec<_>>(),
        "audit_log": audit_log.into_iter().map(|(id, actor_id, action, entity, entity_id, details, created_at)| json!({
            "id": id, "actor_id": actor_id, "action": action, "entity": entity,
            "entity_id": entity_id, "details": details.0, "created_at": created_at
        })).collect::<Vec<_>>(),
    })))
}

#[derive(sqlx::FromRow)]
struct DeviceTarget {
    id: Uuid,
    login: String,
    display_name: String,
    devices: i64,
    athlete_devices: i64,
    trainer_devices: i64,
}

async fn list_devices(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        DeviceTarget,
        r#"select u.id, u.login, u.display_name, count(d.token) as devices,
                  sum(case when d.app = 'athlete' then 1 else 0 end) as athlete_devices,
                  sum(case when d.app = 'trainer' then 1 else 0 end) as trainer_devices
           from users u
           join device_tokens d on d.user_id = u.id and d.platform = 'android'
           where u.archived_at is null and u.blocked = false
           group by u.id, u.login, u.display_name
           order by u.display_name"#,
    )?;
    Ok(Json(json!({
        "fcm_configured": crate::notify::fcm_configured(&state),
        "web_push_configured": crate::webpush::configured(&state),
        "targets": rows.into_iter().map(|row| json!({
            "id": row.id,
            "login": row.login,
            "display_name": row.display_name,
            "devices": row.devices,
            "athlete_devices": row.athlete_devices,
            "trainer_devices": row.trainer_devices,
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
struct TestPushBody {
    user_id: Uuid,
    title: Option<String>,
    body: Option<String>,
    app: Option<String>,
}

#[derive(sqlx::FromRow)]
struct UserGate {
    blocked: bool,
    archived_at: Option<chrono::DateTime<chrono::Utc>>,
}

async fn test_notification(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<TestPushBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let gate = dbq!(
        fetch_optional,
        pool & state.pool,
        UserGate,
        "select blocked, archived_at from users where id = $1",
        body.user_id
    )?;
    let Some(gate) = gate else {
        return Err(AppError::NotFound);
    };
    if gate.blocked {
        return Err(AppError::validation(
            "Konto jest zablokowane i nie dostanie powiadomienia.".into(),
        ));
    }
    if gate.archived_at.is_some() {
        return Err(AppError::validation(
            "Konto jest w archiwum i nie dostanie powiadomienia.".into(),
        ));
    }
    let app = body
        .app
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty());
    if let Some(app) = app {
        if app != "athlete" && app != "trainer" && app != "web" {
            return Err(AppError::validation("Nieznany rodzaj aplikacji".into()));
        }
    }
    if app == Some("web") && !crate::webpush::configured(&state) {
        return Err(AppError::validation(
            "Web Push nie jest włączony na serwerze (brak kluczy VAPID w env).".into(),
        ));
    }
    if app.is_none()
        && !crate::notify::fcm_configured(&state)
        && !crate::webpush::configured(&state)
    {
        return Err(AppError::validation(
            "Powiadomienia push nie są włączone na serwerze.".into(),
        ));
    }
    if app != Some("web") && app.is_some() && !crate::notify::fcm_configured(&state) {
        return Err(AppError::validation(
            "Powiadomienia push Android nie są włączone na serwerze.".into(),
        ));
    }
    let android_devices: i64 = if app == Some("web") {
        0
    } else {
        dbq!(
            scalar_one,
            pool & state.pool,
            r#"select count(*) from device_tokens
               where user_id = $1 and platform = 'android'
                 and ($2::text is null or app = $2)"#,
            body.user_id,
            app
        )?
    };
    let web_devices: i64 = if app.is_none() || app == Some("web") {
        dbq!(
            scalar_one,
            pool & state.pool,
            "select count(*) from web_push_subscriptions where user_id = $1",
            body.user_id
        )?
    } else {
        0
    };
    if android_devices == 0 && web_devices == 0 {
        return Err(AppError::validation(match app {
            Some("trainer") => "To konto nie ma zarejestrowanej aplikacji trenera. Otwórz ją na telefonie i zaloguj się.".into(),
            Some("web") => "To konto nie ma subskrypcji Web Push. Włącz powiadomienia w przeglądarce w zakładce Powiadomienia.".into(),
            Some(_) => "To konto nie ma zarejestrowanej aplikacji zawodnika. Otwórz ją na telefonie i zaloguj się.".into(),
            None => "To konto nie ma zarejestrowanej aplikacji Android ani subskrypcji Web Push.".into(),
        }));
    }
    let title = optional_text(body.title.as_deref(), 1, 80, "Tytuł")?
        .unwrap_or_else(|| "Test powiadomienia".into());
    let message = optional_text(body.body.as_deref(), 1, 500, "Treść")?
        .unwrap_or_else(|| "Wiadomość testowa ze SlavSztanga.".into());
    let (id, stats) =
        crate::notify::deliver_app(&state, body.user_id, "test", &title, &message, None, app)
            .await?;
    crate::access::audit(
        &state,
        actor.id,
        "test_push",
        "user",
        Some(body.user_id),
        json!({
            "title": title,
            "devices": stats.devices,
            "accepted": stats.accepted,
            "web_devices": stats.web_devices,
            "web_accepted": stats.web_accepted,
        }),
    )
    .await?;
    Ok(Json(json!({
        "id": id,
        "user_id": body.user_id,
        "fcm": stats.fcm,
        "devices": stats.devices,
        "accepted": stats.accepted,
        "web_devices": stats.web_devices,
        "web_accepted": stats.web_accepted,
        "failed": stats.failed,
        "error": stats.error,
    })))
}

fn optional_text(
    value: Option<&str>,
    min: usize,
    max: usize,
    label: &str,
) -> Result<Option<String>, AppError> {
    let Some(raw) = value.map(str::trim).filter(|text| !text.is_empty()) else {
        return Ok(None);
    };
    Ok(Some(validate::trimmed(raw, min, max, label)?))
}
