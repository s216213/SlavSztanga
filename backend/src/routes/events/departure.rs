use super::*;

#[derive(Deserialize)]
pub(super) struct DepartureBody {
    pub(super) departure_at: Option<String>,
    pub(super) departure_place: Option<String>,
}

/// PATCH /events/{id}/departure — godzina wyjazdu na zawody.
/// Możliwość otwiera się tydzień przed zawodami (i trwa do dnia zawodów);
/// ustawienie, zmiana i wyczyszczenie obowiązkowo wysyłają push
/// (skrzynka + FCM) do zgłoszonych zawodników.
pub(super) async fn set_departure(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<DepartureBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    if event.kind != "competition" {
        return Err(AppError::validation(
            "Godzinę wyjazdu ustawiasz tylko dla zawodów".into(),
        ));
    }
    if matches!(event.status.as_str(), "cancelled" | "finished") {
        return Err(AppError::validation(
            "Zawody odwołane albo zakończone — godziny wyjazdu nie ustawisz".into(),
        ));
    }
    let date = event_date(&event);
    let today = rules::warsaw_now().date_naive();
    let opens = date - chrono::Duration::days(7);
    if today < opens {
        return Err(AppError::validation(format!(
            "Godzinę wyjazdu ustawisz od {} (tydzień przed zawodami)",
            opens.format("%d.%m.%Y")
        )));
    }
    if today > date {
        return Err(AppError::validation(
            "Zawody już minęły — godziny wyjazdu nie ustawisz".into(),
        ));
    }
    let departure_at = match body.departure_at.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(raw) => Some(parse_datetime(raw, "Godzina wyjazdu")?),
    };
    if let Some(departure) = departure_at {
        let departure_date = departure
            .with_timezone(&chrono_tz::Europe::Warsaw)
            .date_naive();
        if departure_date < opens || departure_date > date {
            return Err(AppError::validation(
                "Wyjazd musi być w tygodniu przed zawodami, najpóźniej w dniu zawodów".into(),
            ));
        }
    }
    let departure_place = validate::trimmed(
        body.departure_place.as_deref().unwrap_or(""),
        0,
        200,
        "Miejsce zbiórki",
    )?;
    dbq!(
        execute,
        pool & state.pool,
        "update events set departure_at = $2, departure_place = $3, updated_at = now() where id = $1",
        id,
        departure_at,
        &departure_place
    )?;
    access::audit(
        &state,
        actor.id,
        "departure",
        "event",
        Some(id),
        json!({"departure_at": departure_at, "departure_place": departure_place}),
    )
    .await?;
    // Obowiązkowy push do zgłoszonych zawodników (bez odmów/wycofań).
    let entered: Vec<Uuid> = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid,),
        r#"select ee.athlete_id from event_entries ee
           join users u on u.id = ee.athlete_id
           where ee.event_id = $1
             and ee.status in ('invited', 'confirmed', 'registered')
             and u.blocked = false and u.archived_at is null"#,
        id
    )?
    .into_iter()
    .map(|row| row.0)
    .collect();
    let (title, text) = match departure_at {
        Some(departure) => (
            format!("Wyjazd na zawody: {}", event.name),
            format!(
                "Wyjazd {} {}{}. Zawody: {}.",
                departure
                    .with_timezone(&chrono_tz::Europe::Warsaw)
                    .format("%d.%m.%Y o %H:%M"),
                if departure_place.is_empty() {
                    String::new()
                } else {
                    format!("z miejsca: {departure_place}")
                },
                if event.location.is_empty() {
                    String::new()
                } else {
                    format!(" (kierunek: {})", event.location)
                },
                event_when(&event)
            ),
        ),
        None => (
            format!("Wyjazd na zawody odwołany: {}", event.name),
            format!(
                "Trener odwołał wcześniej podaną godzinę wyjazdu na {} ({}).",
                event.name,
                event_when(&event)
            ),
        ),
    };
    let mut notified = 0_i64;
    for athlete_id in entered {
        if athlete_id == actor.id {
            continue;
        }
        notify::deliver(
            &state,
            athlete_id,
            "event_departure",
            &title,
            &text,
            Some(EntityRef::event(id)),
        )
        .await?;
        notified += 1;
    }
    let event = load_event(&state, id).await?.ok_or(AppError::NotFound)?;
    Ok(Json(json!({"event": event, "notified": notified})))
}

/// Tick przypomnień o wyjeździe: codziennie T-7..T-1 (Europe/Warsaw)
/// zgłoszeni zawodnicy opublikowanych zawodów dostają przypomnienie
/// z godziną/miejscem wyjazdu albo informacją, że trener jeszcze ich
/// nie ustawił. Dedup w `departure_reminder_sent` (jeden wpis na
/// zawodnika, zawody i dzień T-n); flaga `departure_reminders`.
pub async fn departure_reminder_tick(state: &AppState) -> Result<(), AppError> {
    departure_reminder_run_at(state, rules::warsaw_now()).await
}

pub async fn departure_reminder_run_at(
    state: &AppState,
    now: chrono::DateTime<chrono_tz::Tz>,
) -> Result<(), AppError> {
    if !crate::flags::flag_bool(state, "departure_reminders").await {
        return Ok(());
    }
    let today = now.date_naive();
    let events = dbq!(
        fetch_all,
        pool & state.pool,
        EventRow,
        &format!(
            "{EVENT_SELECT} where e.archived_at is null
               and e.status = 'published' and e.kind = 'competition'"
        )
    )?;
    let mut sent = 0_i64;
    for event in events {
        let Some(days_before) = crate::club_spec::departure_reminder_due(event_date(&event), today)
        else {
            continue;
        };
        let entered: Vec<Uuid> = dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid,),
            r#"select ee.athlete_id from event_entries ee
               join users u on u.id = ee.athlete_id
               where ee.event_id = $1
                 and ee.status in ('invited', 'confirmed', 'registered')
                 and u.blocked = false and u.archived_at is null"#,
            event.id
        )?
        .into_iter()
        .map(|row| row.0)
        .collect();
        let when = match event.departure_at {
            Some(departure) => format!(
                "Wyjazd {} {}{}.",
                departure
                    .with_timezone(&chrono_tz::Europe::Warsaw)
                    .format("%d.%m.%Y o %H:%M"),
                if event.departure_place.is_empty() {
                    String::new()
                } else {
                    format!("z miejsca: {}", event.departure_place)
                },
                if event.location.is_empty() {
                    String::new()
                } else {
                    format!(" (kierunek: {})", event.location)
                }
            ),
            None => {
                "Trener nie ustawił jeszcze godziny wyjazdu — wypatruj powiadomienia.".to_string()
            }
        };
        let days_label = if days_before == 1 {
            "jutro".to_string()
        } else {
            format!("za {days_before} dni")
        };
        for athlete_id in entered {
            let inserted = dbq!(
                execute,
                pool & state.pool,
                r#"insert into departure_reminder_sent (event_id, athlete_id, days_before)
                   values ($1, $2, $3) on conflict do nothing"#,
                event.id,
                athlete_id,
                i32::try_from(days_before).unwrap_or(0)
            )?;
            if inserted.rows_affected() == 0 {
                continue;
            }
            notify::deliver(
                state,
                athlete_id,
                "event_departure_reminder",
                &format!("Wyjazd na zawody {days_label}: {}", event.name),
                &format!("Zawody {} ({days_label}). {when}", event_when(&event)),
                Some(EntityRef::event(event.id)),
            )
            .await?;
            sent += 1;
        }
    }
    crate::platform::record_tick(state, "departure_reminders", json!({ "sent": sent })).await;
    Ok(())
}
