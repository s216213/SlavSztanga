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
