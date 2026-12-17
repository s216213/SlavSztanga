use crate::error::AppError;
use crate::rules::{self, AchievementRule, AthleteSnapshot, Sex};
use crate::state::AppState;
use chrono::{NaiveDate, Timelike, Utc};
use jsonwebtoken::{Algorithm, EncodingKey, Header, encode};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::collections::HashMap;
use uuid::Uuid;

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
    /// Subskrypcje przeglądarkowe (Web Push) tego samego konta.
    pub web_devices: i64,
    pub web_accepted: i64,
    pub failed: bool,
    /// Kod błędu FCM (np. UNREGISTERED, SENDER_ID_MISMATCH) do pokazania
    /// w Dev tools — bez treści odpowiedzi i bez sekretów.
    pub error: Option<String>,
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

pub async fn notify_user(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
) -> Result<Uuid, AppError> {
    Ok(deliver(state, user_id, kind, title, body, entity).await?.0)
}

pub async fn deliver(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
) -> Result<(Uuid, PushStats), AppError> {
    deliver_app(state, user_id, kind, title, body, entity, None).await
}

/// Jak `deliver`, ale push tylko na tokeny jednej aplikacji
/// ("athlete" / "trainer") — do testu z Dev tools.
pub async fn deliver_app(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
    app: Option<&str>,
) -> Result<(Uuid, PushStats), AppError> {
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
        r#"insert into notifications (user_id, kind, title, body, entity_type, entity_id, deep_link)
           values ($1, $2, $3, $4, $5, $6, $7)
           returning id"#,
        user_id,
        kind,
        title,
        body,
        entity_type,
        entity_id,
        deep_link
    )?;
    state.ws.send(
        user_id,
        json!({
            "type": "notification",
            "id": id,
            "kind": kind,
            "title": title,
            "body": body,
            "entity_type": entity_type,
            "entity_id": entity_id,
            "deep_link": deep_link,
        }),
    );
    let stats = push_user(state, user_id, title, body, kind, entity.as_ref(), app).await?;
    Ok((id, stats))
}

/// Przelicza osiągnięcia zawodnika od zera: cofa medale, których reguła
/// nie jest już spełniona (np. po usunięciu wpisu dziennika TEST), a potem
/// przyznaje brakujące. Zwraca liczbę cofniętych osiągnięć.
pub async fn reevaluate(state: &AppState, athlete_id: Uuid) -> Result<usize, AppError> {
    let snap = load_snapshot(state, athlete_id).await?;
    let earned_rows = dbq!(
        fetch_all,
        pool & state.pool,
        AchRow,
        r#"select a.id, a.name, a.description, a.rule
           from achievements a
           join athlete_achievements aa
             on aa.achievement_id = a.id and aa.athlete_id = $1
           where a.active and a.archived_at is null"#,
        athlete_id
    )?;
    let mut revoked = 0_usize;
    for row in earned_rows {
        let Ok(rule) = serde_json::from_value::<AchievementRule>(row.rule.0.clone()) else {
            continue;
        };
        if rules::rule_met(&rule, &snap) {
            continue;
        }
        let deleted = dbq!(
            execute,
            pool & state.pool,
            "delete from athlete_achievements where athlete_id = $1 and achievement_id = $2",
            athlete_id,
            row.id
        )?;
        revoked += deleted.rows_affected() as usize;
    }
    evaluate(state, athlete_id).await?;
    Ok(revoked)
}

pub async fn evaluate(state: &AppState, athlete_id: Uuid) -> Result<Vec<Earned>, AppError> {
    let snap = load_snapshot(state, athlete_id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AchRow,
        r#"select id, name, description, rule
           from achievements
           where active and archived_at is null
             and not exists (
               select 1 from athlete_achievements aa
               where aa.achievement_id = achievements.id and aa.athlete_id = $1
             )
           order by sort_order"#,
        athlete_id
    )?;

    let coach_id: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select coach_id from athletes where user_id = $1",
        athlete_id
    )?;

    let mut earned = Vec::new();
    for row in rows {
        let Ok(rule) = serde_json::from_value::<AchievementRule>(row.rule.0.clone()) else {
            tracing::warn!(achievement = %row.id, "pominięto nieczytelną regułę");
            continue;
        };
        if !rules::rule_met(&rule, &snap) {
            continue;
        }
        let inserted = dbq!(
            execute,
            pool & state.pool,
            r#"insert into athlete_achievements (athlete_id, achievement_id)
               values ($1, $2)
               on conflict do nothing"#,
            athlete_id,
            row.id
        )?;
        if inserted.rows_affected() == 0 {
            continue;
        }
        notify_user(
            state,
            athlete_id,
            "achievement",
            "Nowe osiągnięcie",
            &row.name,
            Some(EntityRef::achievement(row.id)),
        )
        .await?;
        if let Some(coach_id) = coach_id {
            if coach_id != athlete_id {
                let name: String = dbq!(
                    scalar_opt,
                    pool & state.pool,
                    "select display_name from users where id = $1",
                    athlete_id
                )?
                .unwrap_or_else(|| "Zawodnik".into());
                notify_user(
                    state,
                    coach_id,
                    "achievement",
                    "Osiągnięcie zawodnika",
                    &format!("{name}: {}", row.name),
                    Some(EntityRef::achievement(row.id)),
                )
                .await?;
            }
        }
        earned.push(Earned {
            id: row.id,
            name: row.name,
            description: row.description,
        });
    }
    Ok(earned)
}

pub async fn load_snapshot(
    state: &AppState,
    athlete_id: Uuid,
) -> Result<AthleteSnapshot, AppError> {
    let lifts = dbq!(
        fetch_all,
        pool & state.pool,
        LiftMax,
        "select lift, max(weight_kg) as weight_kg from personal_records where athlete_id = $1 and archived_at is null group by lift",
        athlete_id
    )?;
    let mut by_lift = HashMap::new();
    for lift in lifts {
        if let Some(weight) = lift.weight_kg {
            by_lift.insert(lift.lift, weight);
        }
    }
    let session_count: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from workout_logs where athlete_id = $1",
        athlete_id
    )?;
    let marks = dbq!(
        fetch_all,
        pool & state.pool,
        MarkRow,
        "select session_date, present from attendance where athlete_id = $1",
        athlete_id
    )?;
    let mut mark_map = HashMap::new();
    for mark in marks {
        mark_map.insert(mark.session_date, mark.present);
    }
    let body: Option<f64> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select weight_kg from body_weight_entries
           where athlete_id = $1
           order by recorded_on desc
           limit 1"#,
        athlete_id
    )?;
    let sex: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select sex from users where id = $1",
        athlete_id
    )?
    .flatten();
    let snatch = by_lift.get("snatch").copied();
    let clean = by_lift.get("clean_and_jerk").copied();
    let total = match (snatch, clean) {
        (Some(a), Some(b)) => Some(rules::round2(a + b)),
        _ => by_lift.get("total").copied(),
    };
    let sinclair = match (total, body, sex.as_deref().and_then(Sex::parse)) {
        (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
        _ => None,
    };
    let today = rules::warsaw_now().date_naive();
    Ok(AthleteSnapshot {
        snatch_kg: snatch,
        clean_and_jerk_kg: clean,
        total_kg: total,
        sinclair,
        session_count,
        streak: rules::attendance_streak(today, &mark_map),
        full_week: rules::has_full_week(&mark_map),
        has_record: !by_lift.is_empty(),
    })
}

pub async fn reminder_tick(state: &AppState) -> Result<(), AppError> {
    let enabled = setting_bool(state, "reminder_enabled", true).await;
    if !enabled {
        return Ok(());
    }
    let hour = setting_i64(state, "reminder_hour", 20).await.clamp(0, 23);
    let minute = setting_i64(state, "reminder_minute", 0).await.clamp(0, 59);
    let now = rules::warsaw_now();
    let current = i64::from(now.hour()) * 60 + i64::from(now.minute());
    let scheduled = hour * 60 + minute;
    if current < scheduled || current > scheduled + 2 {
        return Ok(());
    }
    let today: NaiveDate = now.date_naive();
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        r#"select distinct a.user_id, pa.id
           from athletes a
           join plan_assignments pa on pa.athlete_id = a.user_id and pa.assigned_date = $1
             and pa.archived_at is null
           join plans p on p.id = pa.plan_id and p.archived_at is null
           where not exists (
               select 1 from workout_logs wl
               where wl.athlete_id = a.user_id and wl.session_date = $1
           )
           and not exists (
               select 1 from reminder_sent rs
               where rs.athlete_id = a.user_id and rs.session_date = $1
           )
           and not exists (
               select 1 from attendance att
               where att.athlete_id = a.user_id and att.session_date = $1 and att.present = false
           )"#,
        today
    )?;
    for (athlete_id, assignment_id) in athletes {
        notify_user(
            state,
            athlete_id,
            "reminder",
            "Brak wpisu",
            "Po dzisiejszym treningu nie ma jeszcze dziennika.",
            Some(EntityRef::plan_assignment(assignment_id, today)),
        )
        .await?;
        dbq!(
            execute,
            pool & state.pool,
            "insert into reminder_sent (athlete_id, session_date) values ($1, $2) on conflict do nothing",
            athlete_id,
            today
        )?;
    }
    Ok(())
}

pub async fn tomorrow_tick(state: &AppState) -> Result<(), AppError> {
    let now = rules::warsaw_now();
    if now.hour() < 18 {
        return Ok(());
    }
    let tomorrow = now.date_naive() + chrono::Duration::days(1);
    let label = tomorrow.format("%Y-%m-%d").to_string();
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String),
        r#"select a.user_id, pa.id, p.name
           from athletes a
           join plan_assignments pa on pa.athlete_id = a.user_id and pa.assigned_date = $1 and pa.archived_at is null
           join plans p on p.id = pa.plan_id and p.archived_at is null
           where a.plan_visibility <> 'today_only'
             and not exists (
               select 1 from notifications n
               where n.user_id = a.user_id and n.kind = 'plan_tomorrow' and n.body like $2
             )"#,
        tomorrow,
        format!("%{label}%")
    )?;
    for (athlete_id, assignment_id, plan) in rows {
        notify_user(
            state,
            athlete_id,
            "plan_tomorrow",
            "Jutrzejszy plan",
            &format!("{plan} · {label}"),
            Some(EntityRef::plan_assignment(assignment_id, tomorrow)),
        )
        .await?;
    }
    Ok(())
}

async fn setting_value(state: &AppState, key: &str) -> Option<Value> {
    dbq!(
        scalar_opt,
        pool & state.pool,
        "select value from platform_settings where key = $1",
        key
    )
    .ok()
    .flatten()
    .map(|value: sqlx::types::Json<Value>| value.0)
}

async fn setting_bool(state: &AppState, key: &str, default: bool) -> bool {
    setting_value(state, key)
        .await
        .and_then(|v| v.as_bool())
        .unwrap_or(default)
}

async fn setting_i64(state: &AppState, key: &str, default: i64) -> i64 {
    setting_value(state, key)
        .await
        .and_then(|v| v.as_i64())
        .unwrap_or(default)
}

async fn push_user(
    state: &AppState,
    user_id: Uuid,
    title: &str,
    body: &str,
    kind: &str,
    entity: Option<&EntityRef>,
    app: Option<&str>,
) -> Result<PushStats, AppError> {
    // Push wyłącznie na urządzenia odbiorcy (opcjonalnie jednej aplikacji).
    // "web" oznacza tylko przeglądarkę; brak filtra = Android + przeglądarka.
    let mut stats = PushStats {
        fcm: false,
        devices: 0,
        accepted: 0,
        web_devices: 0,
        web_accepted: 0,
        failed: false,
        error: None,
    };
    if app != Some("web") {
        let fcm = push_user_fcm(state, user_id, title, body, kind, entity, app).await?;
        stats.fcm = fcm.fcm;
        stats.devices = fcm.devices;
        stats.accepted = fcm.accepted;
        stats.failed = fcm.failed;
        stats.error = fcm.error;
    }
    if app.is_none() || app == Some("web") {
        let web = crate::webpush::push_user_web(
            state,
            user_id,
            title,
            body,
            kind,
            entity.map(|entity| entity.deep_link.as_str()),
        )
        .await;
        stats.web_devices = web.devices;
        stats.web_accepted = web.accepted;
        if web.failed {
            stats.failed = true;
        }
        if stats.accepted == 0 && stats.web_accepted == 0 && stats.error.is_none() {
            stats.error = web.error;
        }
        if stats.accepted > 0 || stats.web_accepted > 0 {
            stats.error = None;
        }
    }
    Ok(stats)
}

async fn push_user_fcm(
    state: &AppState,
    user_id: Uuid,
    title: &str,
    body: &str,
    kind: &str,
    entity: Option<&EntityRef>,
    app: Option<&str>,
) -> Result<PushStats, AppError> {
    let devices: Vec<String> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select token from device_tokens
           where user_id = $1 and platform = 'android'
             and ($2::text is null or app = $2)"#,
        user_id,
        app
    )?;
    let device_count = i64::try_from(devices.len()).unwrap_or(i64::MAX);
    let base = PushStats {
        fcm: false,
        devices: device_count,
        accepted: 0,
        web_devices: 0,
        web_accepted: 0,
        failed: false,
        error: None,
    };
    if !fcm_configured(state) {
        return Ok(PushStats {
            error: Some("FCM_NOT_CONFIGURED".into()),
            ..base
        });
    }
    let token = match fcm_access_token(state).await {
        Ok(Some(token)) => token,
        Ok(None) => {
            return Ok(PushStats {
                error: Some("FCM_NOT_CONFIGURED".into()),
                ..base
            });
        }
        Err(err) => {
            tracing::warn!(error = %err, "push FCM nie został wysłany");
            return Ok(PushStats {
                fcm: true,
                failed: true,
                error: Some("FCM_AUTH".into()),
                ..base
            });
        }
    };
    let project = clean_env_value(state.config.fcm_project_id.as_deref().unwrap_or_default());
    let mut accepted = 0i64;
    let mut failed = false;
    let mut last_error: Option<String> = None;
    for device in devices {
        let url = format!("https://fcm.googleapis.com/v1/projects/{project}/messages:send");
        let payload = json!({
            "message": {
                "token": device,
                "notification": { "title": title, "body": body },
                "data": {
                    "kind": kind,
                    "title": title,
                    "body": body,
                    "entity_type": entity.map(|e| e.entity_type).unwrap_or_default(),
                    "entity_id": entity.and_then(|e| e.entity_id).map(|id| id.to_string()).unwrap_or_default(),
                    "deep_link": entity.map(|e| e.deep_link.clone()).unwrap_or_default(),
                },
                "android": {
                    "priority": "HIGH",
                    "notification": { "channel_id": "alerts" }
                }
            }
        });
        let response = match state
            .http
            .post(url)
            .bearer_auth(&token)
            .json(&payload)
            .send()
            .await
        {
            Ok(response) => response,
            Err(err) => {
                tracing::warn!(error = %err, "push FCM nie został wysłany");
                failed = true;
                last_error = Some("FCM_NETWORK".into());
                continue;
            }
        };
        if response.status().is_success() {
            accepted += 1;
            continue;
        }
        failed = true;
        let text = response.text().await.unwrap_or_default();
        last_error = fcm_error_code(&text).or_else(|| Some("FCM_REJECTED".into()));
        if fcm_token_dead(&text) {
            dbq!(
                execute,
                pool & state.pool,
                "delete from device_tokens where token = $1",
                &device
            )?;
        } else {
            tracing::warn!(body = %text, "FCM odrzucił wiadomość");
        }
    }
    Ok(PushStats {
        fcm: true,
        accepted,
        failed,
        error: if accepted > 0 { None } else { last_error },
        ..base
    })
}

async fn fcm_access_token(state: &AppState) -> Result<Option<String>, AppError> {
    let (Some(project), Some(email), Some(key)) = (
        state.config.fcm_project_id.as_deref(),
        state.config.fcm_client_email.as_deref(),
        state.config.fcm_private_key.as_deref(),
    ) else {
        return Ok(None);
    };
    let _ = project;
    let now = Utc::now().timestamp();
    {
        let guard = state.fcm_cache.lock().await;
        if let Some((token, exp)) = guard.as_ref() {
            if *exp > now + 60 {
                return Ok(Some(token.clone()));
            }
        }
    }
    let pem = normalize_private_key(key);
    let email = clean_env_value(email);
    let claims = GoogleClaims {
        iss: &email,
        scope: "https://www.googleapis.com/auth/firebase.messaging",
        aud: "https://oauth2.googleapis.com/token",
        iat: now,
        exp: now + 3600,
    };
    let jwt = encode(
        &Header::new(Algorithm::RS256),
        &claims,
        &EncodingKey::from_rsa_pem(pem.as_bytes())
            .map_err(|err| AppError::internal(anyhow::anyhow!("{err}")))?,
    )
    .map_err(AppError::internal)?;
    let response = state
        .http
        .post("https://oauth2.googleapis.com/token")
        .form(&[
            ("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer"),
            ("assertion", jwt.as_str()),
        ])
        .send()
        .await
        .map_err(AppError::internal)?;
    if !response.status().is_success() {
        let text = response.text().await.unwrap_or_default();
        return Err(AppError::internal(anyhow::anyhow!("FCM oauth: {text}")));
    }
    let parsed: GoogleToken = response.json().await.map_err(AppError::internal)?;
    let exp = now + parsed.expires_in;
    *state.fcm_cache.lock().await = Some((parsed.access_token.clone(), exp));
    Ok(Some(parsed.access_token))
}

/// Wartości z panelu/env bywają wklejane z cudzysłowami i spacjami.
fn clean_env_value(raw: &str) -> String {
    raw.trim()
        .trim_matches('"')
        .trim_matches('\'')
        .trim()
        .to_string()
}

/// Klucz konta usługi Firebase bywa w env jako PEM z literalnymi `\n`,
/// w cudzysłowach albo jako sam base64 treści klucza. Normalizujemy do
/// PEM, bo inaczej podpis JWT pada i push kończy się FCM_AUTH.
fn normalize_private_key(raw: &str) -> String {
    let cleaned = clean_env_value(raw).replace("\\n", "\n");
    if cleaned.contains("BEGIN") {
        return cleaned;
    }
    let compact: String = cleaned.chars().filter(|c| !c.is_whitespace()).collect();
    let mut pem = String::from("-----BEGIN PRIVATE KEY-----\n");
    let mut rest = compact.as_str();
    while !rest.is_empty() {
        let take = rest.len().min(64);
        pem.push_str(&rest[..take]);
        pem.push('\n');
        rest = &rest[take..];
    }
    pem.push_str("-----END PRIVATE KEY-----\n");
    pem
}

#[derive(Serialize)]
struct GoogleClaims<'a> {
    iss: &'a str,
    scope: &'a str,
    aud: &'a str,
    iat: i64,
    exp: i64,
}

#[derive(Deserialize)]
struct GoogleToken {
    access_token: String,
    expires_in: i64,
}

#[derive(sqlx::FromRow)]
struct AchRow {
    id: Uuid,
    name: String,
    description: String,
    rule: sqlx::types::Json<Value>,
}

#[derive(sqlx::FromRow)]
struct LiftMax {
    lift: String,
    weight_kg: Option<f64>,
}

#[derive(sqlx::FromRow)]
struct MarkRow {
    session_date: NaiveDate,
    present: bool,
}

#[cfg(test)]
mod tests {
    use super::{
        EntityRef, clean_env_value, fcm_error_code, fcm_token_dead, normalize_private_key,
    };
    use chrono::NaiveDate;
    use uuid::Uuid;

    #[test]
    fn deep_links_point_at_views() {
        let date = NaiveDate::from_ymd_opt(2026, 12, 15).expect("data");
        let id = Uuid::new_v4();
        assert_eq!(
            EntityRef::plan_assignment(id, date).deep_link,
            "/today?date=2026-12-15"
        );
        assert_eq!(
            EntityRef::workout_log(id).deep_link,
            format!("/history/{id}")
        );
        assert_eq!(EntityRef::achievement(id).entity_type, "achievement");
    }

    #[test]
    fn private_key_normalization_accepts_env_variants() {
        let pem = normalize_private_key(
            "\"-----BEGIN PRIVATE KEY-----\\nABC\\n-----END PRIVATE KEY-----\"",
        );
        assert!(
            pem.starts_with("-----BEGIN PRIVATE KEY-----\nABC\n"),
            "{pem}"
        );
        let bare = normalize_private_key("QUJD");
        assert_eq!(
            bare,
            "-----BEGIN PRIVATE KEY-----\nQUJD\n-----END PRIVATE KEY-----\n"
        );
        assert_eq!(clean_env_value("  \"slav-sztanga\" "), "slav-sztanga");
    }

    #[test]
    fn only_unregistered_kills_token() {
        let dead = r#"{"error":{"code":404,"status":"UNREGISTERED"}}"#;
        let project =
            r#"{"error":{"code":404,"status":"NOT_FOUND","message":"project not found"}}"#;
        let mismatch = r#"{"error":{"code":403,"status":"SENDER_ID_MISMATCH"}}"#;
        assert!(fcm_token_dead(dead));
        assert!(!fcm_token_dead(project));
        assert!(!fcm_token_dead(mismatch));
        assert_eq!(
            fcm_error_code(mismatch).as_deref(),
            Some("SENDER_ID_MISMATCH")
        );
        assert_eq!(fcm_error_code("nie-json"), None);
    }
}
