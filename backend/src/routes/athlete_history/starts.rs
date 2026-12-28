use super::*;

#[derive(sqlx::FromRow)]
pub(super) struct StartRow {
    id: Uuid,
    athlete_id: Uuid,
    date: NaiveDate,
    competition_name: String,
    category: Option<String>,
    snatch_attempts: sqlx::types::Json<Value>,
    snatch_result_kg: Option<f64>,
    cj_attempts: sqlx::types::Json<Value>,
    cj_result_kg: Option<f64>,
    total_kg: f64,
    sinclair: Option<f64>,
    bodyweight_kg: Option<f64>,
    place: Option<i32>,
    note: String,
    historical: bool,
    created_by: Option<Uuid>,
    created_at: chrono::DateTime<chrono::Utc>,
    updated_at: chrono::DateTime<chrono::Utc>,
}

const START_SELECT: &str = r#"select id, athlete_id, date, competition_name, category,
       snatch_attempts, snatch_result_kg, cj_attempts, cj_result_kg,
       total_kg, sinclair, bodyweight_kg, place, note, historical,
       created_by, created_at, updated_at
   from athlete_starts"#;

pub(super) fn start_json(row: &StartRow) -> Value {
    json!({
        "id": row.id,
        "athlete_id": row.athlete_id,
        "date": row.date,
        "competition_name": row.competition_name,
        "category": row.category,
        "snatch_attempts": row.snatch_attempts.0,
        "snatch_result_kg": row.snatch_result_kg,
        "cj_attempts": row.cj_attempts.0,
        "cj_result_kg": row.cj_result_kg,
        "total_kg": row.total_kg,
        "sinclair": row.sinclair,
        "bodyweight_kg": row.bodyweight_kg,
        "place": row.place,
        "note": row.note,
        "historical": row.historical,
        "created_by": row.created_by,
        "created_at": row.created_at,
        "updated_at": row.updated_at,
    })
}

#[derive(Deserialize, Clone)]
pub(super) struct Attempt {
    kg: f64,
    success: bool,
}

#[derive(Deserialize)]
pub(super) struct StartBody {
    date: String,
    competition_name: String,
    category: Option<String>,
    snatch_attempts: Option<Vec<Attempt>>,
    snatch_result_kg: Option<f64>,
    cj_attempts: Option<Vec<Attempt>>,
    cj_result_kg: Option<f64>,
    bodyweight_kg: Option<f64>,
    place: Option<i32>,
    note: Option<String>,
    historical: Option<bool>,
}

/// Walidacja prób boju: maks. 3, ciężar 0–500 kg. Zwraca (JSON prób,
/// wynik boju): z prób = najcięższa zaliczona (0 = wszystkie spalone),
/// bez prób = wynik podany wprost (albo brak).
fn validate_attempts(
    attempts: Option<Vec<Attempt>>,
    result: Option<f64>,
    label: &str,
) -> Result<(Value, Option<f64>), AppError> {
    let attempts = attempts.unwrap_or_default();
    if attempts.len() > 3 {
        return Err(AppError::validation(format!(
            "{label}: maksymalnie 3 próby"
        )));
    }
    let mut json_attempts = Vec::new();
    let mut best: Option<f64> = None;
    for attempt in &attempts {
        let kg = validate::kg(attempt.kg, label)?;
        if kg <= 0.0 {
            return Err(AppError::validation(format!(
                "{label}: ciężar próby musi być większy od 0 kg"
            )));
        }
        if attempt.success {
            best = Some(best.map_or(kg, |current: f64| current.max(kg)));
        }
        json_attempts.push(json!({ "kg": kg, "success": attempt.success }));
    }
    if !attempts.is_empty() {
        return Ok((Value::Array(json_attempts), Some(best.unwrap_or(0.0))));
    }
    let result = match result {
        None => None,
        Some(value) => Some(validate::kg(value, label)?),
    };
    Ok((Value::Array(json_attempts), result))
}

struct PreparedStart {
    date: NaiveDate,
    competition_name: String,
    category: Option<String>,
    snatch_attempts: Value,
    snatch_result_kg: Option<f64>,
    cj_attempts: Value,
    cj_result_kg: Option<f64>,
    total_kg: f64,
    sinclair: Option<f64>,
    bodyweight_kg: Option<f64>,
    place: Option<i32>,
    note: String,
    historical: bool,
}

fn prepare_start(body: StartBody, athlete: &AthleteRow) -> Result<PreparedStart, AppError> {
    let date = validate::date(body.date.trim())?;
    let today = rules::warsaw_now().date_naive();
    if date > today {
        return Err(AppError::validation(
            "Data startu nie może być z przyszłości".into(),
        ));
    }
    let competition_name = validate::trimmed(&body.competition_name, 2, 120, "Nazwa zawodów")?;
    let category = match body.category.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(raw) => Some(validate::trimmed(raw, 1, 40, "Kategoria")?),
    };
    let (snatch_attempts, snatch_result_kg) =
        validate_attempts(body.snatch_attempts, body.snatch_result_kg, "Rwanie")?;
    let (cj_attempts, cj_result_kg) =
        validate_attempts(body.cj_attempts, body.cj_result_kg, "Podrzut")?;
    if snatch_result_kg.is_none() && cj_result_kg.is_none() {
        return Err(AppError::validation(
            "Podaj próby albo wynik przynajmniej jednego boju".into(),
        ));
    }
    // Dwubój tylko przy zaliczonych obu bojach; spalony bój = 0.
    let total_kg = match (snatch_result_kg, cj_result_kg) {
        (Some(snatch), Some(cj)) if snatch > 0.0 && cj > 0.0 => rules::round2(snatch + cj),
        _ => 0.0,
    };
    let bodyweight_kg = match body.bodyweight_kg {
        None | Some(0.0) => None,
        Some(value) => Some(validate::body_kg(value)?),
    };
    let sinclair = match (
        total_kg,
        bodyweight_kg,
        athlete.sex.as_deref().and_then(Sex::parse),
    ) {
        (total, Some(bodyweight), Some(sex)) if total > 0.0 => {
            Some(rules::sinclair_total(total, bodyweight, sex))
        }
        _ => None,
    };
    let place = match body.place {
        None | Some(0) => None,
        Some(value) => Some(validate::positive_int(value, 1, 999, "Miejsce")?),
    };
    Ok(PreparedStart {
        date,
        competition_name,
        category,
        snatch_attempts,
        snatch_result_kg,
        cj_attempts,
        cj_result_kg,
        total_kg,
        sinclair,
        bodyweight_kg,
        place,
        note: validate::notes(body.note.as_deref().unwrap_or(""))?,
        historical: body.historical.unwrap_or(true),
    })
}

async fn load_start(
    state: &AppState,
    athlete_id: Uuid,
    start_id: Uuid,
) -> Result<StartRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        StartRow,
        &format!("{START_SELECT} where id = $1 and athlete_id = $2"),
        start_id,
        athlete_id
    )?
    .ok_or(AppError::NotFound)
}

/// GET /athletes/{id}/starts — historia startów (najnowsze pierwsze).
pub(super) async fn list_starts(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
) -> Result<Json<Value>, AppError> {
    require_flag(&state, "start_history", "Historia startów").await?;
    let athlete = resolve_athlete(&state, &actor, &id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        StartRow,
        &format!(
            "{START_SELECT} where athlete_id = $1 order by date desc, created_at desc limit 500"
        ),
        athlete.user_id
    )?;
    Ok(Json(json!({
        "athlete_id": athlete.user_id,
        "slug": athlete.slug,
        "starts": rows.iter().map(start_json).collect::<Vec<_>>(),
    })))
}

/// POST /athletes/{id}/starts — trener uzupełnia start (historyczny
/// domyślnie). Dwubój i Sinclair liczone przez backend.
pub(super) async fn create_start(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
    ValidatedJson(body): ValidatedJson<StartBody>,
) -> Result<Json<Value>, AppError> {
    require_flag(&state, "start_history", "Historia startów").await?;
    let athlete = resolve_athlete(&state, &actor, &id).await?;
    require_start_editor(&actor)?;
    let prepared = prepare_start(body, &athlete)?;
    let start_id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into athlete_starts
           (athlete_id, date, competition_name, category, snatch_attempts,
            snatch_result_kg, cj_attempts, cj_result_kg, total_kg, sinclair,
            bodyweight_kg, place, note, historical, created_by)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15)
           returning id"#,
        athlete.user_id,
        prepared.date,
        prepared.competition_name,
        prepared.category,
        sqlx::types::Json(prepared.snatch_attempts),
        prepared.snatch_result_kg,
        sqlx::types::Json(prepared.cj_attempts),
        prepared.cj_result_kg,
        prepared.total_kg,
        prepared.sinclair,
        prepared.bodyweight_kg,
        prepared.place,
        prepared.note,
        prepared.historical,
        actor.id
    )?;
    access::audit(
        &state,
        actor.id,
        "create",
        "athlete_start",
        Some(start_id),
        json!({ "athlete_id": athlete.user_id, "date": prepared.date }),
    )
    .await?;
    Ok(Json(start_json(
        &load_start(&state, athlete.user_id, start_id).await?,
    )))
}

/// GET /athletes/{id}/starts/{start_id}
pub(super) async fn get_start(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, start_id)): Path<(String, Uuid)>,
) -> Result<Json<Value>, AppError> {
    require_flag(&state, "start_history", "Historia startów").await?;
    let athlete = resolve_athlete(&state, &actor, &id).await?;
    Ok(Json(start_json(
        &load_start(&state, athlete.user_id, start_id).await?,
    )))
}

/// PATCH /athletes/{id}/starts/{start_id} — pełna podmiana pól startu
/// (jak POST), dwubój/Sinclair przeliczane.
pub(super) async fn patch_start(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, start_id)): Path<(String, Uuid)>,
    ValidatedJson(body): ValidatedJson<StartBody>,
) -> Result<Json<Value>, AppError> {
    require_flag(&state, "start_history", "Historia startów").await?;
    let athlete = resolve_athlete(&state, &actor, &id).await?;
    require_start_editor(&actor)?;
    load_start(&state, athlete.user_id, start_id).await?;
    let prepared = prepare_start(body, &athlete)?;
    dbq!(
        execute,
        pool & state.pool,
        r#"update athlete_starts set
             date = $3, competition_name = $4, category = $5,
             snatch_attempts = $6, snatch_result_kg = $7, cj_attempts = $8,
             cj_result_kg = $9, total_kg = $10, sinclair = $11,
             bodyweight_kg = $12, place = $13, note = $14,
             historical = $15, updated_at = now()
           where id = $1 and athlete_id = $2"#,
        start_id,
        athlete.user_id,
        prepared.date,
        prepared.competition_name,
        prepared.category,
        sqlx::types::Json(prepared.snatch_attempts),
        prepared.snatch_result_kg,
        sqlx::types::Json(prepared.cj_attempts),
        prepared.cj_result_kg,
        prepared.total_kg,
        prepared.sinclair,
        prepared.bodyweight_kg,
        prepared.place,
        prepared.note,
        prepared.historical
    )?;
    access::audit(
        &state,
        actor.id,
        "update",
        "athlete_start",
        Some(start_id),
        json!({ "athlete_id": athlete.user_id, "date": prepared.date }),
    )
    .await?;
    Ok(Json(start_json(
        &load_start(&state, athlete.user_id, start_id).await?,
    )))
}

/// DELETE /athletes/{id}/starts/{start_id} — trwałe usunięcie wpisu
/// historii (audyt zostaje).
pub(super) async fn delete_start(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, start_id)): Path<(String, Uuid)>,
) -> Result<Json<Value>, AppError> {
    require_flag(&state, "start_history", "Historia startów").await?;
    let athlete = resolve_athlete(&state, &actor, &id).await?;
    require_start_editor(&actor)?;
    let deleted = dbq!(
        execute,
        pool & state.pool,
        "delete from athlete_starts where id = $1 and athlete_id = $2",
        start_id,
        athlete.user_id
    )?;
    if deleted.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    access::audit(
        &state,
        actor.id,
        "delete",
        "athlete_start",
        Some(start_id),
        json!({ "athlete_id": athlete.user_id }),
    )
    .await?;
    Ok(Json(json!({ "ok": true })))
}
