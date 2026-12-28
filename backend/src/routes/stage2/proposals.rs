use super::*;

/// Akceptacja stosuje ciężar wyłącznie w przypisaniach zawodnika na
/// najbliższe 7 dni zawierających ćwiczenie: plan jest klonowany, więc
/// wspólny szablon i plany innych zawodników zostają bez zmian.
pub(super) async fn accept_proposal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let proposal = load_proposal(&state, id).await?;
    require_proposal_coach(&actor, &proposal)?;
    if proposal.status != "pending" {
        return Err(AppError::validation(
            "Ta propozycja została już rozstrzygnięta".into(),
        ));
    }
    let today = rules::warsaw_now().date_naive();
    let until = today + chrono::Duration::days(7);
    let assignments = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, NaiveDate, String),
        r#"select distinct pa.id, pa.plan_id, pa.assigned_date, p.name
           from plan_assignments pa
           join plans p on p.id = pa.plan_id and p.archived_at is null
           join plan_items pi on pi.plan_id = pa.plan_id and pi.exercise_id = $4
           where pa.athlete_id = $1 and pa.archived_at is null
             and pa.assigned_date > $2 and pa.assigned_date <= $3
           order by pa.assigned_date"#,
        proposal.athlete_id,
        today,
        until,
        proposal.exercise_id
    )?;
    let mut tx = state.pool.begin().await?;
    // Atomowe przejęcie decyzji przed klonowaniem planów: równoległa
    // akceptacja/odrzucenie przegrywa i nie stosuje ciężaru drugi raz.
    let claimed = dbq!(
        execute,
        tx tx,
        r#"update progression_proposals set status = 'accepted',
               decided_by = $2, decided_at = now(), updated_at = now()
           where id = $1 and status = 'pending'"#,
        id,
        actor.id
    )?;
    if claimed.rows_affected() == 0 {
        return Err(AppError::validation(
            "Ta propozycja została już rozstrzygnięta".into(),
        ));
    }
    let mut applied = 0_i32;
    if proposal.direction != "hold" {
        for (assignment_id, plan_id, _date, plan_name) in &assignments {
            let new_plan_id = Uuid::new_v4();
            dbq!(
                execute,
                tx tx,
                r#"insert into plans (id, coach_id, name, kind, notes)
                   select $1, coach_id, $3, 'day', notes from plans where id = $2"#,
                new_plan_id,
                plan_id,
                format!("{plan_name} · progresja")
            )?;
            dbq!(
                execute,
                tx tx,
                r#"insert into plan_items
                       (plan_id, exercise_id, sort_order, sets, reps, load_type,
                        load_value, percent_basis, notes,
                        percent_exercise_id, tempo, complex_key, set_loads, set_load_types, set_reps, section)
                   select $2, exercise_id, sort_order, sets, reps,
                          load_type, load_value, percent_basis, notes,
                          percent_exercise_id, tempo, complex_key, set_loads, set_load_types, set_reps, section
                   from plan_items where plan_id = $1"#,
                plan_id,
                new_plan_id
            )?;
            dbq!(
                execute,
                tx tx,
                r#"update plan_items set load_type = 'kg', load_value = $3,
                       percent_basis = null, percent_exercise_id = null, set_loads = '', set_load_types = '', set_reps = ''
                   where plan_id = $1 and exercise_id = $2"#,
                new_plan_id,
                proposal.exercise_id,
                proposal.proposed_kg
            )?;
            dbq!(
                execute,
                tx tx,
                "update plan_assignments set plan_id = $2 where id = $1",
                assignment_id,
                new_plan_id
            )?;
            applied += 1;
        }
    }
    dbq!(
        execute,
        tx tx,
        "update progression_proposals set applied_assignments = $2 where id = $1",
        id,
        applied
    )?;
    access::audit_tx(
        &mut tx,
        actor.id,
        "accept",
        "progression_proposal",
        Some(id),
        json!({
            "athlete_id": proposal.athlete_id,
            "exercise_id": proposal.exercise_id,
            "proposed_kg": proposal.proposed_kg,
            "applied_assignments": applied,
        }),
    )
    .await?;
    tx.commit().await?;
    if proposal.athlete_id != actor.id {
        notify::deliver(
            &state,
            proposal.athlete_id,
            "progression",
            "Progresja na następny tydzień",
            &format!(
                "{}: {} kg → {} kg. {}",
                proposal.exercise_name,
                fmt_kg(proposal.current_kg),
                fmt_kg(proposal.proposed_kg),
                if applied > 0 {
                    format!(
                        "Trener zastosował zmianę w {applied} przypisaniach na najbliższe 7 dni."
                    )
                } else if proposal.direction == "hold" {
                    "Trener potwierdził utrzymanie ciężaru.".to_string()
                } else {
                    "Trener zaakceptował ciężar — wejdzie do kolejnych planów.".to_string()
                }
            ),
            Some(EntityRef::athlete(proposal.athlete_id)),
        )
        .await?;
    }
    Ok(Json(json!({
        "proposal": load_proposal(&state, id).await?,
        "applied_assignments": applied,
    })))
}

pub(super) async fn reject_proposal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let proposal = load_proposal(&state, id).await?;
    require_proposal_coach(&actor, &proposal)?;
    if proposal.status != "pending" {
        return Err(AppError::validation(
            "Ta propozycja została już rozstrzygnięta".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    let claimed = dbq!(
        execute,
        tx tx,
        r#"update progression_proposals set status = 'rejected',
               decided_by = $2, decided_at = now(), updated_at = now()
           where id = $1 and status = 'pending'"#,
        id,
        actor.id
    )?;
    if claimed.rows_affected() == 0 {
        return Err(AppError::validation(
            "Ta propozycja została już rozstrzygnięta".into(),
        ));
    }
    access::audit_tx(
        &mut tx,
        actor.id,
        "reject",
        "progression_proposal",
        Some(id),
        json!({"athlete_id": proposal.athlete_id, "exercise_id": proposal.exercise_id}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"proposal": load_proposal(&state, id).await?})))
}

pub(super) fn fmt_kg(value: f64) -> String {
    if value.fract() == 0.0 {
        format!("{value:.0}")
    } else {
        format!("{value:.1}").replace('.', ",")
    }
}
