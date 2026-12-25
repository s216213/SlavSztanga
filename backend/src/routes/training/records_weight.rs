use super::*;

pub(super) async fn list_records(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let prs = current_prs(&state, athlete_id).await?;
    let body: Option<f64> = latest_body(&state, athlete_id).await?;
    let total = prs
        .get("snatch")
        .copied()
        .zip(prs.get("clean_and_jerk").copied())
        .map(|(a, b)| rules::round2(a + b));
    let sinclair = match (total, body, athlete.sex.as_deref().and_then(Sex::parse)) {
        (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
        _ => None,
    };
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let history = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            f64,
            NaiveDate,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, lift, weight_kg, achieved_on, archived_at from personal_records
           where athlete_id = $1
             and (($2::bool and archived_at is null) or ($3::bool and archived_at is not null))
           order by achieved_on desc, created_at desc
           limit 200"#,
        athlete_id,
        filter.show_active,
        filter.show_archived
    )?;
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "current": {
            "snatch": prs.get("snatch"),
            "clean_and_jerk": prs.get("clean_and_jerk"),
            "total": total,
            "back_squat": prs.get("back_squat"),
            "front_squat": prs.get("front_squat"),
            "deadlift": prs.get("deadlift"),
            "clean": prs.get("clean"),
            "jerk": prs.get("jerk"),
            "power_snatch": prs.get("power_snatch"),
            "body_weight_kg": body,
            "sinclair": sinclair,
            "sex": athlete.sex,
        },
        "history": history.into_iter().map(|(id, lift, weight_kg, achieved_on, archived_at)| json!({
            "id": id, "lift": lift, "weight_kg": weight_kg, "achieved_on": achieved_on,
            "archived": archived_at.is_some()
        })).collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
pub(super) struct ManualBody {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) lift: String,
    pub(super) weight_kg: f64,
    pub(super) achieved_on: String,
}

pub(super) async fn manual_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ManualBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let lift = validate::lift_name(&body.lift)?;
    if lift == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = validate::kg(body.weight_kg, "Rekord")?;
    if weight <= 0.0 {
        return Err(AppError::validation(
            "Rekord musi być większy od zera".into(),
        ));
    }
    let date = validate::date(&body.achieved_on)?;
    let mut tx = state.pool.begin().await?;
    let is_pr = records::insert_history(&mut tx, athlete_id, &lift, weight, date).await?;
    let club_check = is_pr && matches!(lift.as_str(), "snatch" | "clean_and_jerk");
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "personal_record",
        Some(athlete_id),
        json!({"lift": lift, "weight_kg": weight, "achieved_on": date, "is_pr": is_pr}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(&state, athlete_id)
        .await
        .unwrap_or_default();
    if club_check {
        club_record_check_logged(&state, athlete_id).await;
    }
    Ok(Json(json!({"is_pr": is_pr, "achievements": achievements})))
}

#[derive(Deserialize)]
pub(super) struct ConfirmBody {
    pub(super) log_set_id: Uuid,
}

pub(super) async fn confirm_record(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ConfirmBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        ConfirmRow,
        r#"select s.id, s.weight_kg, s.reps, s.skipped, l.athlete_id, l.session_date, e.record_lift
           from log_sets s
           join workout_logs l on l.id = s.log_id
           join exercises e on e.id = s.exercise_id
           where s.id = $1"#,
        body.log_set_id
    )?
    .ok_or(AppError::NotFound)?;
    require_athlete(&state, &actor, row.athlete_id).await?;
    if row.skipped || row.reps < 1 {
        return Err(AppError::validation(
            "Pominięta seria nie jest rekordem".into(),
        ));
    }
    let Some(lift) = row.record_lift else {
        return Err(AppError::validation(
            "To ćwiczenie nie aktualizuje rekordu".into(),
        ));
    };
    let mut tx = state.pool.begin().await?;
    let saved = records::promote_if_heavier(
        &mut tx,
        row.athlete_id,
        &lift,
        row.weight_kg,
        row.session_date,
        Some(row.id),
    )
    .await?;
    if !saved {
        return Err(AppError::validation("To nie jest nowy rekord".into()));
    }
    let club_check = matches!(lift.as_str(), "snatch" | "clean_and_jerk");
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "confirm",
        "personal_record",
        Some(row.athlete_id),
        json!({"lift": lift, "weight_kg": row.weight_kg, "log_set_id": row.id}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(&state, row.athlete_id)
        .await
        .unwrap_or_default();
    if club_check {
        club_record_check_logged(&state, row.athlete_id).await;
    }
    Ok(Json(
        json!({"lift": lift, "weight_kg": row.weight_kg, "achievements": achievements}),
    ))
}

#[derive(sqlx::FromRow)]
pub(super) struct ConfirmRow {
    pub(super) id: Uuid,
    pub(super) weight_kg: f64,
    pub(super) reps: i32,
    pub(super) skipped: bool,
    pub(super) athlete_id: Uuid,
    pub(super) session_date: NaiveDate,
    pub(super) record_lift: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct WeightBody {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) weight_kg: f64,
    pub(super) recorded_on: String,
}

pub(super) async fn list_weight(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, f64),
        r#"select recorded_on, weight_kg from body_weight_entries
           where athlete_id = $1 order by recorded_on"#,
        athlete_id
    )?;
    let target: Option<Option<f64>> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select target_weight_kg from athletes where user_id = $1",
        athlete_id
    )?;
    Ok(Json(json!({
        "entries": rows.into_iter().map(|(recorded_on, weight_kg)| json!({
            "recorded_on": recorded_on, "weight_kg": weight_kg
        })).collect::<Vec<_>>(),
        "target_weight_kg": target.flatten()
    })))
}

#[derive(Deserialize)]
pub(super) struct WeightTargetBody {
    pub(super) athlete_id: Option<Uuid>,
    /// null czyści cel masy.
    pub(super) target_weight_kg: Option<f64>,
}

pub(super) async fn set_weight_target(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<WeightTargetBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let target = match body.target_weight_kg {
        Some(kg) => Some(validate::body_kg(kg)?),
        None => None,
    };
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update athletes set target_weight_kg = $2, updated_at = now() where user_id = $1",
        athlete_id,
        target
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "body_weight_target",
        Some(athlete_id),
        json!({ "target_weight_kg": target }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({ "ok": true, "target_weight_kg": target })))
}

pub(super) async fn add_weight(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<WeightBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let weight = validate::body_kg(body.weight_kg)?;
    let date = validate::date(&body.recorded_on)?;
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"insert into body_weight_entries (athlete_id, weight_kg, recorded_on)
           values ($1, $2, $3)
           on conflict (athlete_id, recorded_on) do update set weight_kg = excluded.weight_kg"#,
        athlete_id,
        weight,
        date
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "upsert",
        "body_weight",
        Some(athlete_id),
        json!({"weight_kg": weight, "recorded_on": date}),
    )
    .await?;
    // Jeden wpis masy: wpis w dniu checkpointu (14/7/1 dzień przed
    // zawodami, na które zawodnik jest zgłoszony) zalicza też
    // ważenie przed zawodami i aktualizuje masę w zgłoszeniu.
    let weigh_events = dbq!(
        fetch_all,
        tx tx,
        (Uuid, chrono::DateTime<chrono::Utc>),
        r#"select e.id, e.starts_at
           from events e
           join event_entries ee on ee.event_id = e.id
           where ee.athlete_id = $1
             and ee.status in ('invited', 'confirmed', 'registered')
             and e.archived_at is null and e.status = 'published'
             and e.kind = 'competition'"#,
        athlete_id
    )?;
    let mut weigh_ins = 0_i64;
    for (event_id, starts_at) in weigh_events {
        let event_date = starts_at
            .with_timezone(&chrono_tz::Europe::Warsaw)
            .date_naive();
        let checkpoint = match (event_date - date).num_days() {
            14 => "14d",
            7 => "7d",
            1 => "1d",
            _ => continue,
        };
        dbq!(
            execute,
            tx tx,
            r#"insert into weigh_ins (athlete_id, event_id, checkpoint, bodyweight_kg, created_by)
               values ($1, $2, $3, $4, $5)
               on conflict (athlete_id, event_id, checkpoint)
               where checkpoint <> 'manual'
               do update set bodyweight_kg = excluded.bodyweight_kg,
                             created_by = excluded.created_by,
                             updated_at = now()"#,
            athlete_id,
            event_id,
            checkpoint,
            weight,
            actor.id
        )?;
        dbq!(
            execute,
            tx tx,
            "update event_entries set body_weight_kg = $3, updated_at = now() where event_id = $1 and athlete_id = $2",
            event_id,
            athlete_id,
            weight
        )?;
        weigh_ins += 1;
    }
    tx.commit().await?;
    let achievements = notify::evaluate(&state, athlete_id)
        .await
        .unwrap_or_default();
    Ok(Json(
        json!({"ok": true, "achievements": achievements, "weigh_ins": weigh_ins}),
    ))
}

#[derive(Deserialize)]
pub(super) struct WeightQuery {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) recorded_on: String,
}

pub(super) async fn delete_weight(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<WeightQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let date = validate::date(&query.recorded_on)?;
    let mut tx = state.pool.begin().await?;
    let result = dbq!(
        execute,
        tx tx,
        "delete from body_weight_entries where athlete_id = $1 and recorded_on = $2",
        athlete_id,
        date
    )?;
    if result.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "body_weight",
        Some(athlete_id),
        json!({"recorded_on": date}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}
