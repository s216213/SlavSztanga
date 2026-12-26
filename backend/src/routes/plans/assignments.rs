use super::*;

#[derive(Deserialize)]
pub(super) struct AssignmentQuery {
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
    pub(super) athlete_id: Option<Uuid>,
    pub(super) plan_id: Option<Uuid>,
}

#[derive(Deserialize)]
pub(super) struct PatchAssignment {
    pub(super) date: String,
    #[serde(flatten, default)]
    pub(super) fields: SessionFields,
}

#[derive(Deserialize)]
pub(super) struct CopyWeekBody {
    pub(super) from: String,
    /// Poniedziałek tygodnia docelowego; brak = następny tydzień (jak dotychczas).
    #[serde(default)]
    pub(super) to: Option<String>,
    pub(super) athlete_ids: Vec<Uuid>,
}

pub(super) async fn list_assignments(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AssignmentQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            Uuid,
            String,
            NaiveDate,
            Option<chrono::DateTime<chrono::Utc>>,
            String,
            String,
            String,
            Option<String>,
            String,
            String
        ),
        r#"select pa.id, pa.plan_id, p.name, pa.athlete_id, u.display_name, pa.assigned_date, pa.archived_at,
                  pa.location_type, pa.location_name, pa.session_type, pa.starts_at_time,
                  pa.source, pa.confirmation_status
           from plan_assignments pa
           join plans p on p.id = pa.plan_id
           join users u on u.id = pa.athlete_id
           where ($1::bool or p.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))
             and (($3::bool and pa.archived_at is null) or ($4::bool and pa.archived_at is not null))
             and ($5::uuid is null or pa.athlete_id = $5)
             and ($6::uuid is null or pa.plan_id = $6)
             and pa.source <> 'athlete'
           order by pa.assigned_date desc
           limit 400"#,
        actor.is_superadmin(),
        actor.id,
        filter.show_active,
        filter.show_archived,
        query.athlete_id,
        query.plan_id
    )?;
    Ok(Json(serde_json::json!({
        "assignments": rows.into_iter().map(|(id, plan_id, plan_name, athlete_id, display_name, date, archived_at, location_type, location_name, session_type, starts_at_time, source, confirmation_status)| {
            serde_json::json!({
                "id": id,
                "plan_id": plan_id,
                "plan_name": plan_name,
                "athlete_id": athlete_id,
                "display_name": display_name,
                "date": date,
                "archived": archived_at.is_some(),
                "location_type": location_type,
                "location_label": sessions::location_label(&location_type),
                "location_name": location_name,
                "session_type": session_type,
                "session_type_label": sessions::session_type_label(&session_type),
                "starts_at_time": starts_at_time,
                "source": source,
                "confirmation_status": confirmation_status,
            })
        }).collect::<Vec<_>>()
    })))
}

pub(super) async fn own_assignment(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<(), AppError> {
    let coach: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select p.coach_id from plan_assignments pa
           join plans p on p.id = pa.plan_id
           where pa.id = $1"#,
        id
    )?;
    let Some(coach) = coach else {
        return Err(AppError::NotFound);
    };
    if actor.can_manage_coach(coach) {
        Ok(())
    } else {
        Err(AppError::NotFound)
    }
}

pub(super) async fn patch_assignment(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchAssignment>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_assignment(&state, &actor, id).await?;
    let date = validate::date(&body.date)?;
    let has_fields = body.fields.location_type.is_some()
        || body.fields.session_type.is_some()
        || body.fields.starts_at_time.is_some()
        || body.fields.location_name.is_some();
    let meta = sessions::validate(&body.fields)?;
    let mut tx = state.pool.begin().await?;
    if has_fields {
        dbq!(
            execute,
            tx tx,
            r#"update plan_assignments
               set assigned_date = $2, location_type = $3, location_name = $4,
                   session_type = $5, starts_at_time = $6
               where id = $1"#,
            id,
            date,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time
        )?;
    } else {
        dbq!(
            execute,
            tx tx,
            "update plan_assignments set assigned_date = $2 where id = $1",
            id,
            date
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "plan_assignment",
        Some(id),
        serde_json::json!({"date": date}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn archive_assignment(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_assignment(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plan_assignments set archived_at = now() where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "archive",
        "plan_assignment",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn restore_assignment(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_assignment(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update plan_assignments set archived_at = null where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "restore",
        "plan_assignment",
        Some(id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"ok": true})))
}

pub(super) async fn copy_week(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<CopyWeekBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    // Daty normalizujemy do poniedziałku tygodnia (aplikacja trenera
    // wysyła dzień z pickera, web — poniedziałek).
    let monday =
        |date: NaiveDate| date - Duration::days(i64::from(date.weekday().num_days_from_monday()));
    let start = monday(validate::date(&body.from)?);
    let target = match &body.to {
        Some(raw) => monday(validate::date(raw)?),
        None => start + Duration::days(7),
    };
    if target == start {
        return Err(AppError::validation(
            "Tydzień docelowy musi być inny niż źródłowy".into(),
        ));
    }
    let offset = target - start;
    let end = start + Duration::days(6);
    let athletes = resolve_athletes(&state, &actor, &body.athlete_ids, None).await?;
    let mut tx = state.pool.begin().await?;
    let mut copied = 0_i64;
    let mut skipped = 0_i64;
    for athlete_id in &athletes {
        let rows = dbq!(
            fetch_all,
            tx tx,
            (Uuid, NaiveDate, Option<Uuid>, String, String, String, Option<String>),
            r#"select pa.plan_id, pa.assigned_date, pa.group_id,
                      pa.location_type, pa.location_name, pa.session_type, pa.starts_at_time
               from plan_assignments pa
               join plans p on p.id = pa.plan_id and p.archived_at is null
               where pa.athlete_id = $1 and pa.archived_at is null
                 and pa.assigned_date between $2 and $3
                 and ($4::bool or p.coach_id = $5 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $5 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))"#,
            athlete_id,
            start,
            end,
            actor.is_superadmin(),
            actor.id
        )?;
        for (plan_id, date, group_id, location_type, location_name, session_type, starts_at_time) in
            rows
        {
            let next = date + offset;
            let exists: Option<Uuid> = dbq!(
                scalar_opt,
                tx tx,
                r#"select id from plan_assignments
                   where plan_id = $1 and athlete_id = $2 and assigned_date = $3 and archived_at is null"#,
                plan_id,
                athlete_id,
                next
            )?;
            if exists.is_some() {
                // Konflikt: ten plan jest już przypisany temu zawodnikowi
                // w tygodniu docelowym — pomijamy i raportujemy licznik.
                skipped += 1;
                continue;
            }
            dbq!(
                execute,
                tx tx,
                r#"insert into plan_assignments
                   (plan_id, athlete_id, assigned_date, group_id, location_type,
                    location_name, session_type, starts_at_time, source, created_by)
                   values ($1, $2, $3, $4, $5, $6, $7, $8, 'coach', $9)"#,
                plan_id,
                athlete_id,
                next,
                group_id,
                &location_type,
                &location_name,
                &session_type,
                &starts_at_time,
                actor.id
            )?;
            copied += 1;
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "copy_week",
        "plan_assignment",
        None,
        serde_json::json!({
            "from": start, "to": target, "athletes": athletes.len(),
            "copied": copied, "skipped": skipped
        }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(
        serde_json::json!({"copied": copied, "skipped": skipped, "from": start, "to": target}),
    ))
}

pub(super) fn plan_kind(value: &str) -> Result<String, AppError> {
    if matches!(value, "day" | "template") {
        Ok(value.to_string())
    } else {
        Err(AppError::validation(
            "Rodzaj planu: day albo template".into(),
        ))
    }
}

pub(super) fn validate_item(item: &ItemIn) -> Result<(), AppError> {
    validate::positive_int(item.sets, 1, 50, "Serie")?;
    validate::positive_int(item.reps, 1, 100, "Powtórzenia")?;
    let rest = item.rest_seconds.unwrap_or(0);
    if !(0..=3600).contains(&rest) {
        return Err(AppError::validation(
            "Przerwa: liczba całkowita od 0 do 3600 sekund".into(),
        ));
    }
    if item.load_type != "kg" && item.load_type != "percent" {
        return Err(AppError::validation("Obciążenie: kg albo percent".into()));
    }
    if item.load_type == "percent" {
        let same = item
            .percent_exercise_id
            .is_none_or(|source| source == item.exercise_id);
        validate::percent_load(item.load_value, same)?;
    } else {
        let kg = validate::kg(item.load_value, "Obciążenie")?;
        if kg <= 0.0 {
            return Err(AppError::validation(
                "Obciążenie w kg musi być większe od zera".into(),
            ));
        }
    }
    if let Some(basis) = &item.percent_basis {
        validate::record_lift(basis)?;
    }
    if let Some(reps) = &item.set_reps {
        if reps.len() > 50 || reps.iter().any(|value| !(1..=100).contains(value)) {
            return Err(AppError::validation(
                "Powtórzenia serii: 1–100 dla każdej serii".into(),
            ));
        }
    }
    if let Some(loads) = &item.set_loads {
        if loads.len() > 50 {
            return Err(AppError::validation(
                "Za dużo obciążeń poszczególnych serii".into(),
            ));
        }
        if let Some(types) = &item.set_load_types {
            if types.len() != loads.len() || types.iter().any(|t| t != "kg" && t != "percent") {
                return Err(AppError::validation(
                    "Typy obciążeń serii: kg albo percent dla każdej serii".into(),
                ));
            }
        }
        for (index, load) in loads.iter().enumerate() {
            let load_type = item
                .set_load_types
                .as_ref()
                .and_then(|types| types.get(index))
                .map(String::as_str)
                .unwrap_or(&item.load_type);
            if load_type == "percent" {
                let same = item
                    .percent_exercise_id
                    .is_none_or(|source| source == item.exercise_id);
                validate::percent_load(*load, same)?;
            } else {
                let kg = validate::kg(*load, "Obciążenie serii")?;
                if kg <= 0.0 {
                    return Err(AppError::validation(
                        "Obciążenie serii musi być większe od zera".into(),
                    ));
                }
            }
        }
    }
    Ok(())
}

pub(super) fn encode_loads(item: &ItemIn) -> Result<String, AppError> {
    match &item.set_loads {
        Some(loads) if !loads.is_empty() => serde_json::to_string(loads)
            .map_err(|_| AppError::validation("Niepoprawne obciążenia serii".into())),
        _ => Ok(String::new()),
    }
}

pub(super) fn decode_loads(raw: &str) -> Vec<f64> {
    if raw.trim().is_empty() {
        return Vec::new();
    }
    serde_json::from_str(raw).unwrap_or_default()
}

pub(super) fn encode_load_types(item: &ItemIn) -> Result<String, AppError> {
    match &item.set_load_types {
        Some(types) if !types.is_empty() => serde_json::to_string(types)
            .map_err(|_| AppError::validation("Niepoprawne typy obciążeń serii".into())),
        _ => Ok(String::new()),
    }
}

pub(super) fn encode_set_reps(item: &ItemIn) -> Result<String, AppError> {
    match &item.set_reps {
        Some(reps) if !reps.is_empty() => serde_json::to_string(reps)
            .map_err(|_| AppError::validation("Niepoprawne powtórzenia serii".into())),
        _ => Ok(String::new()),
    }
}

pub(super) fn decode_set_reps(raw: &str) -> Vec<i32> {
    serde_json::from_str(raw).unwrap_or_default()
}

pub(super) fn decode_load_types(raw: &str, fallback: &str, count: usize) -> Vec<String> {
    let parsed: Vec<String> = serde_json::from_str(raw).unwrap_or_default();
    if parsed.len() == count && parsed.iter().all(|t| t == "kg" || t == "percent") {
        parsed
    } else {
        vec![fallback.to_string(); count]
    }
}

pub(super) async fn resolve_basis(
    tx: &mut crate::pg::Tx<'_>,
    item: &ItemIn,
) -> Result<Option<String>, AppError> {
    if let Some(source) = item.percent_exercise_id {
        let row: Option<(Uuid, Option<String>)> = dbq!(
            fetch_optional,
            tx tx,
            (Uuid, Option<String>),
            "select id, record_lift from exercises where id = $1 and archived_at is null",
            source
        )?;
        let Some((_, lift)) = row else {
            return Err(AppError::validation(
                "Ćwiczenie źródłowe procentu nie istnieje albo jest w archiwum".into(),
            ));
        };
        if (item.load_type == "percent"
            || item
                .set_load_types
                .as_ref()
                .is_some_and(|t| t.iter().any(|x| x == "percent")))
            && lift.is_none()
            && item.percent_basis.is_none()
        {
            return Err(AppError::validation(
                "Ćwiczenie źródłowe nie ma przypisanego rekordu. Ustaw bazę procentu albo inne ćwiczenie.".into(),
            ));
        }
        if item.percent_basis.is_none() {
            return Ok(lift);
        }
    }
    Ok(item.percent_basis.clone())
}
