use super::*;

pub(super) async fn create_exercise(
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
    ensure_name_free(&state, &name, None).await?;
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

pub(super) async fn patch_exercise(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchExercise>,
) -> Result<Json<ExerciseDto>, AppError> {
    require_staff(&actor)?;
    let current = dbq!(
        fetch_optional,
        pool & state.pool,
        (String, Option<DateTime<Utc>>),
        "select name, archived_at from exercises where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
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
    // Nazwa ma być unikalna wśród aktywnych także po przywróceniu
    // z archiwum (indeks częściowy pilnuje tego w bazie).
    let final_name = name.clone().unwrap_or_else(|| current.0.clone());
    let final_archived = body.archived.unwrap_or(current.1.is_some());
    if !final_archived {
        ensure_name_free(&state, &final_name, Some(id)).await?;
    }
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

pub(super) async fn archive_exercise(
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

pub(super) async fn restore_exercise(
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

/// Trwałe usunięcie ćwiczenia (staff). Ćwiczenie używane w planach
/// (też jako baza procentu), dzienniku albo propozycjach progresji
/// nie znika — 409 z liczbami i sugestią archiwizacji. Rekordy nie
/// mają FK do ćwiczeń (lift + log_set), więc dziennik pokrywa historię.
pub(super) async fn delete_exercise(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let mut tx = state.pool.begin().await?;
    let name: String = dbq!(
        scalar_opt,
        tx tx,
        "select name from exercises where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let usage: Vec<(&str, i64)> = vec![
        (
            "w planach",
            dbq!(scalar_one, tx tx, "select count(*) from plan_items where exercise_id = $1", id)?,
        ),
        (
            "jako baza procentu w planach",
            dbq!(scalar_one, tx tx, "select count(*) from plan_items where percent_exercise_id = $1", id)?,
        ),
        (
            "w dzienniku treningowym (serie)",
            dbq!(scalar_one, tx tx, "select count(*) from log_sets where exercise_id = $1", id)?,
        ),
        (
            "w propozycjach progresji",
            dbq!(scalar_one, tx tx, "select count(*) from progression_proposals where exercise_id = $1", id)?,
        ),
    ];
    let used: Vec<String> = usage
        .into_iter()
        .filter(|(_, count)| *count > 0)
        .map(|(where_, count)| format!("{where_}: {count}"))
        .collect();
    if !used.is_empty() {
        return Err(AppError::conflict(format!(
            "Nie można trwale usunąć ćwiczenia „{name}”: jest używane ({}). \
             Zarchiwizuj je zamiast usuwać — zniknie ze słownika, a plany i historia zostaną.",
            used.join(", ")
        )));
    }
    dbq!(execute, tx tx, "delete from exercise_tags where exercise_id = $1", id)?;
    dbq!(execute, tx tx, "delete from exercises where id = $1", id)?;
    tx.commit().await?;
    state::bump_catalog(&state).await;
    access::audit(
        &state,
        actor.id,
        "delete",
        "exercise",
        Some(id),
        serde_json::json!({"name": name}),
    )
    .await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn ensure_name_free(
    state: &AppState,
    name: &str,
    exclude_id: Option<Uuid>,
) -> Result<(), AppError> {
    let clash: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select id from exercises
           where archived_at is null and lower(name) = lower($1)
             and ($2::uuid is null or id <> $2)
           limit 1"#,
        name,
        exclude_id
    )?;
    if clash.is_some() {
        return Err(AppError::conflict(format!(
            "Ćwiczenie o nazwie „{name}” już istnieje w słowniku. \
             Wybierz inną nazwę albo przywróć istniejące z archiwum."
        )));
    }
    Ok(())
}
