use super::*;

pub(super) async fn list_tags(
    State(state): State<AppState>,
    Ready(_actor): Ready,
    Query(query): Query<ExerciseQuery>,
) -> Result<Json<Vec<TagDto>>, AppError> {
    let filter = access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        TagSql,
        r#"select id, name, archived_at from tags
           where (($1::bool and archived_at is null) or ($2::bool and archived_at is not null))
           order by name"#,
        filter.show_active,
        filter.show_archived
    )?;
    Ok(Json(
        rows.into_iter()
            .map(|row| TagDto {
                id: row.id,
                name: row.name,
                archived: row.archived_at.is_some(),
            })
            .collect(),
    ))
}

pub(super) async fn create_tag(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewTag>,
) -> Result<Json<TagDto>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 40, "Tag")?;
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        "insert into tags (name) values ($1) returning id",
        &name
    )?;
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "create",
        "tag",
        Some(id),
        serde_json::json!({"name": name}),
    )
    .await?;
    Ok(Json(TagDto {
        id,
        name,
        archived: false,
    }))
}

pub(super) async fn patch_tag(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchTag>,
) -> Result<Json<TagDto>, AppError> {
    require_staff(&actor)?;
    let current = dbq!(
        fetch_optional,
        pool & state.pool,
        TagSql,
        "select id, name, archived_at from tags where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 40, "Tag")?,
        None => current.name,
    };
    dbq!(
        execute,
        pool & state.pool,
        "update tags set name = $2 where id = $1",
        id,
        &name
    )?;
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "update",
        "tag",
        Some(id),
        serde_json::json!({"name": name}),
    )
    .await?;
    Ok(Json(TagDto {
        id,
        name,
        archived: current.archived_at.is_some(),
    }))
}

pub(super) async fn archive_tag(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update tags set archived_at = now() where id = $1 and archived_at is null",
        id
    )?;
    if updated.rows_affected() == 0 {
        let exists: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from tags where id = $1",
            id
        )?;
        if exists.is_none() {
            return Err(AppError::NotFound);
        }
    }
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "archive",
        "tag",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn restore_tag(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update tags set archived_at = null where id = $1",
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "restore",
        "tag",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn replace_tags(
    tx: &mut crate::pg::Tx<'_>,
    exercise_id: Uuid,
    tag_ids: &[Uuid],
) -> Result<(), AppError> {
    let mut unique: Vec<Uuid> = Vec::new();
    for tag_id in tag_ids {
        if !unique.contains(tag_id) {
            unique.push(*tag_id);
        }
    }
    for tag_id in &unique {
        let found: Option<Uuid> = dbq!(scalar_opt, tx tx, "select id from tags where id = $1 and archived_at is null", tag_id)?;
        if found.is_none() {
            return Err(AppError::validation(
                "Wybrany tag nie istnieje albo jest zarchiwizowany".into(),
            ));
        }
    }
    dbq!(execute, tx tx, "delete from exercise_tags where exercise_id = $1", exercise_id)?;
    for tag_id in &unique {
        dbq!(execute, tx tx, "insert into exercise_tags (exercise_id, tag_id) values ($1, $2)", exercise_id, tag_id)?;
    }
    Ok(())
}

pub(super) fn parse_tag_ids(raw: Option<&str>) -> Result<Vec<Uuid>, AppError> {
    let Some(raw) = raw else {
        return Ok(Vec::new());
    };
    raw.split(',')
        .map(str::trim)
        .filter(|part| !part.is_empty())
        .map(|part| {
            Uuid::parse_str(part)
                .map_err(|_| AppError::validation("Niepoprawny identyfikator tagu".into()))
        })
        .collect()
}

pub(super) fn optional_video(value: Option<String>) -> Result<Option<String>, AppError> {
    match value {
        Some(value) if !value.trim().is_empty() => Ok(Some(validate::https_url(&value)?)),
        _ => Ok(None),
    }
}

pub(super) fn optional_record(value: Option<String>) -> Result<Option<String>, AppError> {
    match value {
        Some(value) if !value.trim().is_empty() => Ok(Some(validate::record_lift(&value)?)),
        _ => Ok(None),
    }
}
