use super::*;

#[derive(Deserialize)]
pub(super) struct ExerciseQuery {
    pub(super) q: Option<String>,
    pub(super) category: Option<String>,
    pub(super) tags: Option<String>,
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
}

#[derive(Deserialize)]
pub(super) struct NewExercise {
    pub(super) name: String,
    pub(super) description: Option<String>,
    pub(super) category: String,
    pub(super) video_url: Option<String>,
    pub(super) tag_ids: Vec<Uuid>,
    pub(super) record_lift: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct PatchExercise {
    pub(super) name: Option<String>,
    pub(super) description: Option<String>,
    pub(super) category: Option<String>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) video_url: Option<Option<String>>,
    pub(super) tag_ids: Option<Vec<Uuid>>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) record_lift: Option<Option<String>>,
    pub(super) archived: Option<bool>,
}

#[derive(Deserialize)]
pub(super) struct NewTag {
    pub(super) name: String,
}

#[derive(Deserialize)]
pub(super) struct PatchTag {
    pub(super) name: Option<String>,
}

#[derive(Serialize, Deserialize)]
pub(super) struct TagDto {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) archived: bool,
}

#[derive(Serialize, Deserialize)]
pub(super) struct ExerciseDto {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) description: String,
    pub(super) category: String,
    pub(super) video_url: Option<String>,
    pub(super) record_lift: Option<String>,
    pub(super) archived: bool,
    pub(super) tags: Vec<TagDto>,
}

#[derive(sqlx::FromRow)]
pub(super) struct ExerciseSql {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) description: String,
    pub(super) category: String,
    pub(super) video_url: Option<String>,
    pub(super) record_lift: Option<String>,
    pub(super) archived_at: Option<DateTime<Utc>>,
}

#[derive(sqlx::FromRow)]
pub(super) struct TagLink {
    pub(super) exercise_id: Uuid,
    pub(super) id: Uuid,
    pub(super) name: String,
}

#[derive(sqlx::FromRow)]
pub(super) struct TagSql {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) archived_at: Option<DateTime<Utc>>,
}

pub(super) fn exercise_dto(row: ExerciseSql, tags: Vec<TagDto>) -> ExerciseDto {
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

pub(super) async fn list_exercises(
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

pub(super) async fn fetch_exercises(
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

pub(super) async fn get_exercise(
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
