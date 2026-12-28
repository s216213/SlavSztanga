use super::*;

pub(super) async fn load_program(
    state: &AppState,
    id: Uuid,
) -> Result<serde_json::Value, AppError> {
    let head = dbq!(
        fetch_optional,
        pool & state.pool,
        (
            Uuid,
            Option<Uuid>,
            Option<Uuid>,
            String,
            i32,
            NaiveDate,
            String,
            String,
            Option<Uuid>,
            String
        ),
        r#"select coach_id, athlete_id, group_id, name, weeks, start_date,
                  status, visibility, template_id, notes
           from programs where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let (
        coach_id,
        athlete_id,
        group_id,
        name,
        weeks,
        start_date,
        status,
        visibility,
        template_id,
        notes,
    ) = head;
    let athlete_name: Option<String> = match athlete_id {
        Some(athlete_id) => dbq!(
            scalar_opt,
            pool & state.pool,
            "select display_name from users where id = $1",
            athlete_id
        )?,
        None => None,
    };
    let target: Option<(Uuid, String, chrono::DateTime<chrono::Utc>)> = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String, chrono::DateTime<chrono::Utc>),
        r#"select e.id, e.name, e.starts_at from programs p
           join events e on e.id = p.target_event_id where p.id = $1"#,
        id
    )?;
    let blocks = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, i32, i32, String, String),
        r#"select id, kind, name, start_week, end_week, goal, status
           from program_blocks where program_id = $1 order by sort_order"#,
        id
    )?;
    let week_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            i32,
            Option<Uuid>,
            String,
            f64,
            f64,
            i32,
            i32,
            Option<f64>,
            bool
        ),
        r#"select week_no, block_id, goal, percent_delta, kg_delta,
                  sets_delta, reps_delta, deload_factor, is_test
           from program_weeks where program_id = $1 order by week_no"#,
        id
    )?;
    // Podgląd obciążenia: suma serii×powt. planów przypisań per tydzień.
    let load = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, i64, i64),
        r#"select pa.program_week_no, count(distinct pa.id),
                  coalesce(sum(pi.sets * pi.reps), 0)
           from plan_assignments pa
           left join plan_items pi on pi.plan_id = pa.plan_id
           where pa.program_id = $1 and pa.archived_at is null
             and pa.program_week_no is not null
           group by pa.program_week_no"#,
        id
    )?;
    Ok(json!({
        "id": id,
        "coach_id": coach_id,
        "athlete_id": athlete_id,
        "athlete_name": athlete_name,
        "group_id": group_id,
        "name": name,
        "weeks": weeks,
        "start_date": start_date,
        "end_date": start_date + Duration::days(i64::from(weeks) * 7 - 1),
        "status": status,
        "visibility": visibility,
        "template_id": template_id,
        "target_event_id": target.as_ref().map(|row| row.0),
        "target_event_name": target.as_ref().map(|row| row.1.clone()),
        "target_event_date": target.as_ref().map(|row| row.2.date_naive()),
        "notes": notes,
        "blocks": blocks.into_iter().map(|(block_id, kind, block_name, start_week, end_week, goal, block_status)| json!({
            "id": block_id,
            "kind": kind,
            "kind_label": programs::block_label(&kind),
            "name": block_name,
            "start_week": start_week,
            "end_week": end_week,
            "goal": goal,
            "status": block_status,
            "start_date": start_date + Duration::days(i64::from(start_week - 1) * 7),
            "end_date": start_date + Duration::days(i64::from(end_week) * 7 - 1),
        })).collect::<Vec<_>>(),
        "week_rows": week_rows.into_iter().map(|(week_no, block_id, goal, percent_delta, kg_delta, sets_delta, reps_delta, deload_factor, is_test)| {
            let (sessions, volume) = load.iter()
                .find(|(no, _, _)| *no == week_no)
                .map(|(_, sessions, volume)| (*sessions, *volume))
                .unwrap_or((0, 0));
            json!({
                "week_no": week_no,
                "block_id": block_id,
                "goal": goal,
                "percent_delta": percent_delta,
                "kg_delta": kg_delta,
                "sets_delta": sets_delta,
                "reps_delta": reps_delta,
                "deload_factor": deload_factor,
                "is_test": is_test,
                "week_start": start_date + Duration::days(i64::from(week_no - 1) * 7),
                "planned_sessions": sessions,
                "planned_volume_reps": volume,
            })
        }).collect::<Vec<_>>(),
    }))
}

pub(super) async fn list_programs(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let ids: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select id from programs
           where ($1::bool or coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = coach_id)) and status != 'archived'
           order by start_date desc limit 100"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut out = Vec::new();
    for id in ids {
        out.push(load_program(&state, id).await?);
    }
    Ok(Json(json!({"programs": out})))
}

pub(super) async fn get_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    load_program(&state, id).await.map(Json)
}

pub(super) async fn patch_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchProgramBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let program = own_program(&state, &actor, id).await?;
    if let Some(visibility) = &body.visibility {
        if visibility != "14_days" && visibility != "block" {
            return Err(AppError::validation(
                "Widoczność programu: 14_days albo block".into(),
            ));
        }
    }
    if let Some(status) = &body.status {
        if !matches!(status.as_str(), "draft" | "published" | "archived") {
            return Err(AppError::validation(
                "Status programu: draft, published albo archived".into(),
            ));
        }
    }
    let name = match &body.name {
        Some(value) => Some(validate::trimmed(value, 2, 120, "Nazwa programu")?),
        None => None,
    };
    let notes = match &body.notes {
        Some(Some(value)) => Some(validate::notes(value)?),
        Some(None) => Some(String::new()),
        None => None,
    };
    if let Some(Some(event_id)) = body.target_event_id {
        let row: Option<(Uuid, String)> = dbq!(
            fetch_optional,
            pool & state.pool,
            (Uuid, String),
            "select coach_id, kind from events where id = $1 and archived_at is null",
            event_id
        )?;
        match row {
            Some((owner, kind)) if actor.can_manage_coach(owner) && kind == "competition" => {}
            Some(_) => {
                return Err(AppError::validation(
                    "Zawody docelowe muszą być wydarzeniem typu zawody".into(),
                ));
            }
            None => return Err(AppError::NotFound),
        }
    }
    if let Some(week_rows) = &body.week_rows {
        for week in week_rows {
            if week.week_no < 1 || week.week_no > program.2 {
                return Err(AppError::validation(
                    "Tydzień programu poza zakresem programu".into(),
                ));
            }
            WeekProgression {
                percent_delta: week.percent_delta.unwrap_or(0.0),
                kg_delta: week.kg_delta.unwrap_or(0.0),
                sets_delta: week.sets_delta.unwrap_or(0),
                reps_delta: week.reps_delta.unwrap_or(0),
                deload_factor: week.deload_factor,
                is_test: week.is_test.unwrap_or(false),
            }
            .validate()?;
        }
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update programs set
             name = coalesce($2, name),
             visibility = coalesce($3, visibility),
             notes = coalesce($4, notes),
             status = coalesce($5, status),
             updated_at = now()
           where id = $1"#,
        id,
        &name,
        &body.visibility,
        &notes,
        &body.status
    )?;
    if let Some(target_event_id) = body.target_event_id {
        dbq!(
            execute,
            tx tx,
            "update programs set target_event_id = $2, updated_at = now() where id = $1",
            id,
            target_event_id
        )?;
    }
    if let Some(week_rows) = &body.week_rows {
        for week in week_rows {
            let updated = dbq!(
                execute,
                tx tx,
                r#"update program_weeks
                   set goal = coalesce($3, goal), percent_delta = $4, kg_delta = $5,
                       sets_delta = $6, reps_delta = $7, deload_factor = $8,
                       is_test = $9
                   where program_id = $1 and week_no = $2"#,
                id,
                week.week_no,
                &week.goal,
                week.percent_delta.unwrap_or(0.0),
                week.kg_delta.unwrap_or(0.0),
                week.sets_delta.unwrap_or(0),
                week.reps_delta.unwrap_or(0),
                week.deload_factor,
                week.is_test.unwrap_or(false)
            )?;
            if updated.rows_affected() == 0 {
                return Err(AppError::validation(
                    "Tydzień programu poza zakresem programu".into(),
                ));
            }
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "program",
        Some(id),
        json!({"visibility": body.visibility, "status": body.status}),
    )
    .await?;
    tx.commit().await?;
    load_program(&state, id).await.map(Json)
}

pub(super) async fn archive_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    // Szkic usuwamy na stałe (z wygenerowanymi sesjami), opublikowany
    // program tylko archiwizujemy, żeby historia została.
    let status: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select status from programs where id = $1",
        id
    )?;
    let mut tx = state.pool.begin().await?;
    if status.as_deref() == Some("draft") {
        dbq!(
            execute,
            tx tx,
            "delete from plan_assignments where program_id = $1",
            id
        )?;
        dbq!(execute, tx tx, "delete from programs where id = $1", id)?;
        crate::access::audit_tx(
            &mut tx,
            actor.id,
            "delete_draft",
            "program",
            Some(id),
            json!({}),
        )
        .await?;
        tx.commit().await?;
        return Ok(Json(json!({"ok": true, "deleted": true})));
    }
    dbq!(
        execute,
        tx tx,
        "update programs set status = 'archived', updated_at = now() where id = $1",
        id
    )?;
    crate::access::audit_tx(&mut tx, actor.id, "archive", "program", Some(id), json!({})).await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "deleted": false})))
}

#[derive(Deserialize)]
pub(super) struct GenerateBody {
    /// Szablon tygodnia bazowego; brak = szablon zapisany w programie.
    #[serde(default)]
    pub(super) template_id: Option<Uuid>,
    /// Publikacja od razu po wygenerowaniu (program + wszystkie bloki).
    #[serde(default)]
    pub(super) publish: Option<bool>,
}
