use crate::access::{self, require_staff};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::{self, AppState};
use crate::validate::{self, like_contains};
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post},
};
use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/exercises", get(list_exercises).post(create_exercise))
        .route("/exercises/{id}", get(get_exercise).patch(patch_exercise))
        .route("/exercises/{id}/archive", post(archive_exercise))
        .route("/exercises/{id}/restore", post(restore_exercise))
        .route("/tags", get(list_tags).post(create_tag))
        .route(
            "/tags/{id}",
            axum::routing::patch(patch_tag).delete(archive_tag),
        )
        .route("/tags/{id}/restore", post(restore_tag))
}

#[derive(Deserialize)]
struct ExerciseQuery {
    q: Option<String>,
    category: Option<String>,
    tags: Option<String>,
    archived: Option<bool>,
    include_archived: Option<bool>,
}

#[derive(Deserialize)]
struct NewExercise {
    name: String,
    description: Option<String>,
    category: String,
    video_url: Option<String>,
    tag_ids: Vec<Uuid>,
    record_lift: Option<String>,
}

#[derive(Deserialize)]
struct PatchExercise {
    name: Option<String>,
    description: Option<String>,
    category: Option<String>,
    video_url: Option<Option<String>>,
    tag_ids: Option<Vec<Uuid>>,
    record_lift: Option<Option<String>>,
    archived: Option<bool>,
}

#[derive(Deserialize)]
struct NewTag {
    name: String,
}

#[derive(Deserialize)]
struct PatchTag {
    name: Option<String>,
}

#[derive(Serialize, Deserialize)]
struct TagDto {
    id: Uuid,
    name: String,
    archived: bool,
}

#[derive(Serialize, Deserialize)]
struct ExerciseDto {
    id: Uuid,
    name: String,
    description: String,
    category: String,
    video_url: Option<String>,
    record_lift: Option<String>,
    archived: bool,
    tags: Vec<TagDto>,
}

#[derive(sqlx::FromRow)]
struct ExerciseSql {
    id: Uuid,
    name: String,
    description: String,
    category: String,
    video_url: Option<String>,
    record_lift: Option<String>,
    archived_at: Option<DateTime<Utc>>,
}

#[derive(sqlx::FromRow)]
struct TagLink {
    exercise_id: Uuid,
    id: Uuid,
    name: String,
}

#[derive(sqlx::FromRow)]
struct TagSql {
    id: Uuid,
    name: String,
    archived_at: Option<DateTime<Utc>>,
}

fn exercise_dto(row: ExerciseSql, tags: Vec<TagDto>) -> ExerciseDto {
    ExerciseDto {
        id: row.id,
        name: row.name,
        description: row.description,
        category: row.category,
        video_url: row.video_url,
        record_lift: row.record_lift,
        archived: row.archived_at.is_some(),
        tags,
    }
}

async fn list_exercises(
    State(state): State<AppState>,
    Ready(_actor): Ready,
    Query(query): Query<ExerciseQuery>,
) -> Result<Json<Vec<ExerciseDto>>, AppError> {
    let category = match query.category.as_deref() {
        Some(value) if !value.is_empty() => Some(validate::category(value)?),
        _ => None,
    };
    let pattern = query
        .q
        .as_deref()
        .map(str::trim)
        .filter(|q| !q.is_empty())
        .map(like_contains);
    let tag_ids = parse_tag_ids(query.tags.as_deref())?;
    let filter = access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let version = state::catalog_version(&state).await;
    let cache_key = format!(
        "catalog:{version}:{}:{}:{}:{}",
        category.as_deref().unwrap_or(""),
        pattern.as_deref().unwrap_or(""),
        tag_ids
            .iter()
            .map(ToString::to_string)
            .collect::<Vec<_>>()
            .join(","),
        filter.key()
    );
    if let Some(hit) = state::cache_get(&state, &cache_key).await {
        if let Ok(rows) = serde_json::from_str::<Vec<ExerciseDto>>(&hit) {
            return Ok(Json(rows));
        }
    }
    let rows = fetch_exercises(&state, filter, category, pattern, &tag_ids).await?;
    if let Ok(encoded) = serde_json::to_string(&rows) {
        state::cache_set(&state, &cache_key, &encoded, 60).await;
    }
    Ok(Json(rows))
}

async fn fetch_exercises(
    state: &AppState,
    filter: access::ArchiveFilter,
    category: Option<String>,
    pattern: Option<String>,
    tag_ids: &[Uuid],
) -> Result<Vec<ExerciseDto>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ExerciseSql,
        r#"select e.id, e.name, e.description, e.category, e.video_url, e.record_lift, e.archived_at
           from exercises e
           where (($1::bool and e.archived_at is null) or ($2::bool and e.archived_at is not null))
             and ($3::text is null or e.category = $3)
             and ($4::text is null or e.name ilike $4 escape '\')
           order by e.category, e.name"#,
        filter.show_active,
        filter.show_archived,
        category,
        pattern
    )?;
    let links = dbq!(
        fetch_all,
        pool & state.pool,
        TagLink,
        r#"select et.exercise_id, t.id, t.name
           from exercise_tags et
           join tags t on t.id = et.tag_id and t.archived_at is null
           order by t.name"#
    )?;
    let mut tags_by_exercise: std::collections::HashMap<Uuid, Vec<TagDto>> =
        std::collections::HashMap::new();
    for link in links {
        tags_by_exercise
            .entry(link.exercise_id)
            .or_default()
            .push(TagDto {
                id: link.id,
                name: link.name,
                archived: false,
            });
    }
    let wanted: std::collections::HashSet<Uuid> = tag_ids.iter().copied().collect();
    Ok(rows
        .into_iter()
        .filter_map(|row| {
            let tags = tags_by_exercise.remove(&row.id).unwrap_or_default();
            if !wanted.is_empty() && !tags.iter().any(|tag| wanted.contains(&tag.id)) {
                return None;
            }
            Some(exercise_dto(row, tags))
        })
        .collect())
}

async fn get_exercise(
    State(state): State<AppState>,
    Ready(_actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<ExerciseDto>, AppError> {
    let rows = fetch_exercises(
        &state,
        access::ArchiveFilter::resolve(None, Some(true)),
        None,
        None,
        &[],
    )
    .await?;
    rows.into_iter()
        .find(|row| row.id == id)
        .map(Json)
        .ok_or(AppError::NotFound)
}

async fn create_exercise(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewExercise>,
) -> Result<Json<ExerciseDto>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa")?;
    let category = validate::category(&body.category)?;
    let description = validate::notes(body.description.as_deref().unwrap_or(""))?;
    let video = optional_video(body.video_url)?;
    let record = optional_record(body.record_lift)?;
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(scalar_one, tx tx, r#"insert into exercises (name, description, category, video_url, record_lift, created_by)
           values ($1, $2, $3, $4, $5, $6)
           returning id"#, name, description, category, video, record, actor.id)?;
    replace_tags(&mut tx, id, &body.tag_ids).await?;
    tx.commit().await?;
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "create",
        "exercise",
        Some(id),
        serde_json::json!({"name": body.name}),
    )
    .await?;
    get_exercise(State(state), Ready(actor), Path(id)).await
}

async fn patch_exercise(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchExercise>,
) -> Result<Json<ExerciseDto>, AppError> {
    require_staff(&actor)?;
    let exists: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select id from exercises where id = $1",
        id
    )?;
    if exists.is_none() {
        return Err(AppError::NotFound);
    }
    let name = match body.name {
        Some(value) => Some(validate::trimmed(&value, 2, 120, "Nazwa")?),
        None => None,
    };
    let description = match body.description {
        Some(value) => Some(validate::notes(&value)?),
        None => None,
    };
    let category = match body.category {
        Some(value) => Some(validate::category(&value)?),
        None => None,
    };
    let record = match body.record_lift {
        Some(Some(value)) => Some(Some(validate::record_lift(&value)?)),
        Some(None) => Some(None),
        None => None,
    };
    let video = match body.video_url {
        Some(Some(value)) => Some(Some(validate::https_url(&value)?)),
        Some(None) => Some(None),
        None => None,
    };
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, r#"update exercises set
             name = coalesce($2, name),
             description = coalesce($3, description),
             category = coalesce($4, category),
             updated_at = now()
           where id = $1"#, id, name, description, category)?;
    if let Some(video) = video {
        dbq!(execute, tx tx, "update exercises set video_url = $2, updated_at = now() where id = $1", id, video)?;
    }
    if let Some(record) = record {
        dbq!(execute, tx tx, "update exercises set record_lift = $2, updated_at = now() where id = $1", id, record)?;
    }
    if let Some(archived) = body.archived {
        dbq!(execute, tx tx, "update exercises set archived_at = case when $2 then now() else null end, updated_at = now() where id = $1", id, archived)?;
    }
    if let Some(tag_ids) = &body.tag_ids {
        replace_tags(&mut tx, id, tag_ids).await?;
    }
    tx.commit().await?;
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "update",
        "exercise",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    get_exercise(State(state), Ready(actor), Path(id)).await
}

async fn archive_exercise(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<ExerciseDto>, AppError> {
    patch_exercise(
        State(state),
        Ready(actor),
        Path(id),
        ValidatedJson(PatchExercise {
            name: None,
            description: None,
            category: None,
            video_url: None,
            tag_ids: None,
            record_lift: None,
            archived: Some(true),
        }),
    )
    .await
}

async fn restore_exercise(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<ExerciseDto>, AppError> {
    patch_exercise(
        State(state),
        Ready(actor),
        Path(id),
        ValidatedJson(PatchExercise {
            name: None,
            description: None,
            category: None,
            video_url: None,
            tag_ids: None,
            record_lift: None,
            archived: Some(false),
        }),
    )
    .await
}

async fn list_tags(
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

async fn create_tag(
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

async fn patch_tag(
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

async fn archive_tag(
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

async fn restore_tag(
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

async fn replace_tags(
    tx: &mut crate::pg::Tx<'_>,
    exercise_id: Uuid,
    tag_ids: &[Uuid],
) -> Result<(), AppError> {
    for tag_id in tag_ids {
        let found: Option<Uuid> = dbq!(scalar_opt, tx tx, "select id from tags where id = $1 and archived_at is null", tag_id)?;
        if found.is_none() {
            return Err(AppError::validation("Nieznany tag".into()));
        }
    }
    dbq!(execute, tx tx, "delete from exercise_tags where exercise_id = $1", exercise_id)?;
    for tag_id in tag_ids {
        dbq!(execute, tx tx, "insert into exercise_tags (exercise_id, tag_id) values ($1, $2)", exercise_id, tag_id)?;
    }
    Ok(())
}

fn parse_tag_ids(raw: Option<&str>) -> Result<Vec<Uuid>, AppError> {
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

fn optional_video(value: Option<String>) -> Result<Option<String>, AppError> {
    match value {
        Some(value) if !value.trim().is_empty() => Ok(Some(validate::https_url(&value)?)),
        _ => Ok(None),
    }
}

fn optional_record(value: Option<String>) -> Result<Option<String>, AppError> {
    match value {
        Some(value) if !value.trim().is_empty() => Ok(Some(validate::record_lift(&value)?)),
        _ => Ok(None),
    }
}
