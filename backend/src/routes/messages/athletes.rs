use super::*;

#[derive(Deserialize)]
pub(super) struct AnnouncementBody {
    pub(super) group_id: Option<Uuid>,
    pub(super) title: String,
    pub(super) body: String,
}

pub(super) async fn announcement(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<AnnouncementBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    let title = validate::trimmed(&body.title, 1, 120, "Tytuł")?;
    let text = validate::trimmed(&body.body, 1, 1000, "Treść ogłoszenia")?;
    let recipients = resolve_recipients(&state, &actor, None, body.group_id).await?;
    let (sent, push) = send_to_athletes(&state, &recipients, "announcement", &title, &text).await?;
    access::audit(
        &state,
        actor.id,
        "send",
        "message",
        body.group_id,
        json!({
            "kind": "announcement",
            "group_id": body.group_id,
            "recipients": sent,
        }),
    )
    .await?;
    Ok(Json(json!({
        "ok": true,
        "recipients": sent,
        "push_devices": push.devices,
        "push_accepted": push.accepted,
        "push_error": push.error,
    })))
}

/// Aktywni odbiorcy trenera: wskazany zawodnik, członkowie grupy albo
/// (ogłoszenie bez grupy) wszyscy własni zawodnicy; superadmin widzi
/// wszystkich. Nadawca nigdy nie dostaje własnej wiadomości.
pub(super) async fn resolve_recipients(
    state: &AppState,
    actor: &Actor,
    athlete_id: Option<Uuid>,
    group_id: Option<Uuid>,
) -> Result<Vec<Uuid>, AppError> {
    if let Some(group_id) = group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from groups where id = $1",
            group_id
        )?;
        let Some(owner) = owner else {
            return Err(AppError::NotFound);
        };
        if !actor.can_manage_coach(owner) {
            return Err(AppError::NotFound);
        }
    }
    if let Some(athlete_id) = athlete_id {
        // Bezpośrednia wiadomość DO ukrytego konta działa, choć konto
        // nie widnieje na listach ani w historii dla innych.
        let athlete = access::load_athlete(state, athlete_id)
            .await?
            .ok_or(AppError::NotFound)?;
        if !actor.can_manage_coach(athlete.coach_id) && !actor.is_club_admin(athlete.club_id) {
            return Err(AppError::NotFound);
        }
    }
    let recipients: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select a.user_id from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null and (u.hidden = false or a.user_id = $4)
             and a.user_id <> $1
             and ($2::bool or a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and (($4::uuid is not null and a.user_id = $4)
                  or ($3::uuid is not null and (a.group_id = $3
                      or exists (select 1 from athlete_groups ag
                                 where ag.athlete_id = a.user_id and ag.group_id = $3)))
                  or ($3::uuid is null and $4::uuid is null))
           order by u.display_name"#,
        actor.id,
        actor.is_superadmin(),
        group_id,
        athlete_id
    )?;
    if recipients.is_empty() {
        return Err(AppError::validation(
            "Brak aktywnych odbiorców tej wiadomości".into(),
        ));
    }
    Ok(recipients)
}

/// Wysyła do każdego odbiorcy osobno; błąd jednego nie blokuje reszty
/// (jak przy przypisywaniu planu), ale gdy nie wyszło nic — zgłaszamy błąd.
pub(super) async fn send_to_athletes(
    state: &AppState,
    recipients: &[Uuid],
    kind: &str,
    title: &str,
    text: &str,
) -> Result<(i64, notify::PushStats), AppError> {
    let today = rules::warsaw_now().date_naive();
    let mut sent = 0_i64;
    let mut push = notify::PushStats {
        fcm: false,
        devices: 0,
        accepted: 0,
        failed: false,
        error: None,
    };
    let mut first_error: Option<AppError> = None;
    for recipient in recipients {
        match notify::deliver(
            state,
            *recipient,
            kind,
            title,
            text,
            Some(EntityRef::schedule(today)),
        )
        .await
        {
            Ok((_, stats)) => {
                sent += 1;
                push.fcm |= stats.fcm;
                push.devices += stats.devices;
                push.accepted += stats.accepted;
                push.failed |= stats.failed;
                if push.error.is_none() {
                    push.error = stats.error;
                }
            }
            Err(err) => {
                tracing::warn!(error = %err, recipient = %recipient, "wiadomość nie wyszła");
                if first_error.is_none() {
                    first_error = Some(err);
                }
            }
        }
    }
    if sent == 0 {
        if let Some(err) = first_error {
            return Err(err);
        }
    }
    if push.accepted > 0 {
        push.error = None;
    }
    Ok((sent, push))
}

// ---------------------------------------------------------------------------
// Pomocnicze
// ---------------------------------------------------------------------------

pub(super) async fn user_active(state: &AppState, user_id: Uuid) -> Result<bool, AppError> {
    let active: Option<bool> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select blocked = false and archived_at is null from users where id = $1",
        user_id
    )?;
    Ok(active.unwrap_or(false))
}

pub(super) fn parse_date(raw: Option<&str>, default: NaiveDate) -> Result<NaiveDate, AppError> {
    match raw.map(str::trim).filter(|value| !value.is_empty()) {
        Some(value) => validate::date(value),
        None => Ok(default),
    }
}

pub(super) fn optional_note(raw: Option<String>) -> Result<Option<String>, AppError> {
    match raw {
        Some(note) => {
            let note = validate::trimmed(&note, 0, 500, "Notatka")?;
            Ok((!note.is_empty()).then_some(note))
        }
        None => Ok(None),
    }
}

pub(super) fn append_note(text: &mut String, note: Option<&str>) {
    if let Some(note) = note {
        text.push(' ');
        text.push_str(note);
    }
}

/// Historia wysyłek zalogowanego trenera (z audytu, bez treści wiadomości).
pub(super) async fn sent_history(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Option<Uuid>,
            sqlx::types::Json<serde_json::Value>,
            chrono::DateTime<Utc>
        ),
        r#"select id, entity_id, details, created_at from audit_log
           where actor_id = $1 and action = 'send' and entity = 'message'
           order by created_at desc limit 50"#,
        actor.id
    )?;
    Ok(Json(json!({
        "sent": rows.into_iter().map(|(id, entity_id, details, created_at)| json!({
            "id": id,
            "entity_id": entity_id,
            "details": details.0,
            "created_at": created_at,
        })).collect::<Vec<_>>()
    })))
}

#[cfg(test)]
mod tests {
    use super::super::warsaw_day_bounds;
    use chrono::NaiveDate;

    #[test]
    fn warsaw_day_bounds_handle_dst() {
        // Zima (CET, UTC+1): północ warszawska = 23:00 UTC dnia poprzedniego.
        let winter = NaiveDate::from_ymd_opt(2026, 12, 16).expect("data");
        let (from, to) = warsaw_day_bounds(winter);
        assert_eq!(from.to_rfc3339(), "2026-12-15T23:00:00+00:00");
        assert_eq!(to.to_rfc3339(), "2026-12-16T23:00:00+00:00");
        // Dzień zmiany czasu na letni jest o godzinę krótszy.
        let dst = NaiveDate::from_ymd_opt(2026, 3, 29).expect("data");
        let (from, to) = warsaw_day_bounds(dst);
        assert_eq!((to - from).num_hours(), 23);
    }
}
