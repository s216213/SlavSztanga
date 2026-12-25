use super::*;

pub(super) async fn list_templates(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<serde_json::Value>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select id, name from week_templates
           where ($1::bool or coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = coach_id))
           order by name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut out = Vec::new();
    for (id, name) in rows {
        let days = template_days(&state, id).await?;
        out.push(serde_json::json!({"id": id, "name": name, "days": days}));
    }
    Ok(Json(out))
}

pub(super) async fn create_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewTemplate>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa szablonu")?;
    validate_template_days(&body.days)?;
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into week_templates (coach_id, name) values ($1, $2) returning id",
        actor.id,
        &name
    )?;
    save_template_days_tx(&mut tx, &actor, id, &body.days).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "week_template",
        Some(id),
        serde_json::json!({"name": name, "days": body.days.len()}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"id": id})))
}

pub(super) async fn patch_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<NewTemplate>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa szablonu")?;
    validate_template_days(&body.days)?;
    // Nazwa i dni w jednej transakcji: błąd nie niszczy poprzedniego szablonu.
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update week_templates set name = $2 where id = $1",
        id,
        &name
    )?;
    save_template_days_tx(&mut tx, &actor, id, &body.days).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "week_template",
        Some(id),
        serde_json::json!({"name": name, "days": body.days.len()}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn delete_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    require_template(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "delete from week_templates where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "week_template",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn copy_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CopyBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_coach_id, name) = require_template(&state, &actor, id).await?;
    let copy_name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 80, "Nazwa szablonu")?,
        None => format!("{name} (kopia)"),
    };
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, Option<String>),
        r#"select weekday, plan_id, location_type, location_name, session_type, starts_at_time
           from week_template_days where template_id = $1 order by weekday, sort_order"#,
        id
    )?;
    let mut sources = Vec::new();
    for (weekday, plan_id, location_type, location_name, session_type, starts_at_time) in days {
        sources.push((
            weekday,
            own_plan(&state, &actor, plan_id).await?,
            location_type,
            location_name,
            session_type,
            starts_at_time,
        ));
    }
    let mut tx = state.pool.begin().await?;
    let new_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into week_templates (coach_id, name) values ($1, $2) returning id",
        actor.id,
        &copy_name
    )?;
    for (index, (weekday, source, location_type, location_name, session_type, starts_at_time)) in
        sources.iter().enumerate()
    {
        let copied =
            duplicate_plan_tx(&mut tx, source, actor.id, &source.name, &source.kind).await?;
        dbq!(
            execute,
            tx tx,
            r#"insert into week_template_days
               (template_id, weekday, plan_id, location_type, location_name,
                session_type, starts_at_time, sort_order)
               values ($1, $2, $3, $4, $5, $6, $7, $8)"#,
            new_id,
            weekday,
            copied,
            location_type,
            location_name,
            session_type,
            starts_at_time,
            i32::try_from(index).unwrap_or(0)
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "copy",
        "week_template",
        Some(new_id),
        serde_json::json!({"source_id": id, "name": copy_name}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"id": new_id})))
}

pub(super) fn template_weeks(weeks: Option<i32>) -> Result<i32, AppError> {
    let weeks = weeks.unwrap_or(1);
    if !(1..=16).contains(&weeks) {
        return Err(AppError::validation(
            "Szablon można przypisać na 1–16 tygodni".into(),
        ));
    }
    Ok(weeks)
}

pub(super) fn template_week_start(raw: &str) -> Result<NaiveDate, AppError> {
    let start = validate::date(raw)?;
    if start.weekday() != Weekday::Mon {
        return Err(AppError::validation(
            "Tydzień musi zaczynać się w poniedziałek".into(),
        ));
    }
    Ok(start)
}

/// Podgląd dat zastosowania szablonu na N tygodni (bez zapisu): trener widzi
/// dokładne daty sesji przed przypisaniem.
pub(super) async fn preview_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<WeekPreview>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name) = require_template(&state, &actor, id).await?;
    let start = template_week_start(&body.week_start)?;
    let weeks = template_weeks(body.weeks)?;
    let days = template_days(&state, id).await?;
    if days.is_empty() {
        return Err(AppError::validation("Szablon nie ma żadnego dnia".into()));
    }
    let mut sessions_out = Vec::new();
    for week in 0..weeks {
        let week_start = start + Duration::days(i64::from(week) * 7);
        for day in &days {
            let weekday = day["weekday"].as_i64().unwrap_or(1);
            let date = week_start + Duration::days(weekday - 1);
            sessions_out.push(serde_json::json!({
                "week": week + 1,
                "week_start": week_start,
                "date": date,
                "weekday": weekday,
                "plan_id": day["plan_id"],
                "plan_name": day["plan_name"],
                "location_type": day["location_type"],
                "location_label": day["location_label"],
                "location_name": day["location_name"],
                "session_type": day["session_type"],
                "starts_at_time": day["starts_at_time"],
            }));
        }
    }
    Ok(Json(serde_json::json!({
        "template_id": id,
        "template_name": name,
        "week_start": start,
        "weeks": weeks,
        "sessions_per_week": days.len(),
        "total_sessions": sessions_out.len(),
        "sessions": sessions_out,
    })))
}

/// Przypisanie szablonu tygodnia na 1–16 tygodni. Anty-duplikat: ten sam
/// szablon + zawodnik + poniedziałek tygodnia jest stosowany tylko raz
/// (week_template_applications); pominięte tygodnie raportujemy w odpowiedzi.
/// Zawodnik dostaje JEDNO powiadomienie zbiorcze, nie per sesja.
pub(super) async fn assign_template(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<WeekAssign>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, template_name) = require_template(&state, &actor, id).await?;
    let start = template_week_start(&body.week_start)?;
    let weeks = template_weeks(body.weeks)?;
    let days = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, Option<String>),
        r#"select weekday, plan_id, location_type, location_name, session_type, starts_at_time
           from week_template_days where template_id = $1 order by weekday, sort_order"#,
        id
    )?;
    if days.is_empty() {
        return Err(AppError::validation("Szablon nie ma żadnego dnia".into()));
    }
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, body.group_id).await?;
    let mut plans = Vec::new();
    for (weekday, plan_id, location_type, location_name, session_type, starts_at_time) in days {
        let plan = own_plan(&state, &actor, plan_id).await?;
        if plan.archived_at.is_some() {
            return Err(AppError::validation(format!(
                "Plan „{}” z szablonu jest w archiwum",
                plan.name
            )));
        }
        plans.push((
            weekday,
            plan,
            sessions::SessionMeta {
                location_type,
                location_name,
                session_type,
                starts_at_time,
            },
        ));
    }
    let mut tx = state.pool.begin().await?;
    let mut created_per_athlete: Vec<(Uuid, usize, NaiveDate)> = Vec::new();
    let mut skipped_weeks = 0_i64;
    let mut assigned = 0_i64;
    for athlete_id in &athletes {
        let mut athlete_created = 0_usize;
        let mut first_date: Option<NaiveDate> = None;
        for week in 0..weeks {
            let week_start = start + Duration::days(i64::from(week) * 7);
            let already: Option<Uuid> = dbq!(
                scalar_opt,
                tx tx,
                r#"select id from week_template_applications
                   where template_id = $1 and athlete_id = $2 and week_start = $3"#,
                id,
                athlete_id,
                week_start
            )?;
            if already.is_some() {
                skipped_weeks += 1;
                continue;
            }
            dbq!(
                execute,
                tx tx,
                r#"insert into week_template_applications
                   (template_id, athlete_id, week_start, weeks, created_by)
                   values ($1, $2, $3, $4, $5)"#,
                id,
                athlete_id,
                week_start,
                weeks,
                actor.id
            )?;
            for (weekday, plan, meta) in &plans {
                let date = week_start + Duration::days(i64::from(weekday - 1));
                let snapshot = duplicate_plan_tx(
                    &mut tx,
                    plan,
                    actor.id,
                    &format!("{} · {}", plan.name, date.format("%Y-%m-%d")),
                    "day",
                )
                .await?;
                dbq!(
                    execute,
                    tx tx,
                    r#"insert into plan_assignments
                       (plan_id, athlete_id, assigned_date, group_id, location_type,
                        location_name, session_type, starts_at_time, source, created_by)
                       values ($1, $2, $3, $4, $5, $6, $7, $8, 'template', $9)"#,
                    snapshot,
                    athlete_id,
                    date,
                    body.group_id,
                    &meta.location_type,
                    &meta.location_name,
                    &meta.session_type,
                    &meta.starts_at_time,
                    actor.id
                )?;
                athlete_created += 1;
                assigned += 1;
                first_date = Some(first_date.map_or(date, |current| current.min(date)));
            }
        }
        if athlete_created > 0 {
            created_per_athlete.push((*athlete_id, athlete_created, first_date.unwrap_or(start)));
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "assign",
        "week_template",
        Some(id),
        serde_json::json!({
            "week_start": start, "weeks": weeks,
            "assigned": assigned, "skipped_weeks": skipped_weeks,
        }),
    )
    .await?;
    tx.commit().await?;
    for (athlete_id, count, first_date) in &created_per_athlete {
        let weeks_label = if weeks == 1 {
            "1 tydzień".to_string()
        } else {
            format!("{weeks} tygodni")
        };
        if let Err(err) = notify::notify_user(
            &state,
            *athlete_id,
            "plan",
            "Nowy plan treningowy",
            &format!(
                "{template_name} · {count} sesji · {weeks_label} od {}",
                start.format("%Y-%m-%d")
            ),
            Some(notify::EntityRef::schedule(*first_date)),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie zbiorcze o szablonie nie wyszło");
        }
    }
    Ok(Json(serde_json::json!({
        "assigned": assigned,
        "weeks": weeks,
        "skipped_weeks": skipped_weeks,
        "athletes": created_per_athlete.len(),
    })))
}
