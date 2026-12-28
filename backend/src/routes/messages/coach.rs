use super::*;

// ---------------------------------------------------------------------------
// Zawodnik -> trener
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
pub(super) struct PlanRequestBody {
    pub(super) date: Option<String>,
    pub(super) note: Option<String>,
}

pub(super) async fn plan_request(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<PlanRequestBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete = sender_athlete(&state, &actor).await?;
    let today = rules::warsaw_now().date_naive();
    let date = parse_date(body.date.as_deref(), today)?;
    if date != today && date != today + chrono::Duration::days(1) {
        return Err(AppError::validation(
            "Prośba o plan może dotyczyć dziś albo jutra".into(),
        ));
    }
    let note = optional_note(body.note)?;
    let mut text = format!(
        "{} prosi o plan na {}.",
        athlete.display_name,
        date.format("%Y-%m-%d")
    );
    append_note(&mut text, note.as_deref());
    let limit = crate::flags::flag_i64(&state, "antispam_plan_request").await;
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "plan_request",
        "Prośba o plan",
        &text,
        limit,
        "Dziś wysłałeś już prośbę o plan. Trener dostał powiadomienie — poczekaj na odpowiedź.",
        json!({"date": date}),
    )
    .await
}

#[derive(Deserialize)]
pub(super) struct PresenceBody {
    pub(super) present: bool,
    pub(super) date: Option<String>,
    pub(super) note: Option<String>,
}

pub(super) async fn presence(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<PresenceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete = sender_athlete(&state, &actor).await?;
    let today = rules::warsaw_now().date_naive();
    let date = parse_date(body.date.as_deref(), today)?;
    let note = optional_note(body.note)?;
    let declaration = if body.present {
        "Będę na treningu"
    } else {
        "Nie będzie mnie na treningu"
    };
    let mut text = format!(
        "{}: {} ({}).",
        athlete.display_name,
        declaration,
        date.format("%Y-%m-%d")
    );
    append_note(&mut text, note.as_deref());
    let limit = crate::flags::flag_i64(&state, "antispam_presence").await;
    let limit_message = format!("Dziś wysłałeś już {limit} zgłoszeń obecności. Poczekaj do jutra.");
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "presence",
        "Obecność na treningu",
        &text,
        limit,
        &limit_message,
        json!({"date": date, "present": body.present}),
    )
    .await
}

#[derive(Deserialize)]
pub(super) struct QuestionBody {
    pub(super) body: String,
}

pub(super) async fn question(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<QuestionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete = sender_athlete(&state, &actor).await?;
    let text = validate::trimmed(&body.body, 1, 500, "Pytanie")?;
    let text = format!("{}: {text}", athlete.display_name);
    let limit = crate::flags::flag_i64(&state, "antispam_question").await;
    let limit_message = format!("Dziś wysłałeś już {limit} pytań do trenera. Poczekaj do jutra.");
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "question",
        "Pytanie od zawodnika",
        &text,
        limit,
        &limit_message,
        json!({}),
    )
    .await
}

/// Profil zawodnika nadawcy. Własny trener (trener+zawodnik, np.
/// superadmin) jest dozwolony: zgłoszenie trafia do jego skrzynki
/// trenerskiej i na jego urządzenia, zamiast być odrzucane. Cudzy
/// trener musi mieć aktywne konto.
pub(super) async fn sender_athlete(
    state: &AppState,
    actor: &Actor,
) -> Result<AthleteRow, AppError> {
    let Some(athlete) = access::load_athlete(state, actor.id).await? else {
        return Err(AppError::validation(
            "Nie masz profilu zawodnika, więc nie możesz wysłać zgłoszenia do trenera".into(),
        ));
    };
    if athlete.coach_id != actor.id && !user_active(state, athlete.coach_id).await? {
        return Err(AppError::validation(
            "Twój trener ma nieaktywne konto — wiadomość nie została wysłana".into(),
        ));
    }
    Ok(athlete)
}

#[allow(clippy::too_many_arguments)]
pub(super) async fn send_to_coach(
    state: &AppState,
    actor: &Actor,
    athlete: &AthleteRow,
    kind: &str,
    title: &str,
    text: &str,
    daily_limit: i64,
    limit_message: &str,
    details: serde_json::Value,
) -> Result<Json<serde_json::Value>, AppError> {
    let sent_today = count_today(state, athlete.coach_id, kind, actor.id).await?;
    if sent_today >= daily_limit {
        return Err(AppError::too_many_requests(limit_message.into()));
    }
    // Nadawca = zawodnik: jeśli trener go wyciszył, powiadomienie jest
    // pomijane (notification_id = nil), a zawodnik widzi zwykłe „ok".
    let (notification_id, push) = notify::deliver_from(
        state,
        athlete.coach_id,
        kind,
        title,
        text,
        Some(EntityRef::athlete(actor.id)),
        Some(actor.id),
    )
    .await?;
    let mut audit_details = json!({
        "kind": kind,
        "athlete_id": actor.id,
        "recipient_id": athlete.coach_id,
        "recipients": 1,
    });
    if let (Some(target), Some(extra)) = (audit_details.as_object_mut(), details.as_object()) {
        target.extend(extra.clone());
    }
    access::audit(
        state,
        actor.id,
        "send",
        "message",
        Some(athlete.coach_id),
        audit_details,
    )
    .await?;
    Ok(Json(json!({
        "ok": true,
        "recipients": 1,
        "notification_id": notification_id,
        "self_coach": athlete.coach_id == actor.id,
        "push_devices": push.devices,
        "push_accepted": push.accepted,
        "push_error": push.error,
    })))
}

/// Ile powiadomień danego rodzaju od tego zawodnika trener dostał dziś
/// (doba Europe/Warsaw). Nadawcę identyfikuje encja zawodnika.
pub(super) async fn count_today(
    state: &AppState,
    coach_id: Uuid,
    kind: &str,
    athlete_id: Uuid,
) -> Result<i64, AppError> {
    let (from, to) = warsaw_day_bounds(rules::warsaw_now().date_naive());
    let count: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from notifications
           where user_id = $1 and kind = $2
             and entity_type = 'athlete' and entity_id = $3
             and created_at >= $4 and created_at < $5"#,
        coach_id,
        kind,
        athlete_id,
        from,
        to
    )?;
    Ok(count)
}

/// Początek i koniec doby warszawskiej jako instancje UTC (obsługuje DST).
pub(super) fn warsaw_day_bounds(day: NaiveDate) -> (DateTime<Utc>, DateTime<Utc>) {
    let midnight = |date: NaiveDate| {
        Warsaw
            .with_ymd_and_hms(date.year(), date.month(), date.day(), 0, 0, 0)
            .single()
            .expect("północ warszawska istnieje")
            .with_timezone(&Utc)
    };
    (midnight(day), midnight(day + chrono::Duration::days(1)))
}

// ---------------------------------------------------------------------------
// Trener -> zawodnik / grupa
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct ReminderBody {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) group_id: Option<Uuid>,
    pub(super) title: Option<String>,
    pub(super) body: String,
}

pub(super) async fn reminder(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ReminderBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    if body.athlete_id.is_none() && body.group_id.is_none() {
        return Err(AppError::validation("Wskaż zawodnika albo grupę".into()));
    }
    let title = match body.title.as_deref().map(str::trim) {
        Some(title) if !title.is_empty() => validate::trimmed(title, 1, 120, "Tytuł")?,
        _ => "Przypomnienie od trenera".to_string(),
    };
    let text = validate::trimmed(&body.body, 1, 1000, "Treść przypomnienia")?;
    let recipients = resolve_recipients(&state, &actor, body.athlete_id, body.group_id).await?;

    // Anty-spam: to samo przypomnienie (tytuł + treść) do tego samego
    // zawodnika najwyżej raz na 2 godziny; duplikaty pomijamy.
    let since = Utc::now() - chrono::Duration::hours(2);
    let mut targets = Vec::new();
    let mut skipped = 0_i64;
    for recipient in recipients {
        let duplicate: i64 = dbq!(
            scalar_one,
            pool & state.pool,
            r#"select count(*) from notifications
               where user_id = $1 and kind = 'reminder' and title = $2 and body = $3
                 and created_at >= $4"#,
            recipient,
            &title,
            &text,
            since
        )?;
        if duplicate > 0 {
            skipped += 1;
        } else {
            targets.push(recipient);
        }
    }
    let (sent, push) = send_to_athletes(&state, &targets, "reminder", &title, &text).await?;
    access::audit(
        &state,
        actor.id,
        "send",
        "message",
        body.group_id.or(body.athlete_id),
        json!({
            "kind": "reminder",
            "athlete_id": body.athlete_id,
            "group_id": body.group_id,
            "recipients": sent,
            "skipped": skipped,
        }),
    )
    .await?;
    Ok(Json(json!({
        "ok": true,
        "recipients": sent,
        "skipped": skipped,
        "push_devices": push.devices,
        "push_accepted": push.accepted,
        "push_error": push.error,
    })))
}
