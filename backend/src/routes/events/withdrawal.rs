use super::*;

/// POST /events/{id}/withdraw — zawodnik prosi o cofnięcie własnego
/// zgłoszenia. Zgłoszenie zostaje aktywne (status oczekujący) do decyzji
/// trenera; trener dostaje push.
pub(super) async fn request_withdrawal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let event = require_event(&state, &actor, id).await?;
    let entry = load_entry(&state, id, actor.id)
        .await?
        .ok_or(AppError::NotFound)?;
    if matches!(entry.status.as_str(), "declined" | "withdrawn") {
        return Err(AppError::validation(
            "Nie masz aktywnego zgłoszenia na to wydarzenie".into(),
        ));
    }
    if entry.snatch_kg.is_some() || entry.clean_and_jerk_kg.is_some() {
        return Err(AppError::validation(
            "Zgłoszenia z zapisanym wynikiem nie cofniesz — skontaktuj się z trenerem".into(),
        ));
    }
    if entry.withdrawal_requested_at.is_some() {
        return Err(AppError::validation(
            "Prośba o cofnięcie zgłoszenia już oczekuje na decyzję trenera".into(),
        ));
    }
    dbq!(
        execute,
        pool & state.pool,
        "update event_entries set withdrawal_requested_at = now(), updated_at = now()
         where event_id = $1 and athlete_id = $2",
        id,
        actor.id
    )?;
    access::audit(
        &state,
        actor.id,
        "withdrawal_request",
        "event_entry",
        Some(id),
        json!({}),
    )
    .await?;
    if event.coach_id != actor.id {
        notify::deliver_from(
            &state,
            event.coach_id,
            "event_confirmation",
            &format!("Cofnięcie zgłoszenia: {}", event.name),
            &format!(
                "{} prosi o cofnięcie zgłoszenia na {} ({}). Zatwierdź albo odrzuć w aplikacji.",
                actor.display_name,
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
    Ok(Json(json!({"entry": entry_json(&entry), "pending": true})))
}

#[derive(Deserialize)]
pub(super) struct WithdrawalDecisionBody {
    pub(super) approve: bool,
}

/// POST /events/{id}/entries/{athlete_id}/withdrawal-decision — trener
/// zatwierdza cofnięcie (zgłoszenie znika z listy jadących) albo odrzuca
/// (zgłoszenie zostaje); zawodnik dostaje push w obu przypadkach.
pub(super) async fn decide_withdrawal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, athlete_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<WithdrawalDecisionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    let entry = load_entry(&state, id, athlete_id)
        .await?
        .ok_or(AppError::NotFound)?;
    if entry.withdrawal_requested_at.is_none() {
        return Err(AppError::validation(
            "Ten zawodnik nie prosił o cofnięcie zgłoszenia".into(),
        ));
    }
    if body.approve {
        dbq!(
            execute,
            pool & state.pool,
            "delete from event_entries where event_id = $1 and athlete_id = $2",
            id,
            athlete_id
        )?;
    } else {
        dbq!(
            execute,
            pool & state.pool,
            "update event_entries set withdrawal_requested_at = null, updated_at = now()
             where event_id = $1 and athlete_id = $2",
            id,
            athlete_id
        )?;
    }
    access::audit(
        &state,
        actor.id,
        if body.approve {
            "withdrawal_approved"
        } else {
            "withdrawal_rejected"
        },
        "event_entry",
        Some(id),
        json!({"athlete_id": athlete_id}),
    )
    .await?;
    if athlete_id != actor.id {
        notify::deliver(
            &state,
            athlete_id,
            "event_entry",
            &format!(
                "{}: {}",
                if body.approve {
                    "Cofnięto zgłoszenie"
                } else {
                    "Zgłoszenie zostaje"
                },
                event.name
            ),
            &format!(
                "Trener {} Twoją prośbę o cofnięcie zgłoszenia na {} ({}).",
                if body.approve {
                    "zatwierdził"
                } else {
                    "odrzucił"
                },
                event.name,
                event_when(&event)
            ),
            Some(EntityRef::event(id)),
        )
        .await?;
    }
    Ok(Json(json!({"ok": true, "approved": body.approve})))
}
