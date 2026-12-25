use super::*;

#[derive(Deserialize)]
pub(super) struct EntryBody {
    pub(super) status: Option<String>,
    pub(super) weight_category: Option<String>,
    pub(super) declared_snatch_kg: Option<f64>,
    pub(super) declared_clean_and_jerk_kg: Option<f64>,
    pub(super) body_weight_kg: Option<f64>,
    pub(super) snatch_kg: Option<f64>,
    pub(super) clean_and_jerk_kg: Option<f64>,
    pub(super) place: Option<i32>,
    pub(super) note: Option<String>,
}

pub(super) async fn load_entry(
    state: &AppState,
    event_id: Uuid,
    athlete_id: Uuid,
) -> Result<Option<EntryRow>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        EntryRow,
        &format!("{ENTRY_SELECT} where ee.event_id = $1 and ee.athlete_id = $2"),
        event_id,
        athlete_id
    )?;
    Ok(row)
}

pub(super) async fn update_entry(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, athlete_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<EntryBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    let existing = load_entry(&state, id, athlete_id)
        .await?
        .ok_or(AppError::NotFound)?;
    let status = body.status.as_deref().unwrap_or(&existing.status);
    if !ENTRY_STATUSES.contains(&status) {
        return Err(AppError::validation("Nieznany status zgłoszenia".into()));
    }
    let category = match body.weight_category.as_deref().map(str::trim) {
        None => existing.weight_category.clone(),
        Some("") => None,
        // Bez zmiany kategorii zostaje zapisana (np. historyczne zawody
        // ze starą kategorią); nowa musi być z listy PZPC 2026 dla
        // płci i grupy wiekowej zawodnika w roku zawodów.
        Some(raw) if Some(raw) == existing.weight_category.as_deref() => {
            existing.weight_category.clone()
        }
        Some(raw) => Some(validate::weight_category_for(
            raw,
            existing.sex.as_deref(),
            existing.birth_date,
            event
                .starts_at
                .with_timezone(&chrono_tz::Europe::Warsaw)
                .year(),
        )?),
    };
    let declared_snatch =
        optional_kg(body.declared_snatch_kg, "Deklarowane rwanie")?.or(existing.declared_snatch_kg);
    let declared_cj = optional_kg(body.declared_clean_and_jerk_kg, "Deklarowany podrzut")?
        .or(existing.declared_clean_and_jerk_kg);
    let body_weight = match body.body_weight_kg {
        None => existing.body_weight_kg,
        Some(0.0) => None,
        Some(kg) => Some(validate::body_kg(kg)?),
    };
    let snatch = optional_kg(body.snatch_kg, "Rwanie")?.or(existing.snatch_kg);
    let cj = optional_kg(body.clean_and_jerk_kg, "Podrzut")?.or(existing.clean_and_jerk_kg);
    let place = match body.place {
        None => existing.place,
        Some(0) => None,
        Some(value) => Some(validate::positive_int(value, 1, 10000, "Miejsce")?),
    };
    let note = match &body.note {
        None => existing.note.clone(),
        Some(raw) => validate::trimmed(raw, 0, 1000, "Notatka")?,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update event_entries set status = $3, weight_category = $4,
               declared_snatch_kg = $5, declared_clean_and_jerk_kg = $6,
               body_weight_kg = $7, snatch_kg = $8, clean_and_jerk_kg = $9,
               place = $10, note = $11, updated_at = now()
           where event_id = $1 and athlete_id = $2"#,
        id,
        athlete_id,
        status,
        &category,
        declared_snatch,
        declared_cj,
        body_weight,
        snatch,
        cj,
        place,
        &note
    )?;
    access::audit(
        &state,
        actor.id,
        "update",
        "event_entry",
        Some(id),
        json!({"athlete_id": athlete_id, "status": status}),
    )
    .await?;
    let entry = load_entry(&state, id, athlete_id)
        .await?
        .ok_or(AppError::NotFound)?;
    let result_changed = existing.snatch_kg != entry.snatch_kg
        || existing.clean_and_jerk_kg != entry.clean_and_jerk_kg
        || existing.place != entry.place;
    if result_changed && athlete_id != actor.id {
        let value = entry_json(&entry);
        let total = value["total_kg"].as_f64();
        notify::deliver(
            &state,
            athlete_id,
            "event_result",
            &format!("Wynik: {}", event.name),
            &format!(
                "Rwanie {} kg, podrzut {} kg{} {}.",
                entry
                    .snatch_kg
                    .map(|v| v.to_string())
                    .unwrap_or_else(|| "—".into()),
                entry
                    .clean_and_jerk_kg
                    .map(|v| v.to_string())
                    .unwrap_or_else(|| "—".into()),
                total
                    .map(|v| format!(", dwubój {v} kg"))
                    .unwrap_or_default(),
                entry
                    .place
                    .map(|v| format!("· miejsce {v}"))
                    .unwrap_or_default()
            ),
            Some(EntityRef::event(id)),
        )
        .await?;
    }
    Ok(Json(json!({"entry": entry_json(&entry)})))
}

/// Cofnięcie zgłoszenia przez trenera działa od razu; zawodnik dostaje
/// powiadomienie. Lista jadących aktualizuje się przez usunięcie wpisu.
pub(super) async fn remove_entry(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, athlete_id)): Path<(Uuid, Uuid)>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    let existing = load_entry(&state, id, athlete_id).await?;
    dbq!(
        execute,
        pool & state.pool,
        "delete from event_entries where event_id = $1 and athlete_id = $2",
        id,
        athlete_id
    )?;
    access::audit(
        &state,
        actor.id,
        "delete",
        "event_entry",
        Some(id),
        json!({"athlete_id": athlete_id}),
    )
    .await?;
    if existing.is_some() && athlete_id != actor.id {
        notify::deliver(
            &state,
            athlete_id,
            "event_entry",
            &format!("Cofnięto zgłoszenie: {}", event.name),
            &format!(
                "Trener cofnął Twoje zgłoszenie na {} ({}).",
                event.name,
                event_when(&event)
            ),
            Some(EntityRef::event(id)),
        )
        .await?;
    }
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
pub(super) struct ConfirmBody {
    pub(super) present: bool,
    pub(super) weight_category: Option<String>,
    pub(super) declared_snatch_kg: Option<f64>,
    pub(super) declared_clean_and_jerk_kg: Option<f64>,
    pub(super) note: Option<String>,
}

/// Zawodnik potwierdza (albo odrzuca) własny udział; zgłoszenie powstaje
/// samo, jeśli wydarzenie jest dla niego widoczne.
pub(super) async fn confirm_entry(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ConfirmBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let event = require_event(&state, &actor, id).await?;
    if event.status != "published" {
        return Err(AppError::validation(
            "Udział można potwierdzić tylko dla opublikowanego wydarzenia".into(),
        ));
    }
    let athlete = access::load_athlete(&state, actor.id).await?;
    if athlete.is_none() {
        return Err(AppError::validation(
            "Nie masz profilu zawodnika, więc nie możesz potwierdzić udziału".into(),
        ));
    }
    if let Some(deadline) = event.registration_deadline
        && Utc::now() > deadline
        && body.present
    {
        return Err(AppError::validation(
            "Termin zgłoszeń już minął — skontaktuj się z trenerem".into(),
        ));
    }
    let status = if body.present {
        "confirmed"
    } else {
        "declined"
    };
    let category = match body.weight_category.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(raw) => Some(validate::weight_category_for(
            raw,
            athlete.as_ref().and_then(|row| row.sex.as_deref()),
            athlete.as_ref().and_then(|row| row.birth_date),
            event
                .starts_at
                .with_timezone(&chrono_tz::Europe::Warsaw)
                .year(),
        )?),
    };
    let declared_snatch = optional_kg(body.declared_snatch_kg, "Deklarowane rwanie")?;
    let declared_cj = optional_kg(body.declared_clean_and_jerk_kg, "Deklarowany podrzut")?;
    let note = match &body.note {
        None => String::new(),
        Some(raw) => validate::trimmed(raw, 0, 1000, "Notatka")?,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into event_entries (event_id, athlete_id, status, weight_category,
               declared_snatch_kg, declared_clean_and_jerk_kg, note)
           values ($1, $2, $3, $4, $5, $6, $7)
           on conflict (event_id, athlete_id) do update
           set status = excluded.status,
               weight_category = coalesce(excluded.weight_category, event_entries.weight_category),
               declared_snatch_kg = coalesce(excluded.declared_snatch_kg, event_entries.declared_snatch_kg),
               declared_clean_and_jerk_kg = coalesce(excluded.declared_clean_and_jerk_kg, event_entries.declared_clean_and_jerk_kg),
               note = excluded.note,
               withdrawal_requested_at = null,
               updated_at = now()"#,
        id,
        actor.id,
        status,
        &category,
        declared_snatch,
        declared_cj,
        &note
    )?;
    access::audit(
        &state,
        actor.id,
        "confirm",
        "event_entry",
        Some(id),
        json!({"present": body.present}),
    )
    .await?;
    if event.coach_id != actor.id {
        notify::deliver_from(
            &state,
            event.coach_id,
            "event_confirmation",
            &format!("Potwierdzenie: {}", event.name),
            &format!(
                "{} {} udział w {} ({}).",
                actor.display_name,
                if body.present {
                    "potwierdził(a)"
                } else {
                    "odrzucił(a)"
                },
                event.name,
                event_when(&event)
            ),
            Some(EntityRef::event(id)),
            Some(actor.id),
        )
        .await?;
    }
    let entry = load_entry(&state, id, actor.id)
        .await?
        .ok_or(AppError::NotFound)?;
    Ok(Json(json!({"entry": entry_json(&entry)})))
}

// ---------------------------------------------------------------------------
// Przypomnienia w tle (woła pętla w main.rs co 30 s; deduplikacja przez
// istniejące powiadomienie tego samego rodzaju dla wydarzenia).
// ---------------------------------------------------------------------------

pub async fn event_reminder_tick(state: &AppState) -> Result<(), AppError> {
    let now = Utc::now();
    let horizon = now + chrono::Duration::hours(48);
    let events = dbq!(
        fetch_all,
        pool & state.pool,
        EventRow,
        &format!(
            "{EVENT_SELECT} where e.archived_at is null and e.status = 'published'
               and ((e.registration_deadline is not null
                     and e.registration_deadline >= $1 and e.registration_deadline <= $2)
                    or (e.starts_at >= $1 and e.starts_at <= $2))"
        ),
        now,
        horizon
    )?;
    for event in events {
        if let Some(deadline) = event.registration_deadline
            && deadline >= now
            && deadline <= horizon
        {
            for recipient in recipients(state, &event).await? {
                if my_entry_status(state, event.id, recipient)
                    .await?
                    .is_some_and(|status| status == "confirmed" || status == "registered")
                {
                    continue;
                }
                if already_notified(state, recipient, "event_deadline", event.id).await? {
                    continue;
                }
                notify::deliver(
                    state,
                    recipient,
                    "event_deadline",
                    &format!("Termin zgłoszeń: {}", event.name),
                    &format!(
                        "Zgłoszenia na {} zamykają się {}. Potwierdź udział u trenera.",
                        event.name,
                        deadline
                            .with_timezone(&chrono_tz::Europe::Warsaw)
                            .format("%d.%m.%Y %H:%M")
                    ),
                    Some(EntityRef::event(event.id)),
                )
                .await?;
            }
        }
        if event.starts_at >= now && event.starts_at <= horizon {
            let entered: Vec<Uuid> = dbq!(
                fetch_all,
                pool & state.pool,
                (Uuid,),
                r#"select athlete_id from event_entries
                   where event_id = $1 and (status = 'confirmed' or status = 'registered')"#,
                event.id
            )?
            .into_iter()
            .map(|row| row.0)
            .collect();
            for recipient in entered {
                if already_notified(state, recipient, "event_soon", event.id).await? {
                    continue;
                }
                notify::deliver(
                    state,
                    recipient,
                    "event_soon",
                    &format!("Niedługo: {}", event.name),
                    &format!(
                        "{} · {}. Powodzenia!",
                        event_when(&event),
                        if event.location.is_empty() {
                            "miejsce do ustalenia"
                        } else {
                            &event.location
                        }
                    ),
                    Some(EntityRef::event(event.id)),
                )
                .await?;
            }
        }
    }
    crate::platform::record_tick(state, "event_reminders", json!({})).await;
    Ok(())
}

pub(super) async fn already_notified(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    event_id: Uuid,
) -> Result<bool, AppError> {
    let count: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from notifications
           where user_id = $1 and kind = $2 and entity_type = 'event' and entity_id = $3"#,
        user_id,
        kind,
        event_id
    )?;
    Ok(count > 0)
}
