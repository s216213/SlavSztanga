use super::*;

#[derive(Deserialize)]
pub(super) struct OwnItem {
    pub(super) exercise_id: Uuid,
    pub(super) sets: i32,
    pub(super) reps: i32,
    #[serde(default)]
    pub(super) load_type: Option<String>,
    #[serde(default)]
    pub(super) load_value: Option<f64>,
    #[serde(default)]
    pub(super) notes: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct OwnSessionBody {
    pub(super) date: String,
    #[serde(default)]
    pub(super) title: Option<String>,
    #[serde(flatten)]
    pub(super) fields: SessionFields,
    #[serde(default)]
    pub(super) items: Vec<OwnItem>,
}

pub(super) async fn create_own_session(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<OwnSessionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let athlete_id = actor.id;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let date = validate::date(&body.date)?;
    let today = rules::warsaw_now().date_naive();
    if date < today - chrono::Duration::days(31) || date > today + chrono::Duration::days(62) {
        return Err(AppError::validation(
            "Własny trening można dodać od miesiąca wstecz do dwóch miesięcy w przód".into(),
        ));
    }
    let mut meta = sessions::validate(&body.fields)?;
    if meta.session_type == "club" && meta.is_off_club() {
        meta.session_type = "own".into();
    }
    if meta.session_type == "club" {
        meta.session_type = "own".into();
    }
    let title = match body.title.as_deref().map(str::trim) {
        Some(value) if !value.is_empty() => validate::trimmed(value, 2, 120, "Tytuł treningu")?,
        _ => format!(
            "{} · {}",
            sessions::session_type_label(&meta.session_type),
            date.format("%Y-%m-%d")
        ),
    };
    if body.items.len() > 40 {
        return Err(AppError::validation("Za dużo ćwiczeń w treningu".into()));
    }
    for item in &body.items {
        validate::positive_int(item.sets, 1, 50, "Serie")?;
        validate::positive_int(item.reps, 1, 100, "Powtórzenia")?;
        let load_type = item.load_type.as_deref().unwrap_or("kg");
        if load_type != "kg" && load_type != "percent" {
            return Err(AppError::validation("Obciążenie: kg albo percent".into()));
        }
        let load_value = item.load_value.unwrap_or(0.0);
        if load_type == "percent" {
            validate::percent_load(load_value, true)?;
        } else if load_value < 0.0 || load_value > 500.0 {
            return Err(AppError::validation("Obciążenie w kg od 0 do 500".into()));
        }
    }
    // Ćwiczenia muszą istnieć i nie być w archiwum (przed zapisem).
    for item in &body.items {
        let found: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from exercises where id = $1 and archived_at is null",
            item.exercise_id
        )?;
        if found.is_none() {
            return Err(AppError::validation(
                "Nieznane albo zarchiwizowane ćwiczenie w treningu".into(),
            ));
        }
    }
    // Anty-duplikat: ta sama sesja własna (data+miejsce+godzina+tytuł) raz.
    let duplicate: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select pa.id from plan_assignments pa
           join plans p on p.id = pa.plan_id
           where pa.athlete_id = $1 and pa.assigned_date = $2 and pa.archived_at is null
             and pa.source = 'athlete' and pa.location_type = $3
             and coalesce(pa.starts_at_time, '') = coalesce($4, '')
             and p.name = $5"#,
        athlete_id,
        date,
        &meta.location_type,
        &meta.starts_at_time,
        &title
    )?;
    if let Some(existing) = duplicate {
        return Ok(Json(json!({
            "assignment_id": existing,
            "duplicate": true,
            "confirmation_status": "pending_or_confirmed",
        })));
    }
    let confirmation = if meta.is_off_club() {
        "pending"
    } else {
        "confirmed"
    };
    let mut tx = state.pool.begin().await?;
    let plan_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        "insert into plans (coach_id, name, kind, notes) values ($1, $2, 'day', '') returning id",
        athlete_id,
        &title
    )?;
    for (index, item) in body.items.iter().enumerate() {
        let load_type = item.load_type.as_deref().unwrap_or("kg");
        let load_value = item.load_value.unwrap_or(0.0);
        let item_notes = validate::notes(item.notes.as_deref().unwrap_or(""))?;
        dbq!(
            execute,
            tx tx,
            r#"insert into plan_items
               (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, notes)
               values ($1, $2, $3, $4, $5, $6, $7, $8)"#,
            plan_id,
            item.exercise_id,
            i32::try_from(index).unwrap_or(0),
            item.sets,
            item.reps,
            load_type,
            load_value,
            &item_notes
        )?;
    }
    let assignment_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into plan_assignments
           (plan_id, athlete_id, assigned_date, location_type, location_name,
            session_type, starts_at_time, source, confirmation_status, created_by)
           values ($1, $2, $3, $4, $5, $6, $7, 'athlete', $8, $9)
           returning id"#,
        plan_id,
        athlete_id,
        date,
        &meta.location_type,
        &meta.location_name,
        &meta.session_type,
        &meta.starts_at_time,
        confirmation,
        athlete_id
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create_own_session",
        "plan_assignment",
        Some(assignment_id),
        json!({
            "date": date, "location_type": meta.location_type,
            "session_type": meta.session_type, "confirmation_status": confirmation,
        }),
    )
    .await?;
    tx.commit().await?;
    // Powiadomienie personalne do trenera (pozaklubowe do potwierdzenia,
    // klubowe informacyjnie), bez powiadamiania samego siebie.
    if athlete.coach_id != athlete_id {
        let (title_n, body_n) = if confirmation == "pending" {
            (
                "Sesja pozaklubowa do potwierdzenia",
                format!(
                    "{} · {} · {}",
                    athlete.display_name,
                    meta.label(),
                    date.format("%Y-%m-%d")
                ),
            )
        } else {
            (
                "Własny trening zawodnika",
                format!(
                    "{} · {} · {}",
                    athlete.display_name,
                    meta.label(),
                    date.format("%Y-%m-%d")
                ),
            )
        };
        if let Err(err) = notify::notify_user_from(
            &state,
            athlete.coach_id,
            "session_confirmation",
            title_n,
            &body_n,
            Some(notify::EntityRef::athlete(athlete_id)),
            Some(athlete_id),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie o własnej sesji nie wyszło");
        }
    }
    Ok(Json(json!({
        "assignment_id": assignment_id,
        "plan_id": plan_id,
        "date": date,
        "location_type": meta.location_type,
        "location_name": meta.location_name,
        "session_type": meta.session_type,
        "starts_at_time": meta.starts_at_time,
        "confirmation_status": confirmation,
    })))
}

#[derive(Deserialize)]
pub(super) struct ConfirmBody {
    /// "confirmed" albo "rejected".
    pub(super) status: String,
}

pub(super) async fn confirm_session(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ConfirmBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    if body.status != "confirmed" && body.status != "rejected" {
        return Err(AppError::validation(
            "Status potwierdzenia: confirmed albo rejected".into(),
        ));
    }
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, Uuid, NaiveDate, String, String, String),
        r#"select pa.athlete_id, a.coach_id, pa.assigned_date,
                  pa.location_type, pa.location_name, p.name
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           join plans p on p.id = pa.plan_id
           where pa.id = $1 and pa.archived_at is null"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let (athlete_id, coach_id, date, location_type, location_name, plan_name) = row;
    if !actor.can_manage_coach(coach_id) {
        return Err(AppError::NotFound);
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update plan_assignments set confirmation_status = $2 where id = $1",
        id,
        &body.status
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "confirm_session",
        "plan_assignment",
        Some(id),
        json!({"status": body.status, "athlete_id": athlete_id}),
    )
    .await?;
    tx.commit().await?;
    if athlete_id != actor.id {
        let place = if location_name.is_empty() {
            sessions::location_label(&location_type).to_string()
        } else {
            format!(
                "{} · {}",
                sessions::location_label(&location_type),
                location_name
            )
        };
        let (title, text) = if body.status == "confirmed" {
            (
                "Sesja potwierdzona",
                format!("{plan_name} · {place} · {}", date.format("%Y-%m-%d")),
            )
        } else {
            (
                "Sesja odrzucona",
                format!("{plan_name} · {place} · {}", date.format("%Y-%m-%d")),
            )
        };
        if let Err(err) = notify::notify_user(
            &state,
            athlete_id,
            "session_confirmation",
            title,
            &text,
            Some(notify::EntityRef::plan_assignment(id, date)),
        )
        .await
        {
            tracing::warn!(error = %err, "powiadomienie o potwierdzeniu sesji nie wyszło");
        }
    }
    Ok(Json(
        json!({"ok": true, "confirmation_status": body.status}),
    ))
}

pub(super) async fn pending_sessions(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            NaiveDate,
            String,
            String,
            String,
            Option<String>,
            String
        ),
        r#"select pa.id, pa.athlete_id, u.display_name, pa.assigned_date,
                  pa.location_type, pa.location_name, pa.session_type,
                  pa.starts_at_time, p.name
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           join users u on u.id = pa.athlete_id
           join plans p on p.id = pa.plan_id
           where pa.confirmation_status = 'pending' and pa.archived_at is null and (u.hidden = false or $1::bool)
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by pa.assigned_date, pa.starts_at_time
           limit 200"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(json!({
        "sessions": rows.into_iter().map(|(id, athlete_id, display_name, date, location_type, location_name, session_type, starts_at_time, plan_name)| json!({
            "assignment_id": id,
            "athlete_id": athlete_id,
            "display_name": display_name,
            "date": date,
            "plan_name": plan_name,
            "location_type": location_type,
            "location_label": sessions::location_label(&location_type),
            "location_name": location_name,
            "session_type": session_type,
            "session_type_label": sessions::session_type_label(&session_type),
            "starts_at_time": starts_at_time,
            "confirmation_status": "pending",
        })).collect::<Vec<_>>()
    })))
}
