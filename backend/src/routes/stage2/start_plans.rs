use super::*;

// ---------------------------------------------------------------------------
// Plan startu na zawodach
// ---------------------------------------------------------------------------

#[derive(sqlx::FromRow)]
pub(super) struct EventHead {
    pub(super) coach_id: Uuid,
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) status: String,
}

pub(super) async fn load_event_head(state: &AppState, id: Uuid) -> Result<EventHead, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        EventHead,
        "select coach_id, name, kind, status from events where id = $1 and archived_at is null",
        id
    )?
    .ok_or(AppError::NotFound)
}

pub(super) fn can_manage(actor: &Actor, event: &EventHead) -> bool {
    actor.preview_as.is_none() && actor.is_staff() && (actor.can_manage_coach(event.coach_id))
}

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
pub(super) struct StepRow {
    pub(super) lift: String,
    pub(super) kind: String,
    pub(super) sort_order: i32,
    pub(super) weight_kg: f64,
    pub(super) reps: i32,
    pub(super) minutes_before: Option<i32>,
    pub(super) note: String,
}

#[derive(sqlx::FromRow)]
pub(super) struct EntryHead {
    pub(super) athlete_id: Uuid,
    pub(super) display_name: String,
    pub(super) status: String,
    pub(super) declared_snatch_kg: Option<f64>,
    pub(super) declared_clean_and_jerk_kg: Option<f64>,
    pub(super) sex: Option<String>,
}

pub(super) async fn record_and_form(
    state: &AppState,
    athlete_id: Uuid,
    lift: &str,
) -> Result<(Option<f64>, Option<f64>), AppError> {
    let record: Option<f64> = dbq!(
        scalar_null,
        pool & state.pool,
        r#"select max(weight_kg) from personal_records
           where athlete_id = $1 and lift = $2 and archived_at is null"#,
        athlete_id,
        lift
    )?;
    let since = rules::warsaw_now().date_naive() - chrono::Duration::days(60);
    let form: Option<f64> = dbq!(
        scalar_null,
        pool & state.pool,
        r#"select max(s.weight_kg) from log_sets s
           join workout_logs l on l.id = s.log_id
           join exercises e on e.id = s.exercise_id
           where l.athlete_id = $1 and e.record_lift = $2
             and s.success and not s.skipped and s.reps >= 1
             and l.session_date >= $3"#,
        athlete_id,
        lift,
        since
    )?;
    Ok((record, form))
}

pub(super) async fn start_plan_json(
    state: &AppState,
    event_id: Uuid,
    entry: &EntryHead,
) -> Result<serde_json::Value, AppError> {
    let saved: Option<(f64, f64, String, DateTime<Utc>)> = dbq!(
        fetch_optional,
        pool & state.pool,
        (f64, f64, String, DateTime<Utc>),
        r#"select bar_kg, collar_kg, notes, updated_at from event_start_plans
           where event_id = $1 and athlete_id = $2"#,
        event_id,
        entry.athlete_id
    )?;
    let (bar_kg, collar_kg, notes, updated_at) = match saved {
        Some((bar, collar, notes, updated)) => (bar, collar, notes, Some(updated)),
        None => (
            if entry.sex.as_deref() == Some("female") {
                15.0
            } else {
                20.0
            },
            2.5,
            String::new(),
            None,
        ),
    };
    let steps = dbq!(
        fetch_all,
        pool & state.pool,
        StepRow,
        r#"select lift, kind, sort_order, weight_kg, reps, minutes_before, note
           from event_start_steps
           where event_id = $1 and athlete_id = $2
           order by lift, kind desc, sort_order"#,
        event_id,
        entry.athlete_id
    )?;
    let mut suggestions = Vec::new();
    for lift in ["snatch", "clean_and_jerk"] {
        let (record, form) = record_and_form(state, entry.athlete_id, lift).await?;
        suggestions.push(stage2::attempt_suggestion(lift, record, form, bar_kg));
    }
    let steps_json: Vec<serde_json::Value> = steps
        .iter()
        .map(|step| serde_json::to_value(step).unwrap_or_else(|_| json!({})))
        .collect();
    Ok(json!({
        "athlete_id": entry.athlete_id,
        "display_name": entry.display_name,
        "entry_status": entry.status,
        "declared_snatch_kg": entry.declared_snatch_kg,
        "declared_clean_and_jerk_kg": entry.declared_clean_and_jerk_kg,
        "bar_kg": bar_kg,
        "collar_kg": collar_kg,
        "notes": notes,
        "saved": updated_at.is_some(),
        "updated_at": updated_at,
        "steps": steps_json,
        "suggestions": suggestions,
    }))
}

pub(super) async fn start_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = load_event_head(&state, id).await?;
    let manage = can_manage(&actor, &event);
    let me = actor.effective_id();
    let entries = dbq!(
        fetch_all,
        pool & state.pool,
        EntryHead,
        r#"select ee.athlete_id, u.display_name, ee.status,
                  ee.declared_snatch_kg, ee.declared_clean_and_jerk_kg, u.sex
           from event_entries ee join users u on u.id = ee.athlete_id
           where ee.event_id = $1 order by u.display_name"#,
        id
    )?;
    if !manage && !entries.iter().any(|entry| entry.athlete_id == me) {
        // Zawodnik bez zgłoszenia nie widzi planów startu innych.
        return Err(AppError::NotFound);
    }
    let mut plans = Vec::new();
    for entry in &entries {
        if manage || entry.athlete_id == me {
            plans.push(start_plan_json(&state, id, entry).await?);
        }
    }
    Ok(Json(json!({
        "event_id": id,
        "event_name": event.name,
        "kind": event.kind,
        "event_status": event.status,
        "can_manage": manage,
        "plans": plans,
    })))
}
