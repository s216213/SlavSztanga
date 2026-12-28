use super::*;

#[derive(Deserialize)]
pub(super) struct EventBody {
    pub(super) name: Option<String>,
    pub(super) kind: Option<String>,
    pub(super) starts_at: Option<String>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) ends_at: Option<Option<String>>,
    pub(super) location: Option<String>,
    pub(super) organizer: Option<String>,
    pub(super) description: Option<String>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) url: Option<Option<String>>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) registration_deadline: Option<Option<String>>,
    pub(super) categories: Option<String>,
    pub(super) status: Option<String>,
    pub(super) visibility: Option<String>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) group_id: Option<Option<Uuid>>,
    /// Wybrani zawodnicy przy visibility='selected' (widzą zawody przed
    /// zgłoszeniem). Brak pola przy edycji = lista bez zmian.
    pub(super) audience_athlete_ids: Option<Vec<Uuid>>,
}

pub(super) struct EventInput {
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) starts_at: DateTime<Utc>,
    pub(super) ends_at: Option<DateTime<Utc>>,
    pub(super) location: String,
    pub(super) organizer: String,
    pub(super) description: String,
    pub(super) url: Option<String>,
    pub(super) registration_deadline: Option<DateTime<Utc>>,
    pub(super) categories: String,
    pub(super) status: String,
    pub(super) visibility: String,
    pub(super) group_id: Option<Uuid>,
}

pub(super) fn validate_event(
    body: &EventBody,
    existing: Option<&EventRow>,
) -> Result<EventInput, AppError> {
    let pick = |value: &Option<String>, fallback: &str| -> String {
        value.clone().unwrap_or_else(|| fallback.to_string())
    };
    let name = validate::trimmed(
        &pick(&body.name, existing.map(|e| e.name.as_str()).unwrap_or("")),
        1,
        160,
        "Nazwa wydarzenia",
    )?;
    let kind = pick(
        &body.kind,
        existing.map(|e| e.kind.as_str()).unwrap_or("competition"),
    );
    if !KINDS.contains(&kind.as_str()) {
        return Err(AppError::validation("Nieznany typ wydarzenia".into()));
    }
    let starts_at = match &body.starts_at {
        Some(raw) => parse_datetime(raw, "Data i godzina")?,
        None => existing
            .map(|e| e.starts_at)
            .ok_or_else(|| AppError::validation("Podaj datę wydarzenia".into()))?,
    };
    // Zawody są całodniowe i mogą być kilkudniowe: data od–do, starts_at
    // i ends_at = północ Europe/Warsaw pierwszego/ostatniego dnia.
    // Ważenie i wyjazd liczone względem pierwszego dnia. Pozostałe typy
    // zachowują godziny.
    let (starts_at, ends_at) = if kind == "competition" {
        let start_date = starts_at
            .with_timezone(&chrono_tz::Europe::Warsaw)
            .date_naive();
        let raw_ends = match &body.ends_at {
            Some(value) => optional_datetime(value, "Data do")?,
            None => existing.and_then(|e| e.ends_at),
        };
        let ends_at = raw_ends.map(|ends| {
            let end_date = ends.with_timezone(&chrono_tz::Europe::Warsaw).date_naive();
            warsaw_midnight(end_date)
        });
        (warsaw_midnight(start_date), ends_at)
    } else {
        let ends_at = match &body.ends_at {
            Some(value) => optional_datetime(value, "Koniec")?,
            None => existing.and_then(|e| e.ends_at),
        };
        (starts_at, ends_at)
    };
    if let Some(ends) = ends_at
        && ends < starts_at
    {
        return Err(AppError::validation(
            "Data do nie może być przed datą od".into(),
        ));
    }
    let registration_deadline = match &body.registration_deadline {
        Some(value) => optional_datetime(value, "Termin zgłoszeń")?,
        None => existing.and_then(|e| e.registration_deadline),
    };
    if let Some(deadline) = registration_deadline {
        let too_late = if kind == "competition" {
            deadline
                .with_timezone(&chrono_tz::Europe::Warsaw)
                .date_naive()
                > starts_at
                    .with_timezone(&chrono_tz::Europe::Warsaw)
                    .date_naive()
        } else {
            deadline > starts_at
        };
        if too_late {
            return Err(AppError::validation(
                "Termin zgłoszeń nie może być po dniu wydarzenia".into(),
            ));
        }
    }
    let status = pick(
        &body.status,
        existing.map(|e| e.status.as_str()).unwrap_or("draft"),
    );
    if !STATUSES.contains(&status.as_str()) {
        return Err(AppError::validation("Nieznany status wydarzenia".into()));
    }
    let visibility = pick(
        &body.visibility,
        existing.map(|e| e.visibility.as_str()).unwrap_or("all"),
    );
    if !VISIBILITIES.contains(&visibility.as_str()) {
        return Err(AppError::validation(
            "Nieznana widoczność wydarzenia".into(),
        ));
    }
    let group_id = match body.group_id {
        Some(group_id) => group_id,
        None => existing.and_then(|e| e.group_id),
    };
    if visibility == "group" && group_id.is_none() {
        return Err(AppError::validation(
            "Widoczność grupowa wymaga wybrania grupy".into(),
        ));
    }
    let url = match &body.url {
        None => existing.and_then(|e| e.url.clone()),
        Some(None) => None,
        Some(Some(raw)) if raw.trim().is_empty() => None,
        Some(Some(raw)) => Some(validate::https_url(raw)?),
    };
    Ok(EventInput {
        name,
        kind,
        starts_at,
        ends_at,
        location: validate::trimmed(
            &pick(
                &body.location,
                existing.map(|e| e.location.as_str()).unwrap_or(""),
            ),
            0,
            200,
            "Miejsce",
        )?,
        organizer: validate::trimmed(
            &pick(
                &body.organizer,
                existing.map(|e| e.organizer.as_str()).unwrap_or(""),
            ),
            0,
            200,
            "Organizator",
        )?,
        description: validate::trimmed(
            &pick(
                &body.description,
                existing.map(|e| e.description.as_str()).unwrap_or(""),
            ),
            0,
            4000,
            "Opis",
        )?,
        url,
        registration_deadline,
        categories: validate::trimmed(
            &pick(
                &body.categories,
                existing.map(|e| e.categories.as_str()).unwrap_or(""),
            ),
            0,
            500,
            "Kategorie",
        )?,
        status,
        visibility,
        group_id,
    })
}

pub(super) async fn create_event(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<EventBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let input = validate_event(&body, None)?;
    let audience = match &body.audience_athlete_ids {
        Some(ids) => {
            if input.visibility == "selected" && ids.is_empty() {
                return Err(AppError::validation(
                    "Wybierz co najmniej jednego zawodnika, który zobaczy zawody".into(),
                ));
            }
            Some(validate_audience(&state, &actor, ids).await?)
        }
        None => None,
    };
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into events (coach_id, name, kind, starts_at, ends_at, location,
               organizer, description, url, registration_deadline, categories,
               status, visibility, group_id)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14)
           returning id"#,
        actor.id,
        &input.name,
        &input.kind,
        input.starts_at,
        input.ends_at,
        &input.location,
        &input.organizer,
        &input.description,
        &input.url,
        input.registration_deadline,
        &input.categories,
        &input.status,
        &input.visibility,
        input.group_id
    )?;
    if let Some(ids) = &audience {
        sync_audience(&state, id, ids).await?;
    }
    access::audit(
        &state,
        actor.id,
        "create",
        "event",
        Some(id),
        json!({"name": input.name, "kind": input.kind, "status": input.status}),
    )
    .await?;
    let event = load_event(&state, id).await?.ok_or(AppError::NotFound)?;
    let mut notified = 0;
    if event.status == "published" {
        notified = notify_recipients(
            &state,
            &event,
            "event_new",
            &format!("{}: {}", kind_label(&event.kind), event.name),
            &format!(
                "{} · {}{}",
                event_when(&event),
                if event.location.is_empty() {
                    "miejsce do ustalenia"
                } else {
                    &event.location
                },
                match event.registration_deadline {
                    Some(deadline) => format!(
                        " · zgłoszenia do {}",
                        deadline
                            .with_timezone(&chrono_tz::Europe::Warsaw)
                            .format("%d.%m.%Y %H:%M")
                    ),
                    None => String::new(),
                }
            ),
            Some(actor.id),
        )
        .await?;
    }
    Ok(Json(json!({"event": event, "notified": notified})))
}

pub(super) async fn update_event(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<EventBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let existing = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &existing) {
        return Err(AppError::Forbidden);
    }
    let input = validate_event(&body, Some(&existing))?;
    let audience = match &body.audience_athlete_ids {
        Some(ids) => {
            if input.visibility == "selected" && ids.is_empty() {
                return Err(AppError::validation(
                    "Wybierz co najmniej jednego zawodnika, który zobaczy zawody".into(),
                ));
            }
            Some(validate_audience(&state, &actor, ids).await?)
        }
        None => None,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update events set name = $2, kind = $3, starts_at = $4, ends_at = $5,
               location = $6, organizer = $7, description = $8, url = $9,
               registration_deadline = $10, categories = $11, status = $12,
               visibility = $13, group_id = $14, updated_at = now()
           where id = $1"#,
        id,
        &input.name,
        &input.kind,
        input.starts_at,
        input.ends_at,
        &input.location,
        &input.organizer,
        &input.description,
        &input.url,
        input.registration_deadline,
        &input.categories,
        &input.status,
        &input.visibility,
        input.group_id
    )?;
    let newly_chosen = match &audience {
        Some(ids) => sync_audience(&state, id, ids).await?,
        None => Vec::new(),
    };
    access::audit(
        &state,
        actor.id,
        "update",
        "event",
        Some(id),
        json!({"status_from": existing.status, "status_to": input.status}),
    )
    .await?;
    let event = load_event(&state, id).await?.ok_or(AppError::NotFound)?;
    let mut notified = 0;
    // Nowo wybrani przy już opublikowanych zawodach dostają powiadomienie
    // od razu (przy przejściu draft→published załatwia to notify_recipients).
    if existing.status == "published" && event.status == "published" {
        for athlete_id in &newly_chosen {
            if *athlete_id == actor.id {
                continue;
            }
            notify::deliver(
                &state,
                *athlete_id,
                "event_new",
                &format!("{}: {}", kind_label(&event.kind), event.name),
                &format!("{} · {}", event_when(&event), event.location),
                Some(EntityRef::event(id)),
            )
            .await?;
            notified += 1;
        }
    }
    if existing.status != "published" && event.status == "published" {
        notified = notify_recipients(
            &state,
            &event,
            "event_new",
            &format!("{}: {}", kind_label(&event.kind), event.name),
            &format!("{} · {}", event_when(&event), event.location),
            Some(actor.id),
        )
        .await?;
    } else if existing.status != "cancelled" && event.status == "cancelled" {
        notified = notify_recipients(
            &state,
            &event,
            "event_cancelled",
            &format!("Odwołano: {}", event.name),
            &format!(
                "Wydarzenie {} ({}) zostało odwołane.",
                event.name,
                event_when(&event)
            ),
            Some(actor.id),
        )
        .await?;
    } else if event.status == "published"
        && (existing.starts_at != event.starts_at || existing.location != event.location)
    {
        notified = notify_recipients(
            &state,
            &event,
            "event_changed",
            &format!("Zmiana: {}", event.name),
            &format!(
                "Nowy termin/miejsce: {} · {}",
                event_when(&event),
                event.location
            ),
            Some(actor.id),
        )
        .await?;
    }
    Ok(Json(json!({"event": event, "notified": notified})))
}

pub(super) async fn archive_event(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    let mut notified = 0;
    if event.status == "published" {
        notified = notify_recipients(
            &state,
            &event,
            "event_cancelled",
            &format!("Odwołano: {}", event.name),
            &format!(
                "Wydarzenie {} ({}) zostało odwołane.",
                event.name,
                event_when(&event)
            ),
            Some(actor.id),
        )
        .await?;
    }
    dbq!(
        execute,
        pool & state.pool,
        "update events set archived_at = now(), status = 'cancelled', updated_at = now() where id = $1",
        id
    )?;
    access::audit(&state, actor.id, "archive", "event", Some(id), json!({})).await?;
    Ok(Json(json!({"ok": true, "notified": notified})))
}

// ---------------------------------------------------------------------------
// Zgłoszenia / starty
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
pub(super) struct AddEntriesBody {
    pub(super) athlete_ids: Vec<Uuid>,
    pub(super) status: Option<String>,
    pub(super) weight_category: Option<String>,
}

pub(super) async fn add_entries(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<AddEntriesBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    if body.athlete_ids.is_empty() || body.athlete_ids.len() > 100 {
        return Err(AppError::validation(
            "Wybierz od 1 do 100 zawodników".into(),
        ));
    }
    let status = body.status.as_deref().unwrap_or("invited");
    if !ENTRY_STATUSES.contains(&status) {
        return Err(AppError::validation("Nieznany status zgłoszenia".into()));
    }
    let category = match body.weight_category.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(raw) => Some(raw.to_string()),
    };
    // Kategoria musi pasować do każdego zgłaszanego zawodnika (PZPC 2026,
    // grupa wiekowa z roku zawodów) — walidacja przed pierwszym zapisem.
    let event_year = event
        .starts_at
        .with_timezone(&chrono_tz::Europe::Warsaw)
        .year();
    for athlete_id in &body.athlete_ids {
        let athlete = access::require_athlete(&state, &actor, *athlete_id).await?;
        if let Some(category) = &category {
            validate::weight_category_for(
                category,
                athlete.sex.as_deref(),
                athlete.birth_date,
                event_year,
            )?;
        }
    }
    let mut added = 0_i64;
    for athlete_id in &body.athlete_ids {
        let existing = my_entry_status(&state, id, *athlete_id).await?;
        dbq!(
            execute,
            pool & state.pool,
            r#"insert into event_entries (event_id, athlete_id, status, weight_category)
               values ($1, $2, $3, $4)
               on conflict (event_id, athlete_id) do update
               set status = excluded.status,
                   weight_category = coalesce(excluded.weight_category, event_entries.weight_category),
                   updated_at = now()"#,
            id,
            athlete_id,
            status,
            &category
        )?;
        added += 1;
        if existing.is_none() && *athlete_id != actor.id && event.status == "published" {
            notify::deliver(
                &state,
                *athlete_id,
                "event_entry",
                &format!("Zgłoszenie: {}", event.name),
                &format!(
                    "Trener zgłosił Cię na {} ({}). Potwierdź udział w aplikacji.{}",
                    event.name,
                    event_when(&event),
                    match event.departure_at {
                        Some(departure) => format!(
                            " Wyjazd {}{}.",
                            departure
                                .with_timezone(&chrono_tz::Europe::Warsaw)
                                .format("%d.%m.%Y o %H:%M"),
                            if event.departure_place.is_empty() {
                                String::new()
                            } else {
                                format!(" z miejsca: {}", event.departure_place)
                            }
                        ),
                        None => String::new(),
                    }
                ),
                Some(EntityRef::event(id)),
            )
            .await?;
        }
    }
    access::audit(
        &state,
        actor.id,
        "create",
        "event_entry",
        Some(id),
        json!({"athletes": body.athlete_ids.len(), "status": status}),
    )
    .await?;
    Ok(Json(json!({"ok": true, "added": added})))
}
