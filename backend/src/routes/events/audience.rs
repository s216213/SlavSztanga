use super::*;

// ---------------------------------------------------------------------------
// Wybrani odbiorcy (visibility='selected') i zewnętrzni uczestnicy
// (osoby bez kont na liście jadących: inna grupa, inny trener, poza
// platformą). Odbiorca widzi zawody przed zgłoszeniem; zgłoszenie to
// osobny wpis w event_entries. Niewybrani nie widzą wydarzenia wcale.
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
pub(super) struct AudienceRow {
    pub(super) athlete_id: Uuid,
    pub(super) display_name: String,
}

pub(super) async fn load_audience(
    state: &AppState,
    event_id: Uuid,
) -> Result<Vec<AudienceRow>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AudienceRow,
        r#"select ea.athlete_id, u.display_name
           from event_audience ea
           join users u on u.id = ea.athlete_id
           where ea.event_id = $1
           order by u.display_name asc"#,
        event_id
    )?;
    Ok(rows)
}

/// Walidacja wybranych: każdy musi być zawodnikiem tego trenera
/// (superadmin: dowolny), bez duplikatów, maks. 100.
pub(super) async fn validate_audience(
    state: &AppState,
    actor: &Actor,
    ids: &[Uuid],
) -> Result<Vec<Uuid>, AppError> {
    if ids.len() > 100 {
        return Err(AppError::validation(
            "Wybrać można maksymalnie 100 zawodników".into(),
        ));
    }
    let mut unique: Vec<Uuid> = Vec::new();
    for id in ids {
        if !unique.contains(id) {
            access::require_athlete(state, actor, *id).await?;
            unique.push(*id);
        }
    }
    Ok(unique)
}

/// Ustaw listę wybranych (pełna wymiana). Zwraca nowo dodanych —
/// do powiadomienia, gdy wydarzenie jest opublikowane.
pub(super) async fn sync_audience(
    state: &AppState,
    event_id: Uuid,
    ids: &[Uuid],
) -> Result<Vec<Uuid>, AppError> {
    let before: Vec<Uuid> = load_audience(state, event_id)
        .await?
        .into_iter()
        .map(|row| row.athlete_id)
        .collect();
    dbq!(
        execute,
        pool & state.pool,
        "delete from event_audience where event_id = $1",
        event_id
    )?;
    for id in ids {
        dbq!(
            execute,
            pool & state.pool,
            "insert into event_audience (event_id, athlete_id) values ($1, $2)",
            event_id,
            id
        )?;
    }
    Ok(ids
        .iter()
        .filter(|id| !before.contains(id))
        .copied()
        .collect())
}

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
pub(super) struct ExternalRow {
    pub(super) id: Uuid,
    pub(super) event_id: Uuid,
    pub(super) display_name: String,
    pub(super) group_label: String,
    pub(super) weight_category: Option<String>,
    pub(super) note: String,
    pub(super) created_at: DateTime<Utc>,
    pub(super) updated_at: DateTime<Utc>,
}

pub(super) async fn load_external_participants(
    state: &AppState,
    event_id: Uuid,
) -> Result<Vec<ExternalRow>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ExternalRow,
        r#"select id, event_id, display_name, group_label, weight_category,
                  note, created_at, updated_at
           from event_external_participants
           where event_id = $1
           order by display_name asc"#,
        event_id
    )?;
    Ok(rows)
}

#[derive(Deserialize)]
pub(super) struct ExternalBody {
    pub(super) display_name: Option<String>,
    pub(super) group_label: Option<String>,
    pub(super) weight_category: Option<String>,
    pub(super) note: Option<String>,
}

fn external_fields(
    body: &ExternalBody,
    existing: Option<&ExternalRow>,
) -> Result<(String, String, Option<String>, String), AppError> {
    let name = validate::trimmed(
        body.display_name
            .as_deref()
            .unwrap_or_else(|| existing.map(|row| row.display_name.as_str()).unwrap_or("")),
        1,
        160,
        "Imię i nazwisko",
    )?;
    let group_label = validate::trimmed(
        body.group_label
            .as_deref()
            .unwrap_or_else(|| existing.map(|row| row.group_label.as_str()).unwrap_or("")),
        0,
        200,
        "Grupa / trener",
    )?;
    let category = match body.weight_category.as_deref().map(str::trim) {
        None => existing.and_then(|row| row.weight_category.clone()),
        Some("") => None,
        Some(raw) => Some(validate::trimmed(raw, 1, 40, "Kategoria wagowa")?),
    };
    let note = validate::trimmed(
        body.note
            .as_deref()
            .unwrap_or_else(|| existing.map(|row| row.note.as_str()).unwrap_or("")),
        0,
        1000,
        "Notatka",
    )?;
    Ok((name, group_label, category, note))
}

async fn require_manage(state: &AppState, actor: &Actor, id: Uuid) -> Result<EventRow, AppError> {
    let event = require_event(state, actor, id).await?;
    if !staff_can_manage(actor, &event) {
        return Err(AppError::Forbidden);
    }
    Ok(event)
}

/// POST /events/{id}/external-participants — dopisz osobę bez konta
/// do listy jadących (tylko personel).
pub(super) async fn add_external_participant(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ExternalBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_manage(&state, &actor, id).await?;
    let (name, group_label, category, note) = external_fields(&body, None)?;
    let participant_id = Uuid::new_v4();
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into event_external_participants
               (id, event_id, display_name, group_label, weight_category, note, created_by)
           values ($1, $2, $3, $4, $5, $6, $7)"#,
        participant_id,
        id,
        &name,
        &group_label,
        &category,
        &note,
        actor.id
    )?;
    access::audit(
        &state,
        actor.id,
        "create",
        "event_external_participant",
        Some(id),
        json!({"participant_id": participant_id, "name": name}),
    )
    .await?;
    Ok(Json(json!({
        "external_participants": load_external_participants(&state, id).await?,
    })))
}

/// PATCH /events/{id}/external-participants/{participant_id}
pub(super) async fn update_external_participant(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, participant_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<ExternalBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_manage(&state, &actor, id).await?;
    let existing = load_external_participants(&state, id)
        .await?
        .into_iter()
        .find(|row| row.id == participant_id)
        .ok_or(AppError::NotFound)?;
    let (name, group_label, category, note) = external_fields(&body, Some(&existing))?;
    dbq!(
        execute,
        pool & state.pool,
        r#"update event_external_participants
           set display_name = $3, group_label = $4, weight_category = $5,
               note = $6, updated_at = now()
           where event_id = $1 and id = $2"#,
        id,
        participant_id,
        &name,
        &group_label,
        &category,
        &note
    )?;
    access::audit(
        &state,
        actor.id,
        "update",
        "event_external_participant",
        Some(id),
        json!({"participant_id": participant_id}),
    )
    .await?;
    Ok(Json(json!({
        "external_participants": load_external_participants(&state, id).await?,
    })))
}

/// DELETE /events/{id}/external-participants/{participant_id}
pub(super) async fn remove_external_participant(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, participant_id)): Path<(Uuid, Uuid)>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_manage(&state, &actor, id).await?;
    dbq!(
        execute,
        pool & state.pool,
        "delete from event_external_participants where event_id = $1 and id = $2",
        id,
        participant_id
    )?;
    access::audit(
        &state,
        actor.id,
        "delete",
        "event_external_participant",
        Some(id),
        json!({"participant_id": participant_id}),
    )
    .await?;
    Ok(Json(json!({
        "external_participants": load_external_participants(&state, id).await?,
    })))
}
