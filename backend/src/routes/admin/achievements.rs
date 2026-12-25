use super::*;

#[derive(Deserialize)]
pub(super) struct AchListQuery {
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
}

pub(super) async fn list_achievements(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AchListQuery>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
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
pub(super) struct AchRow {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) description: String,
    pub(super) category: String,
    pub(super) rule: sqlx::types::Json<Value>,
    pub(super) active: bool,
    pub(super) sort_order: i32,
    pub(super) archived_at: Option<chrono::DateTime<chrono::Utc>>,
}

pub(super) async fn create_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewAchievement>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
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

pub(super) async fn patch_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchAchievement>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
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

pub(super) async fn archive_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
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

pub(super) async fn restore_achievement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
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

/// Trwałe usunięcie osiągnięcia — tylko z archiwum, żeby aktywna
/// odznaka nie zniknęła zawodnikom jednym kliknięciem. Zdobyte
/// odznaki kasuje kaskada FK athlete_achievements.
pub(super) async fn delete_achievement_permanent(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let archived: Option<bool> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select archived_at is not null from achievements where id = $1",
        id
    )?;
    match archived {
        None => return Err(AppError::NotFound),
        Some(false) => {
            return Err(AppError::validation(
                "Najpierw zarchiwizuj osiągnięcie, potem usuń je na stałe z archiwum.".into(),
            ));
        }
        Some(true) => {}
    }
    dbq!(
        execute,
        pool & state.pool,
        "delete from achievements where id = $1",
        id
    )?;
    crate::access::audit(
        &state,
        actor.id,
        "delete",
        "achievement",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
pub(super) struct ImportExercise {
    pub(super) name: String,
    pub(super) category: String,
    pub(super) record_lift: Option<String>,
    pub(super) description: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct ImportBody {
    pub(super) description: Option<String>,
    pub(super) csv: Option<String>,
    pub(super) exercises: Option<Vec<ImportExercise>>,
}

pub(super) async fn import_catalog(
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

pub(super) fn parse_exercise_csv(csv: &str) -> Result<Vec<ImportExercise>, AppError> {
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

pub(super) async fn cleanup_test(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    Ok(Json(cleanup_test_data(&state, actor.id).await?))
}

/// Reset danych TEST (archiwizacja pozycji TEST): wyłącznie środowisko
/// staging. Na produkcji zawsze 403, niezależnie od roli — dane TEST
/// na produkcji sprząta się ręcznie przez web (archiwum), nie hurtem.
pub async fn cleanup_test_data(state: &AppState, actor_id: Uuid) -> Result<Value, AppError> {
    if state.config.environment != "staging" {
        return Err(AppError::Forbidden);
    }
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
        state,
        actor_id,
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
    Ok(json!({
        "environment": state.config.environment,
        "plans": plans.rows_affected(),
        "assignments": assignments.rows_affected(),
        "tags": tags.rows_affected(),
        "achievements": achievements.rows_affected(),
    }))
}

pub(super) fn parse_rule(value: &Value) -> Result<AchievementRule, AppError> {
    serde_json::from_value(value.clone())
        .map_err(|_| AppError::validation("Niepoprawna reguła osiągnięcia".into()))
}
