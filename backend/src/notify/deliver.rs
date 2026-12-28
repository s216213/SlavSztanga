use super::*;

#[derive(Debug, Clone, Serialize)]
pub struct Earned {
    pub id: Uuid,
    pub name: String,
    pub description: String,
}

#[derive(Debug, Clone)]
pub struct PushStats {
    pub fcm: bool,
    pub devices: i64,
    pub accepted: i64,
    pub failed: bool,
    /// Kod błędu FCM (np. UNREGISTERED, SENDER_ID_MISMATCH) do pokazania
    /// w Dev tools — bez treści odpowiedzi i bez sekretów.
    pub error: Option<String>,
}

impl PushStats {
    /// Zerowe statystyki: powiadomienie pominięte (wyciszony nadawca),
    /// nic nie wyszło ani do skrzynki, ani pushem.
    pub fn zero() -> Self {
        Self {
            fcm: false,
            devices: 0,
            accepted: 0,
            failed: false,
            error: None,
        }
    }
}

/// Klasyfikacja odpowiedzi błędu FCM v1. Token kasujemy wyłącznie przy
/// UNREGISTERED (aplikacja odinstalowana / token martwy). Samo NOT_FOUND
/// potrafi oznaczać zły projekt FCM po stronie serwera — kasowanie wtedy
/// wszystkich tokenów sprawiało, że Dev tools pokazywały „2 telefony"
/// z nieświeżej listy, a wysyłka twierdziła, że konto nie ma aplikacji.
pub fn fcm_error_code(body: &str) -> Option<String> {
    let parsed: Value = serde_json::from_str(body).ok()?;
    parsed
        .get("error")?
        .get("status")?
        .as_str()
        .map(str::to_string)
}

pub fn fcm_token_dead(body: &str) -> bool {
    fcm_error_code(body).as_deref() == Some("UNREGISTERED")
}

pub fn fcm_configured(state: &AppState) -> bool {
    let filled =
        |value: &Option<String>| value.as_deref().is_some_and(|raw| !raw.trim().is_empty());
    filled(&state.config.fcm_project_id)
        && filled(&state.config.fcm_client_email)
        && filled(&state.config.fcm_private_key)
}

/// Encja, której dotyczy powiadomienie, wraz z deep linkiem do widoku.
#[derive(Debug, Clone)]
pub struct EntityRef {
    pub entity_type: &'static str,
    pub entity_id: Option<Uuid>,
    pub deep_link: String,
}

impl EntityRef {
    pub fn plan_assignment(assignment_id: Uuid, date: NaiveDate) -> Self {
        Self {
            entity_type: "plan_assignment",
            entity_id: Some(assignment_id),
            deep_link: format!("/today?date={}", date.format("%Y-%m-%d")),
        }
    }

    pub fn workout_log(log_id: Uuid) -> Self {
        Self {
            entity_type: "workout_log",
            entity_id: Some(log_id),
            deep_link: format!("/history/{log_id}"),
        }
    }

    pub fn achievement(achievement_id: Uuid) -> Self {
        Self {
            entity_type: "achievement",
            entity_id: Some(achievement_id),
            deep_link: "/achievements".into(),
        }
    }

    pub fn athlete(athlete_id: Uuid) -> Self {
        Self {
            entity_type: "athlete",
            entity_id: Some(athlete_id),
            deep_link: format!("/athletes/{athlete_id}"),
        }
    }

    pub fn event(event_id: Uuid) -> Self {
        Self {
            entity_type: "event",
            entity_id: Some(event_id),
            deep_link: format!("/events/{event_id}"),
        }
    }

    pub fn schedule(date: NaiveDate) -> Self {
        Self {
            entity_type: "schedule",
            entity_id: None,
            deep_link: format!("/today?date={}", date.format("%Y-%m-%d")),
        }
    }
}

/// Czy trener wyciszył zawodnika (`muted_athletes`): powiadomienia
/// generowane przez tego zawodnika nie trafiają do trenera.
pub async fn is_muted(
    state: &AppState,
    coach_id: Uuid,
    athlete_id: Uuid,
) -> Result<bool, AppError> {
    let count: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from muted_athletes where coach_id = $1 and athlete_id = $2",
        coach_id,
        athlete_id
    )?;
    Ok(count > 0)
}

/// Skrzynka roli dla powiadomienia danego rodzaju: konto
/// zawodnik+trener (self-coach) ma osobne powiadomienia zawodnika
/// i trenera. Do zawodnika trafia to, co dotyczy jego treningu
/// (plan, przypomnienia, wydarzenia, osiągnięcia); do trenera
/// zgłoszenia zawodników i sprawy trenerskie. Rodzaje testowe,
/// systemowe i nieznane lądują u trenera, żeby nic nie zginęło
/// w skrzynce zawodnika.
pub fn audience_for_kind(kind: &str) -> &'static str {
    match kind {
        "plan"
        | "plan_tomorrow"
        | "program"
        | "reminder"
        | "announcement"
        | "comment"
        | "achievement"
        | "event_new"
        | "event_entry"
        | "event_changed"
        | "event_cancelled"
        | "event_deadline"
        | "event_soon"
        | "event_result"
        | "event_departure"
        | "start_plan"
        | "progression"
        | "weigh_in_reminder"
        | "session_confirmation" => "athlete",
        // plan_request, presence, question, event_confirmation,
        // alert, club_record, auto_absence, weigh_in_submitted,
        // weekly_summary, test, system i wszystko nieznane.
        _ => "coach",
    }
}

/// Czy konto jest ukryte (migracja 023).
pub async fn is_hidden(state: &AppState, user_id: Uuid) -> Result<bool, AppError> {
    let hidden: Option<bool> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select hidden from users where id = $1",
        user_id
    )?;
    Ok(hidden.unwrap_or(false))
}

pub async fn notify_user(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
) -> Result<Uuid, AppError> {
    notify_user_from(state, user_id, kind, title, body, entity, None).await
}

/// Jak `notify_user`, ale z nadawcą-zawodnikiem: gdy odbiorca wyciszył
/// nadawcę, powiadomienie jest pomijane w całości (bez wpisu w skrzynce,
/// WebSocketa i FCM) i zwracane jest `Uuid::nil()`. Nadawca równy
/// odbiorcy nigdy nie jest wyciszany (własne powiadomienia dochodzą).
#[allow(clippy::too_many_arguments)]
pub async fn notify_user_from(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
    sender: Option<Uuid>,
) -> Result<Uuid, AppError> {
    Ok(
        deliver_from(state, user_id, kind, title, body, entity, sender)
            .await?
            .0,
    )
}

pub async fn deliver(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
) -> Result<(Uuid, PushStats), AppError> {
    deliver_from(state, user_id, kind, title, body, entity, None).await
}

/// Jak `deliver`, ale z nadawcą-zawodnikiem (patrz `notify_user_from`):
/// wyciszony nadawca = `(Uuid::nil(), PushStats::zero())` bez insertu,
/// WebSocketa i FCM.
#[allow(clippy::too_many_arguments)]
pub async fn deliver_from(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
    sender: Option<Uuid>,
) -> Result<(Uuid, PushStats), AppError> {
    if let Some(sender) = sender
        && sender != user_id
        && (is_muted(state, user_id, sender).await? || is_hidden(state, sender).await?)
    {
        // Ukryte konto: powiadomienia do innych wyłączone globalnie,
        // jak mute u każdego odbiorcy. Do samego ukrytego działają.
        return Ok((Uuid::nil(), PushStats::zero()));
    }
    // Zgłoszenie zawodnika do trenera (nadawca != odbiorca) zawsze
    // trafia do skrzynki trenera, także gdy kind sam w sobie jest
    // zawodniczy (np. session_confirmation, kopia achievement).
    let audience = match sender {
        Some(sender) if sender != user_id => Some("coach"),
        _ => None,
    };
    deliver_inner(state, user_id, kind, title, body, entity, None, audience).await
}

/// Jak `deliver`, ale push tylko na tokeny jednej aplikacji
/// ("athlete" / "trainer") — do testu z Dev tools. Skrzynka idzie
/// za aplikacją: test na aplikację zawodnika ląduje w skrzynce
/// zawodnika, na trenera w skrzynce trenera.
pub async fn deliver_app(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
    app: Option<&str>,
) -> Result<(Uuid, PushStats), AppError> {
    deliver_inner(state, user_id, kind, title, body, entity, app, None).await
}

#[allow(clippy::too_many_arguments)]
pub(super) async fn deliver_inner(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
    app: Option<&str>,
    audience_override: Option<&'static str>,
) -> Result<(Uuid, PushStats), AppError> {
    // Zablokowane/zarchiwizowane konto nie dostaje skrzynki ani pusha.
    let inactive: Option<bool> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select blocked or archived_at is not null from users where id = $1",
        user_id
    )?;
    if inactive != Some(false) {
        return Ok((Uuid::nil(), PushStats::zero()));
    }
    // Deep link do zawodnika ze slugiem zamiast UUID (stare UUID
    // w adresie nadal działają po stronie API).
    let mut entity = entity;
    if let Some(entity) = entity.as_mut() {
        if entity.entity_type == "athlete" {
            if let Some(athlete_id) = entity.entity_id {
                if let Ok(Some(slug)) = crate::access::ensure_athlete_slug(state, athlete_id).await
                {
                    entity.deep_link = format!("/athletes/{slug}");
                }
            }
        }
    }
    let audience = audience_override
        .or(match app {
            Some("athlete") => Some("athlete"),
            Some("trainer") => Some("coach"),
            _ => None,
        })
        .unwrap_or_else(|| audience_for_kind(kind));
    // Push tylko na aplikację właściwej roli, chyba że wywołujący
    // wskazał aplikację wprost (test z Dev tools).
    let push_app = app.or(Some(if audience == "athlete" {
        "athlete"
    } else {
        "trainer"
    }));
    let (entity_type, entity_id, deep_link) = match &entity {
        Some(entity) => (
            Some(entity.entity_type),
            entity.entity_id,
            Some(entity.deep_link.clone()),
        ),
        None => (None, None, None),
    };
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into notifications (user_id, kind, title, body, entity_type, entity_id, deep_link, audience)
           values ($1, $2, $3, $4, $5, $6, $7, $8)
           returning id"#,
        user_id,
        kind,
        title,
        body,
        entity_type,
        entity_id,
        deep_link,
        audience
    )?;
    state.ws.send(
        user_id,
        json!({
            "type": "notification",
            "id": id,
            "kind": kind,
            "audience": audience,
            "title": title,
            "body": body,
            "entity_type": entity_type,
            "entity_id": entity_id,
            "deep_link": deep_link,
        }),
    );
    let stats = push_user(state, user_id, title, body, kind, entity.as_ref(), push_app).await?;
    Ok((id, stats))
}
