//! Komunikacja trener <-> zawodnik przez powiadomienia (skrzynka + push FCM
//! przez `crate::notify::notify_user`). Nie ma osobnej tabeli wiadomości:
//! każde powiadomienie ląduje w `notifications` odbiorcy, a anty-spam
//! liczymy z tej tabeli (kind + encja zawodnika + created_at).

use crate::access::{self, AthleteRow};
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, EntityRef};
use crate::rules;
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::State,
    routing::{get, post},
};
use chrono::{DateTime, Datelike, NaiveDate, TimeZone, Utc};
use chrono_tz::Europe::Warsaw;
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/messages/plan-request", post(plan_request))
        .route("/messages/presence", post(presence))
        .route("/messages/wellbeing", post(wellbeing))
        .route("/messages/question", post(question))
        .route("/messages/reminder", post(reminder))
        .route("/messages/announcement", post(announcement))
        .route("/messages/sent", get(sent_history))
}

// ---------------------------------------------------------------------------
// Zawodnik -> trener
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
struct PlanRequestBody {
    date: Option<String>,
    note: Option<String>,
}

async fn plan_request(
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
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "plan_request",
        "Prośba o plan",
        &text,
        1,
        "Dziś wysłałeś już prośbę o plan. Trener dostał powiadomienie — poczekaj na odpowiedź.",
        json!({"date": date}),
    )
    .await
}

#[derive(Deserialize)]
struct PresenceBody {
    present: bool,
    date: Option<String>,
    note: Option<String>,
}

async fn presence(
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
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "presence",
        "Obecność na treningu",
        &text,
        3,
        "Dziś wysłałeś już 3 zgłoszenia obecności. Poczekaj do jutra.",
        json!({"date": date, "present": body.present}),
    )
    .await
}

#[derive(Deserialize)]
struct WellbeingBody {
    score: Option<i16>,
    note: Option<String>,
}

async fn wellbeing(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<WellbeingBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete = sender_athlete(&state, &actor).await?;
    if let Some(score) = body.score {
        if !(1..=5).contains(&score) {
            return Err(AppError::validation("Samopoczucie w skali 1–5".into()));
        }
    }
    let note = optional_note(body.note)?;
    if body.score.is_none() && note.is_none() {
        return Err(AppError::validation(
            "Podaj samopoczucie (1–5) albo opisz ból/zmęczenie".into(),
        ));
    }
    let mut text = match body.score {
        Some(score) => format!("{}: samopoczucie {score}/5.", athlete.display_name),
        None => format!("{}: zgłoszenie samopoczucia.", athlete.display_name),
    };
    append_note(&mut text, note.as_deref());
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "wellbeing",
        "Samopoczucie zawodnika",
        &text,
        3,
        "Dziś wysłałeś już 3 zgłoszenia samopoczucia. Poczekaj do jutra.",
        json!({"score": body.score}),
    )
    .await
}

#[derive(Deserialize)]
struct QuestionBody {
    body: String,
}

async fn question(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<QuestionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete = sender_athlete(&state, &actor).await?;
    let text = validate::trimmed(&body.body, 1, 500, "Pytanie")?;
    let text = format!("{}: {text}", athlete.display_name);
    send_to_coach(
        &state,
        &actor,
        &athlete,
        "question",
        "Pytanie od zawodnika",
        &text,
        5,
        "Dziś wysłałeś już 5 pytań do trenera. Poczekaj do jutra.",
        json!({}),
    )
    .await
}

/// Profil zawodnika nadawcy. Własny trener (trener+zawodnik, np.
/// superadmin) jest dozwolony: zgłoszenie trafia do jego skrzynki
/// trenerskiej i na jego urządzenia, zamiast być odrzucane. Cudzy
/// trener musi mieć aktywne konto.
async fn sender_athlete(state: &AppState, actor: &Actor) -> Result<AthleteRow, AppError> {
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
async fn send_to_coach(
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
    let (notification_id, push) = notify::deliver(
        state,
        athlete.coach_id,
        kind,
        title,
        text,
        Some(EntityRef::athlete(actor.id)),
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
        "web_push_devices": push.web_devices,
        "web_push_accepted": push.web_accepted,
        "push_error": push.error,
    })))
}

/// Ile powiadomień danego rodzaju od tego zawodnika trener dostał dziś
/// (doba Europe/Warsaw). Nadawcę identyfikuje encja zawodnika.
async fn count_today(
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
fn warsaw_day_bounds(day: NaiveDate) -> (DateTime<Utc>, DateTime<Utc>) {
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
struct ReminderBody {
    athlete_id: Option<Uuid>,
    group_id: Option<Uuid>,
    title: Option<String>,
    body: String,
}

async fn reminder(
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
        "web_push_devices": push.web_devices,
        "web_push_accepted": push.web_accepted,
        "push_error": push.error,
    })))
}

#[derive(Deserialize)]
struct AnnouncementBody {
    group_id: Option<Uuid>,
    title: String,
    body: String,
}

async fn announcement(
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
        "web_push_devices": push.web_devices,
        "web_push_accepted": push.web_accepted,
        "push_error": push.error,
    })))
}

/// Aktywni odbiorcy trenera: wskazany zawodnik, członkowie grupy albo
/// (ogłoszenie bez grupy) wszyscy własni zawodnicy; superadmin widzi
/// wszystkich. Nadawca nigdy nie dostaje własnej wiadomości.
async fn resolve_recipients(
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
        if !actor.is_superadmin() && owner != actor.id {
            return Err(AppError::NotFound);
        }
    }
    if let Some(athlete_id) = athlete_id {
        // Cudzy albo nieistniejący zawodnik wygląda jak brak zasobu.
        access::require_athlete(state, actor, athlete_id).await?;
    }
    let recipients: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select a.user_id from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and a.user_id <> $1
             and ($2::bool or a.coach_id = $1)
             and (($4::uuid is not null and a.user_id = $4)
                  or ($3::uuid is not null and a.group_id = $3)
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
async fn send_to_athletes(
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
        web_devices: 0,
        web_accepted: 0,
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
                push.web_devices += stats.web_devices;
                push.web_accepted += stats.web_accepted;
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
    if push.accepted > 0 || push.web_accepted > 0 {
        push.error = None;
    }
    Ok((sent, push))
}

// ---------------------------------------------------------------------------
// Pomocnicze
// ---------------------------------------------------------------------------

async fn user_active(state: &AppState, user_id: Uuid) -> Result<bool, AppError> {
    let active: Option<bool> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select blocked = false and archived_at is null from users where id = $1",
        user_id
    )?;
    Ok(active.unwrap_or(false))
}

fn parse_date(raw: Option<&str>, default: NaiveDate) -> Result<NaiveDate, AppError> {
    match raw.map(str::trim).filter(|value| !value.is_empty()) {
        Some(value) => validate::date(value),
        None => Ok(default),
    }
}

fn optional_note(raw: Option<String>) -> Result<Option<String>, AppError> {
    match raw {
        Some(note) => {
            let note = validate::trimmed(&note, 0, 500, "Notatka")?;
            Ok((!note.is_empty()).then_some(note))
        }
        None => Ok(None),
    }
}

fn append_note(text: &mut String, note: Option<&str>) {
    if let Some(note) = note {
        text.push(' ');
        text.push_str(note);
    }
}

/// Historia wysyłek zalogowanego trenera (z audytu, bez treści wiadomości).
async fn sent_history(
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
    use super::warsaw_day_bounds;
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
