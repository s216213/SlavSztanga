use super::*;

pub(super) async fn own_plan(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<PlanRow, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        PlanRow,
        r#"select id, coach_id, name, kind, notes, archived_at, updated_at from plans where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.can_manage_coach(row.coach_id) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

#[derive(Deserialize)]
pub(super) struct PlanQuery {
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
}

pub(super) async fn list_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<PlanQuery>,
) -> Result<Json<Vec<PlanListItem>>, AppError> {
    require_staff(&actor)?;
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            Option<chrono::DateTime<chrono::Utc>>,
            i64,
            chrono::DateTime<chrono::Utc>,
        ),
        r#"select p.id, p.name, p.kind, p.notes, p.archived_at,
                  (select count(*) from plan_items i where i.plan_id = p.id), p.updated_at
           from plans p
           where ($1::bool or p.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))
             and (($3::bool and p.archived_at is null) or ($4::bool and p.archived_at is not null))
             and not exists (select 1 from plan_assignments pa where pa.plan_id = p.id and pa.source = 'athlete')
           order by p.updated_at desc"#,
        actor.is_superadmin(),
        actor.id,
        filter.show_active,
        filter.show_archived
    )?;
    Ok(Json(
        rows.into_iter()
            .map(
                |(id, name, kind, notes, archived_at, item_count, updated_at)| PlanListItem {
                    id,
                    name,
                    kind,
                    notes,
                    archived: archived_at.is_some(),
                    item_count,
                    updated_at,
                },
            )
            .collect(),
    ))
}

pub(super) async fn create_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewPlan>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa planu")?;
    let kind = plan_kind(body.kind.as_deref().unwrap_or("day"))?;
    let notes = notes(body.notes.as_deref().unwrap_or(""))?;
    // Kolejka offline: ten sam client_id = ten sam plan, bez duplikatu.
    if let Some(client_id) = body.client_id {
        if let Some(existing) = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from plans where coach_id = $1 and client_id = $2",
            actor.id,
            client_id
        )? {
            return load_plan(&state, existing).await.map(Json);
        }
    }
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into plans (coach_id, name, kind, notes, client_id) values ($1, $2, $3, $4, $5) returning id"#,
        actor.id,
        &name,
        &kind,
        notes,
        body.client_id
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "plan",
        Some(id),
        serde_json::json!({"name": name, "kind": kind}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, id).await.map(Json)
}

pub(super) async fn get_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    load_plan(&state, id).await.map(Json)
}

pub(super) async fn patch_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchPlan>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    check_base_version(&plan, body.base_updated_at.as_deref())?;
    let name = match body.name {
        Some(value) => Some(validate::trimmed(&value, 2, 120, "Nazwa planu")?),
        None => None,
    };
    let notes = match body.notes {
        Some(value) => Some(notes(&value)?),
        None => None,
    };
    let kind = match body.kind {
        Some(value) => Some(plan_kind(&value)?),
        None => None,
    };
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update plans set
             name = coalesce($2, name),
             notes = coalesce($3, notes),
             kind = coalesce($4, kind),
             updated_at = now()
           where id = $1"#,
        id,
        name,
        notes,
        kind
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "plan",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, id).await.map(Json)
}

pub(super) async fn archive_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plans set archived_at = now(), updated_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "archive",
        "plan",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn restore_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_plan(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plans set archived_at = null, updated_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "restore",
        "plan",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn replace_items(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ItemsBody>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    check_base_version(&plan, body.base_updated_at.as_deref())?;
    if body.items.len() > 40 {
        return Err(AppError::validation("Plan może mieć do 40 ćwiczeń".into()));
    }
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "delete from plan_items where plan_id = $1", id)?;
    for (index, item) in body.items.iter().enumerate() {
        validate_item(item)?;
        let exists: Option<Uuid> = dbq!(scalar_opt, tx tx, "select id from exercises where id = $1 and archived_at is null", item.exercise_id)?;
        if exists.is_none() {
            return Err(AppError::validation(
                "Ćwiczenie nie istnieje albo jest w archiwum".into(),
            ));
        }
        let basis = resolve_basis(&mut tx, item).await?;
        let loads = encode_loads(item)?;
        let load_types = encode_load_types(item)?;
        let set_reps = encode_set_reps(item)?;
        let tempo = notes(item.tempo.as_deref().unwrap_or(""))?;
        if tempo.chars().count() > 20 {
            return Err(AppError::validation("Tempo może mieć do 20 znaków".into()));
        }
        let section = match item.section.as_deref() {
            None | Some("main") => "main",
            Some("warmup") => "warmup",
            _ => {
                return Err(AppError::validation(
                    "Sekcja ćwiczenia to rozgrzewka albo trening główny".into(),
                ));
            }
        };
        let complex = item.complex_key.clone().unwrap_or_default();
        if complex.chars().count() > 20 {
            return Err(AppError::validation(
                "Oznaczenie kompleksu może mieć do 20 znaków".into(),
            ));
        }
        dbq!(execute, tx tx, r#"insert into plan_items
               (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis,
                rest_seconds, notes, percent_exercise_id, tempo, complex_key, set_loads, set_load_types, set_reps, section)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, $17)"#, id, item.exercise_id, i32::try_from(index).unwrap_or(0), item.sets, item.reps, &item.load_type, crate::rules::round2(item.load_value), basis.as_deref(), item.rest_seconds.unwrap_or(0), notes(item.notes.as_deref().unwrap_or(""))?, item.percent_exercise_id, tempo, complex, loads, load_types, set_reps, section)?;
    }
    dbq!(execute, tx tx, "update plans set updated_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update_items",
        "plan",
        Some(id),
        serde_json::json!({"items": body.items.len()}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, id).await.map(Json)
}

pub(super) async fn copy_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CopyBody>,
) -> Result<Json<PlanDto>, AppError> {
    require_staff(&actor)?;
    let source = own_plan(&state, &actor, id).await?;
    let name = match body.name {
        Some(value) => validate::trimmed(&value, 2, 120, "Nazwa planu")?,
        None => format!("{} (kopia)", source.name),
    };
    let mut tx = state.pool.begin().await?;
    let new_id = duplicate_plan_tx(&mut tx, &source, actor.id, &name, "day").await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "copy",
        "plan",
        Some(new_id),
        serde_json::json!({"source_id": id, "name": name}),
    )
    .await?;
    tx.commit().await?;
    load_plan(&state, new_id).await.map(Json)
}

pub(super) async fn assign_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<AssignBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let plan = own_plan(&state, &actor, id).await?;
    if plan.archived_at.is_some() {
        return Err(AppError::validation(
            "Plan jest w archiwum — przywróć go przed przypisaniem".into(),
        ));
    }
    let date = validate::date(&body.date)?;
    let meta = sessions::validate(&body.fields)?;
    // Zawodników rozwiązujemy przed zapisem: błąd nie zostawia kopii planu
    // ani części przypisań.
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, body.group_id).await?;
    // Kolejka offline: przypisanie z tym client_id już doszło — nie
    // dublujemy przypisań ani powiadomień (ważne przy planie-szablonie,
    // który przy każdym przypisaniu tworzy kopię dnia).
    if let Some(client_id) = body.client_id {
        let done: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from plan_assignments where client_id = $1 limit 1",
            client_id
        )?;
        if done.is_some() {
            return Ok(Json(
                serde_json::json!({"assigned": 0, "plan_id": plan.id, "duplicate": true}),
            ));
        }
    }
    let mut tx = state.pool.begin().await?;
    let plan_id = if plan.kind == "template" {
        duplicate_plan_tx(&mut tx, &plan, actor.id, &plan.name, "day").await?
    } else {
        plan.id
    };
    let mut created: Vec<(Uuid, Uuid)> = Vec::new();
    for athlete_id in athletes {
        let exists: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
            r#"select id from plan_assignments
               where plan_id = $1 and athlete_id = $2 and assigned_date = $3
                 and archived_at is null and session_type = $4
                 and coalesce(starts_at_time, '') = coalesce($5, '')"#,
            plan_id,
            athlete_id,
            date,
            &meta.session_type,
            &meta.starts_at_time
        )?;
        if exists.is_some() {
            continue;
        }
        let assignment_id: Uuid = dbq!(
            scalar_one,
            tx tx,
            r#"insert into plan_assignments
               (plan_id, athlete_id, assigned_date, group_id, location_type, location_name,
                session_type, starts_at_time, source, created_by, client_id)
               values ($1, $2, $3, $4, $5, $6, $7, $8, 'coach', $9, $10) returning id"#,
            plan_id,
            athlete_id,
            date,
            body.group_id,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time,
            actor.id,
            body.client_id
        )?;
        created.push((athlete_id, assignment_id));
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "assign",
        "plan",
        Some(plan_id),
        serde_json::json!({
            "date": date, "assigned": created.len(),
            "location_type": meta.location_type, "session_type": meta.session_type,
        }),
    )
    .await?;
    tx.commit().await?;
    for (athlete_id, assignment_id) in &created {
        if let Err(err) = notify::notify_user(
            &state,
            *athlete_id,
            "plan",
            "Nowy plan",
            &format!(
                "{} · {} · {}",
                plan.name,
                meta.label(),
                date.format("%Y-%m-%d")
            ),
            Some(notify::EntityRef::plan_assignment(*assignment_id, date)),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie o planie nie wyszło");
        }
    }
    Ok(Json(
        serde_json::json!({"assigned": created.len(), "plan_id": plan_id}),
    ))
}
