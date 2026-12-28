use super::*;

pub(super) async fn resolve_athlete(
    state: &AppState,
    actor: &Actor,
    requested: Option<Uuid>,
) -> Result<Uuid, AppError> {
    if let Some(preview) = actor.preview_as {
        require_athlete(state, actor, preview).await?;
        return Ok(preview);
    }
    match requested {
        Some(id) => {
            require_athlete(state, actor, id).await?;
            Ok(id)
        }
        None if actor.has_athlete_profile || !actor.is_staff() => Ok(actor.id),
        None => Err(AppError::validation("Wskaż zawodnika".into())),
    }
}

pub(super) async fn current_prs(
    state: &AppState,
    athlete_id: Uuid,
) -> Result<HashMap<String, f64>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, Option<f64>),
        "select lift, max(weight_kg) from personal_records where athlete_id = $1 and archived_at is null group by lift",
        athlete_id
    )?;
    let mut map = HashMap::new();
    for (lift, weight) in rows {
        if let Some(weight) = weight {
            map.insert(lift, weight);
        }
    }
    Ok(map)
}

pub(super) async fn latest_body(
    state: &AppState,
    athlete_id: Uuid,
) -> Result<Option<f64>, AppError> {
    let value = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select weight_kg from body_weight_entries
           where athlete_id = $1 order by recorded_on desc limit 1"#,
        athlete_id
    )?;
    Ok(value)
}

pub(super) fn resolve_load(
    load_type: &str,
    load_value: f64,
    percent_basis: Option<&str>,
    record_lift: Option<&str>,
    prs: &HashMap<String, f64>,
) -> Option<f64> {
    if load_type == "kg" {
        return Some(rules::round2(load_value));
    }
    let basis = percent_basis.or(record_lift)?;
    let record = prs.get(basis)?;
    Some(rules::ceil_kg(record * load_value / 100.0))
}

pub(super) fn page_limit(requested: Option<i64>, default: i64, max: i64) -> i64 {
    requested.unwrap_or(default).clamp(1, max)
}

pub(super) async fn load_logs_page(
    state: &AppState,
    athlete_id: Uuid,
    from: NaiveDate,
    to: NaiveDate,
    limit: i64,
    cursor: Option<Uuid>,
) -> Result<Vec<LogDto>, AppError> {
    let heads = if let Some(cursor_id) = cursor {
        dbq!(
            fetch_all,
            pool & state.pool,
            LogHead,
            r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes,
                      title, location_type, location_name, session_type, starts_at_time
               from workout_logs
               where athlete_id = $1 and session_date between $2 and $3
                 and (session_date, created_at, id) < (
                   select session_date, created_at, id from workout_logs where id = $4
                 )
               order by session_date desc, created_at desc, id desc
               limit $5"#,
            athlete_id,
            from,
            to,
            cursor_id,
            limit
        )?
    } else {
        dbq!(
            fetch_all,
            pool & state.pool,
            LogHead,
            r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes,
                      title, location_type, location_name, session_type, starts_at_time
               from workout_logs
               where athlete_id = $1 and session_date between $2 and $3
               order by session_date desc, created_at desc, id desc
               limit $4"#,
            athlete_id,
            from,
            to,
            limit
        )?
    };
    assemble_logs(state, heads).await
}

async fn assemble_logs(state: &AppState, heads: Vec<LogHead>) -> Result<Vec<LogDto>, AppError> {
    if heads.is_empty() {
        return Ok(Vec::new());
    }
    let ids: Vec<Uuid> = heads.iter().map(|head| head.id).collect();
    let mut sets_by_log: HashMap<Uuid, Vec<LogSetDto>> = HashMap::new();
    let mut comments_by_log: HashMap<Uuid, Vec<CommentDto>> = HashMap::new();
    for id in &ids {
        sets_by_log.insert(*id, Vec::new());
        comments_by_log.insert(*id, Vec::new());
    }
    // Jedno zapytanie na serie i komentarze zakresu zamiast N+1 per wpis.
    // Lista id jest mała (limit strony), więc pętla IN jest zbędna —
    // bierzemy serie po log_id z zakresu dat zawodnika i filtrujemy w pamięci.
    let athlete_id = heads[0].athlete_id;
    let from = heads
        .iter()
        .map(|head| head.session_date)
        .min()
        .unwrap_or(heads[0].session_date);
    let to = heads
        .iter()
        .map(|head| head.session_date)
        .max()
        .unwrap_or(heads[0].session_date);
    let set_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            String,
            i32,
            i32,
            f64,
            Option<f64>,
            bool,
            bool,
            String
        ),
        r#"select s.log_id, s.id, s.exercise_id, e.name as exercise_name, s.set_index, s.reps,
                  s.weight_kg, s.rpe, s.skipped, s.success, s.notes
           from log_sets s
           join exercises e on e.id = s.exercise_id
           join workout_logs wl on wl.id = s.log_id
           where wl.athlete_id = $1 and wl.session_date between $2 and $3
           order by s.log_id, s.set_index"#,
        athlete_id,
        from,
        to
    )?;
    for (
        log_id,
        id,
        exercise_id,
        exercise_name,
        set_index,
        reps,
        weight_kg,
        rpe,
        skipped,
        success,
        notes,
    ) in set_rows
    {
        if let Some(bucket) = sets_by_log.get_mut(&log_id) {
            bucket.push(LogSetDto {
                id,
                exercise_id,
                exercise_name,
                set_index,
                reps,
                weight_kg,
                rpe,
                skipped,
                success,
                notes,
            });
        }
    }
    let comment_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, String, chrono::DateTime<chrono::Utc>),
        r#"select c.log_id, c.id, u.display_name, c.body, c.created_at
           from workout_comments c
           join users u on u.id = c.author_id
           join workout_logs wl on wl.id = c.log_id
           where wl.athlete_id = $1 and wl.session_date between $2 and $3
           order by c.created_at"#,
        athlete_id,
        from,
        to
    )?;
    for (log_id, id, author_name, body, created_at) in comment_rows {
        if let Some(bucket) = comments_by_log.get_mut(&log_id) {
            bucket.push(CommentDto {
                id,
                author_name,
                body,
                created_at,
            });
        }
    }
    Ok(heads
        .into_iter()
        .map(|head| LogDto {
            id: head.id,
            athlete_id: head.athlete_id,
            date: head.session_date,
            assignment_id: head.assignment_id,
            wellbeing: head.wellbeing,
            notes: head.notes,
            title: head.title,
            location_label: sessions::location_label(&head.location_type),
            location_type: head.location_type,
            location_name: head.location_name,
            session_type_label: sessions::session_type_label(&head.session_type),
            session_type: head.session_type,
            starts_at_time: head.starts_at_time,
            sets: sets_by_log.remove(&head.id).unwrap_or_default(),
            comments: comments_by_log.remove(&head.id).unwrap_or_default(),
        })
        .collect())
}

pub(super) async fn load_log(state: &AppState, id: Uuid) -> Result<LogDto, AppError> {
    let head = dbq!(
        fetch_optional,
        pool & state.pool,
        LogHead,
        r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes,
                  title, location_type, location_name, session_type, starts_at_time
           from workout_logs where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let sets = dbq!(
        fetch_all,
        pool & state.pool,
        SetRow,
        r#"select s.id, s.exercise_id, e.name as exercise_name, s.set_index, s.reps,
                  s.weight_kg, s.rpe, s.skipped, s.success, s.notes
           from log_sets s
           join exercises e on e.id = s.exercise_id
           where s.log_id = $1
           order by s.set_index"#,
        id
    )?;
    let comments = load_comments(state, id).await?;
    Ok(LogDto {
        id: head.id,
        athlete_id: head.athlete_id,
        date: head.session_date,
        assignment_id: head.assignment_id,
        wellbeing: head.wellbeing,
        notes: head.notes,
        title: head.title,
        location_label: sessions::location_label(&head.location_type),
        location_type: head.location_type,
        location_name: head.location_name,
        session_type_label: sessions::session_type_label(&head.session_type),
        session_type: head.session_type,
        starts_at_time: head.starts_at_time,
        sets: sets
            .into_iter()
            .map(|set| LogSetDto {
                id: set.id,
                exercise_id: set.exercise_id,
                exercise_name: set.exercise_name,
                set_index: set.set_index,
                reps: set.reps,
                weight_kg: set.weight_kg,
                rpe: set.rpe,
                skipped: set.skipped,
                success: set.success,
                notes: set.notes,
            })
            .collect(),
        comments,
    })
}

pub(super) async fn load_comments(
    state: &AppState,
    log_id: Uuid,
) -> Result<Vec<CommentDto>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, chrono::DateTime<chrono::Utc>),
        r#"select c.id, u.display_name, c.body, c.created_at
           from workout_comments c
           join users u on u.id = c.author_id
           where c.log_id = $1
           order by c.created_at"#,
        log_id
    )?;
    Ok(rows
        .into_iter()
        .map(|(id, author_name, body, created_at)| CommentDto {
            id,
            author_name,
            body,
            created_at,
        })
        .collect())
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct PatchRecord {
    pub(super) weight_kg: Option<f64>,
    pub(super) achieved_on: Option<String>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct CommentBody {
    pub(super) body: String,
}

#[derive(Deserialize)]
pub(super) struct SearchQuery {
    pub(super) q: Option<String>,
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
}

pub(super) async fn patch_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchRecord>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    if row.1 == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = match body.weight_kg {
        Some(value) => Some(validate::record_kg(value, "Rekord")?),
        None => None,
    };
    let date = match body.achieved_on {
        Some(value) => Some(validate::past_date(&value, "Data rekordu")?),
        None => None,
    };
    // Rekord klubu sprawdzamy tylko, gdy aktywny rekord rwania/podrzutu
    // faktycznie urósł (row.2 = waga sprzed edycji, row.3 = archived_at).
    let club_check = row.3.is_none()
        && matches!(row.1.as_str(), "snatch" | "clean_and_jerk")
        && weight.is_some_and(|new_weight| new_weight > row.2 + 0.001);
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update personal_records
           set weight_kg = coalesce($2, weight_kg),
               achieved_on = coalesce($3, achieved_on)
           where id = $1"#,
        id,
        weight,
        date
    )?;
    records::sync_total(&mut tx, row.0).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1}),
    )
    .await?;
    tx.commit().await?;
    if club_check {
        club_record_check_logged(&state, row.0).await;
    }
    Ok(Json(json!({"ok": true})))
}

pub(super) async fn archive_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update personal_records set archived_at = now() where id = $1", id)?;
    records::sync_total(&mut tx, row.0).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "archive",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

pub(super) async fn restore_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update personal_records set archived_at = null where id = $1", id)?;
    records::sync_total(&mut tx, row.0).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "restore",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

/// Trwałe usunięcie rekordu (web/Android: „Usuń”). Osobne od archiwizacji
/// (`DELETE /records/{id}` + restore): wiersz znika z bazy, a bieżący
/// rekord przelicza się z pozostałej historii. Dostęp jak przy edycji:
/// zawodnik własny, trener podopiecznego, admin klubu, superadmin.
pub(super) async fn delete_record_permanent(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = record_owner(&state, id).await?;
    require_athlete(&state, &actor, row.0).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "delete from personal_records where id = $1",
        id
    )?;
    records::sync_total(&mut tx, row.0).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete_permanent",
        "personal_record",
        Some(id),
        json!({"athlete_id": row.0, "lift": row.1, "weight_kg": row.2}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

/// (athlete_id, lift, weight_kg, archived_at) rekordu.
pub(super) async fn record_owner(
    state: &AppState,
    id: Uuid,
) -> Result<(Uuid, String, f64, Option<chrono::DateTime<chrono::Utc>>), AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String, f64, Option<chrono::DateTime<chrono::Utc>>),
        "select athlete_id, lift, weight_kg, archived_at from personal_records where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)
}

pub(super) async fn comment_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CommentBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let log = load_log(&state, id).await?;
    require_athlete(&state, &actor, log.athlete_id).await?;
    let text = notes(&body.body)?;
    if text.is_empty() {
        return Err(AppError::validation("Komentarz nie może być pusty".into()));
    }
    let mut tx = state.pool.begin().await?;
    let comment_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into workout_comments (log_id, author_id, body) values ($1, $2, $3) returning id",
        id,
        actor.id,
        &text
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "workout_comment",
        Some(comment_id),
        json!({"log_id": id, "athlete_id": log.athlete_id}),
    )
    .await?;
    tx.commit().await?;
    if let Err(err) = notify::notify_user(
        &state,
        log.athlete_id,
        "comment",
        "Komentarz trenera",
        &text,
        Some(notify::EntityRef::workout_log(id)),
    )
    .await
    {
        tracing::warn!(error = %err, "powiadomienie o komentarzu nie wyszło");
    }
    Ok(Json(json!({"ok": true, "id": comment_id})))
}
