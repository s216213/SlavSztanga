use super::*;

/// Generowanie przypisań programu z szablonu tygodnia: dla każdego tygodnia
/// kopie planów z progresją tygodnia. Anty-duplikat: tydzień programu już
/// wygenerowany dla zawodnika jest pomijany (raport w odpowiedzi).
pub(super) async fn generate_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<GenerateBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name, weeks, start_date, _status, _visibility, athlete_id, group_id, saved_template) =
        own_program(&state, &actor, id).await?;
    let template_id = body
        .template_id
        .or(saved_template)
        .ok_or_else(|| AppError::validation("Wskaż szablon tygodnia bazowego programu".into()))?;
    let template_owner: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select coach_id from week_templates where id = $1",
        template_id
    )?;
    match template_owner {
        Some(owner) if actor.can_manage_coach(owner) => {}
        _ => return Err(AppError::NotFound),
    }
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, Option<String>),
        r#"select weekday, plan_id, location_type, location_name, session_type, starts_at_time
           from week_template_days where template_id = $1 order by weekday, sort_order"#,
        template_id
    )?;
    if days.is_empty() {
        return Err(AppError::validation("Szablon nie ma żadnego dnia".into()));
    }
    // Plany bazowe muszą należeć do trenera i nie być w archiwum.
    let mut base_plans: Vec<(i32, Uuid, String, sessions::SessionMeta)> = Vec::new();
    for (weekday, plan_id, location_type, location_name, session_type, starts_at_time) in days {
        let plan = dbq!(
            fetch_optional,
            pool & state.pool,
            (Uuid, String, Option<chrono::DateTime<chrono::Utc>>),
            "select coach_id, name, archived_at from plans where id = $1",
            plan_id
        )?
        .ok_or(AppError::NotFound)?;
        if !actor.can_manage_coach(plan.0) {
            return Err(AppError::NotFound);
        }
        if plan.2.is_some() {
            return Err(AppError::validation(format!(
                "Plan „{}” z szablonu jest w archiwum",
                plan.1
            )));
        }
        base_plans.push((
            weekday,
            plan_id,
            plan.1,
            sessions::SessionMeta {
                location_type,
                location_name,
                session_type,
                starts_at_time,
            },
        ));
    }
    // Zawodnicy programu: jeden albo członkowie grupy.
    let mut athletes: Vec<Uuid> = Vec::new();
    if let Some(athlete_id) = athlete_id {
        athletes.push(athlete_id);
    }
    if let Some(group_id) = group_id {
        let members: Vec<Uuid> = dbq!(
            scalar_all,
            pool & state.pool,
            r#"select a.user_id from athletes a
               join users u on u.id = a.user_id
               where (a.group_id = $1
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $1))
                 and u.blocked = false and u.archived_at is null
                 and (u.hidden = false or a.user_id = $2 or $3::bool)"#,
            group_id,
            actor.id,
            actor.is_superadmin()
        )?;
        athletes.extend(members);
    }
    athletes.sort();
    athletes.dedup();
    if athletes.is_empty() {
        return Err(AppError::validation(
            "Program nie ma zawodników (pusta grupa?)".into(),
        ));
    }
    let week_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Option<Uuid>, f64, f64, i32, i32, Option<f64>, bool),
        r#"select week_no, block_id, percent_delta, kg_delta, sets_delta,
                  reps_delta, deload_factor, is_test
           from program_weeks where program_id = $1 order by week_no"#,
        id
    )?;
    let publish = body.publish.unwrap_or(false);
    let mut tx = state.pool.begin().await?;
    let mut created = 0_i64;
    let mut skipped_weeks = 0_i64;
    let mut notified: Vec<Uuid> = Vec::new();
    for athlete_id in &athletes {
        for (
            week_no,
            block_id,
            percent_delta,
            kg_delta,
            sets_delta,
            reps_delta,
            deload_factor,
            is_test,
        ) in &week_rows
        {
            if *week_no > weeks {
                continue;
            }
            let existing: Option<Uuid> = dbq!(
                scalar_opt,
                tx tx,
                r#"select id from plan_assignments
                   where program_id = $1 and athlete_id = $2 and program_week_no = $3
                     and archived_at is null limit 1"#,
                id,
                athlete_id,
                week_no
            )?;
            if existing.is_some() {
                skipped_weeks += 1;
                continue;
            }
            let progression = WeekProgression {
                percent_delta: *percent_delta,
                kg_delta: *kg_delta,
                sets_delta: *sets_delta,
                reps_delta: *reps_delta,
                deload_factor: *deload_factor,
                is_test: *is_test,
            };
            let week_start = start_date + Duration::days(i64::from(week_no - 1) * 7);
            for (weekday, base_plan_id, base_name, meta) in &base_plans {
                let date = week_start + Duration::days(i64::from(weekday - 1));
                let suffix = if *is_test {
                    " · sprawdzian".to_string()
                } else {
                    format!(" · tydzień {week_no}")
                };
                let plan_id: Uuid = dbq!(
                    scalar_one,
                    tx tx,
                    r#"insert into plans (coach_id, name, kind, notes)
                       select coach_id, $2, 'day', notes from plans where id = $1
                       returning id"#,
                    base_plan_id,
                    &format!("{base_name}{suffix} · {}", date.format("%Y-%m-%d"))
                )?;
                // Kopie pozycji z progresją tygodnia (serie/powt./obciążenie).
                let items = dbq!(
                    fetch_all,
                    tx tx,
                    (
                        Uuid,
                        i32,
                        i32,
                        i32,
                        String,
                        f64,
                        Option<String>,
                        String,
                        Option<Uuid>,
                        String,
                        String,
                        String,
                        String,
                        String,
                        String
                    ),
                    r#"select exercise_id, sort_order, sets, reps, load_type, load_value,
                              percent_basis, notes, percent_exercise_id,
                              tempo, complex_key, set_loads, set_load_types, set_reps, section
                       from plan_items where plan_id = $1 order by sort_order"#,
                    base_plan_id
                )?;
                for (
                    exercise_id,
                    sort_order,
                    sets,
                    reps,
                    load_type,
                    load_value,
                    percent_basis,
                    item_notes,
                    percent_exercise_id,
                    tempo,
                    complex_key,
                    set_loads,
                    set_load_types,
                    set_reps,
                    section,
                ) in items
                {
                    dbq!(
                        execute,
                        tx tx,
                        r#"insert into plan_items
                           (plan_id, exercise_id, sort_order, sets, reps, load_type,
                            load_value, percent_basis, notes,
                            percent_exercise_id, tempo, complex_key, set_loads, set_load_types, set_reps, section)
                           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16)"#,
                        plan_id,
                        exercise_id,
                        sort_order,
                        progression.apply_sets(sets),
                        progression.apply_reps(reps),
                        &load_type,
                        progression.apply_load(&load_type, load_value),
                        &percent_basis,
                        &item_notes,
                        percent_exercise_id,
                        &tempo,
                        &complex_key,
                        &set_loads,
                        &set_load_types,
                        &set_reps,
                        &section
                    )?;
                }
                dbq!(
                    execute,
                    tx tx,
                    r#"insert into plan_assignments
                       (plan_id, athlete_id, assigned_date, group_id, location_type,
                        location_name, session_type, starts_at_time, source, created_by,
                        program_id, program_block_id, program_week_no)
                       values ($1, $2, $3, $4, $5, $6, $7, $8, 'program', $9, $10, $11, $12)"#,
                    plan_id,
                    athlete_id,
                    date,
                    group_id,
                    &meta.location_type,
                    &meta.location_name,
                    &meta.session_type,
                    &meta.starts_at_time,
                    actor.id,
                    id,
                    block_id,
                    week_no
                )?;
                created += 1;
            }
            if !notified.contains(athlete_id) {
                notified.push(*athlete_id);
            }
        }
    }
    if publish {
        dbq!(
            execute,
            tx tx,
            "update programs set status = 'published', template_id = $2, updated_at = now() where id = $1",
            id,
            template_id
        )?;
        dbq!(
            execute,
            tx tx,
            "update program_blocks set status = 'published' where program_id = $1 and status = 'draft'",
            id
        )?;
    } else {
        dbq!(
            execute,
            tx tx,
            "update programs set template_id = $2, updated_at = now() where id = $1",
            id,
            template_id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "generate",
        "program",
        Some(id),
        json!({"created": created, "skipped_weeks": skipped_weeks, "publish": publish}),
    )
    .await?;
    tx.commit().await?;
    if publish {
        for athlete_id in &notified {
            if *athlete_id == actor.id {
                continue;
            }
            if let Err(err) = notify::notify_user(
                &state,
                *athlete_id,
                "program",
                "Nowy program treningowy",
                &format!(
                    "{name} · {weeks} tygodni od {}",
                    start_date.format("%Y-%m-%d")
                ),
                Some(notify::EntityRef::schedule(start_date)),
            )
            .await
            {
                tracing::warn!(error = %err, "powiadomienie o programie nie wyszło");
            }
        }
    }
    Ok(Json(json!({
        "created": created,
        "skipped_weeks": skipped_weeks,
        "athletes": athletes.len(),
        "published": publish,
    })))
}

#[derive(Deserialize)]
pub(super) struct PublishBody {
    /// Blok do opublikowania; brak = cały program (wszystkie bloki).
    #[serde(default)]
    pub(super) block_id: Option<Uuid>,
}

/// Publikacja etapami: jeden blok albo cały program. Zawodnicy dostają
/// jedno powiadomienie zbiorcze o publikacji.
pub(super) async fn publish_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PublishBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name, weeks, start_date, _, _, athlete_id, group_id, _) =
        own_program(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    let published_blocks = if let Some(block_id) = body.block_id {
        let updated = dbq!(
            execute,
            tx tx,
            r#"update program_blocks set status = 'published'
               where id = $1 and program_id = $2 and status = 'draft'"#,
            block_id,
            id
        )?
        .rows_affected();
        if updated == 0 {
            return Err(AppError::validation(
                "Blok nie istnieje albo jest już opublikowany/anulowany".into(),
            ));
        }
        updated
    } else {
        dbq!(
            execute,
            tx tx,
            "update program_blocks set status = 'published' where program_id = $1 and status = 'draft'",
            id
        )?
        .rows_affected()
    };
    dbq!(
        execute,
        tx tx,
        "update programs set status = 'published', updated_at = now() where id = $1",
        id
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "publish",
        "program",
        Some(id),
        json!({"block_id": body.block_id, "published_blocks": published_blocks}),
    )
    .await?;
    tx.commit().await?;
    // Powiadomienie zbiorcze do zawodników programu.
    let mut athletes: Vec<Uuid> = Vec::new();
    if let Some(athlete_id) = athlete_id {
        athletes.push(athlete_id);
    }
    if let Some(group_id) = group_id {
        let members: Vec<Uuid> = dbq!(
            scalar_all,
            pool & state.pool,
            r#"select a.user_id from athletes a
               join users u on u.id = a.user_id
               where (a.group_id = $1
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $1))
                 and u.blocked = false and u.archived_at is null
                 and (u.hidden = false or a.user_id = $2 or $3::bool)"#,
            group_id,
            actor.id,
            actor.is_superadmin()
        )?;
        athletes.extend(members);
    }
    athletes.sort();
    athletes.dedup();
    for athlete_id in athletes {
        if athlete_id == actor.id {
            continue;
        }
        let _ = notify::notify_user(
            &state,
            athlete_id,
            "program",
            "Program treningowy opublikowany",
            &format!(
                "{name} · {weeks} tygodni od {}",
                start_date.format("%Y-%m-%d")
            ),
            Some(notify::EntityRef::schedule(start_date)),
        )
        .await;
    }
    Ok(Json(
        json!({"ok": true, "published_blocks": published_blocks}),
    ))
}
