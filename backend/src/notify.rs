use crate::error::AppError;
use crate::rules::{self, AchievementRule, AthleteSnapshot, Sex};
use crate::state::AppState;
use chrono::{Datelike, Duration, NaiveDate, Timelike, Utc, Weekday};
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
        | "start_plan"
        | "progression"
        | "session_confirmation" => "athlete",
        // plan_request, presence, wellbeing, question,
        // event_confirmation, readiness_alert, alert, club_record,
        // weekly_summary, test, system i wszystko nieznane.
        _ => "coach",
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
        && is_muted(state, user_id, sender).await?
    {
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
async fn deliver_inner(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    title: &str,
    body: &str,
    entity: Option<EntityRef>,
    app: Option<&str>,
    audience_override: Option<&'static str>,
) -> Result<(Uuid, PushStats), AppError> {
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
                // Kopia dla trenera: nadawca = zawodnik, więc ląduje
                // w skrzynce trenera i respektuje wyciszenie.
                notify_user_from(
                    state,
                    coach_id,
                    "achievement",
                    "Osiągnięcie zawodnika",
                    &format!("{name}: {}", row.name),
                    Some(EntityRef::achievement(row.id)),
                    Some(athlete_id),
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

/// Czy wynik Sinclaira jest najlepszy w klubie. Brak innego wyniku
/// (jedyny sklasyfikowany zawodnik klubu) też jest prowadzeniem;
/// remis nie jest pobiciem rekordu.
fn is_club_leader(sinclair: f64, best_other: Option<f64>) -> bool {
    best_other.is_none_or(|other| sinclair > other + 1e-9)
}

/// Klucz deduplikacji powiadomień o rekordzie klubu: punkty Sinclaira
/// zaokrąglone do setnych (kolumna `sinclair_x100`).
fn sinclair_x100(sinclair: f64) -> i64 {
    (sinclair * 100.0).round() as i64
}

fn fmt_points(value: f64) -> String {
    format!("{value:.2}").replace('.', ",")
}

/// Sprawdza, czy zawodnik ma najlepszy wynik Sinclaira w swoim klubie
/// (dwubój z najlepszego rwania i podrzutu, najnowsza masa ciała, płeć).
/// Jeśli tak i ten wynik nie był jeszcze ogłaszany (dedup w
/// `club_sinclair_notifications`), wysyła powiadomienie `club_record`
/// do wszystkich członków klubu (skrzynka + FCM przez
/// `notify_user_from` z nadawcą-zawodnikiem, więc członkowie, którzy go
/// wyciszyli, nie dostają powiadomienia; sam zawodnik dostaje je zawsze).
///
/// Wywoływane po zapisie rekordu rwania/podrzutu; błąd sprawdzenia nie
/// może wywalać zapisu rekordu, więc wywołujący loguje błąd i idzie dalej.
pub async fn club_record_check(state: &AppState, athlete_id: Uuid) -> Result<(), AppError> {
    let Some((club_id, display_name, _sex)) = dbq!(
        fetch_optional,
        pool & state.pool,
        (Option<Uuid>, String, Option<String>),
        r#"select a.club_id, u.display_name, u.sex
           from athletes a
           join users u on u.id = a.user_id
           where a.user_id = $1"#,
        athlete_id
    )?
    else {
        return Ok(());
    };
    let Some(club_id) = club_id else {
        return Ok(());
    };

    // Wszyscy zawodnicy klubu + ich najlepsze rwanie/podrzut i najnowsza
    // masa w trzech zapytaniach zbiorczych (jak ranking), bez N+1.
    let club_athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Option<String>),
        r#"select a.user_id, u.sex
           from athletes a
           join users u on u.id = a.user_id
           where a.club_id = $1"#,
        club_id
    )?;
    let pr_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           where a.club_id = $1 and pr.archived_at is null
             and pr.lift in ('snatch', 'clean_and_jerk')
           group by pr.athlete_id, pr.lift"#,
        club_id
    )?;
    let mut prs_by_athlete: HashMap<Uuid, HashMap<String, f64>> = HashMap::new();
    for (owner, lift, weight) in pr_rows {
        if let Some(weight) = weight {
            prs_by_athlete
                .entry(owner)
                .or_default()
                .insert(lift, weight);
        }
    }
    let body_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, f64),
        r#"select bw.athlete_id, bw.weight_kg
           from body_weight_entries bw
           join athletes a on a.user_id = bw.athlete_id
           where a.club_id = $1
           order by bw.athlete_id, bw.recorded_on desc, bw.created_at desc"#,
        club_id
    )?;
    let mut body_by_athlete: HashMap<Uuid, f64> = HashMap::new();
    for (owner, weight) in body_rows {
        // Pierwszy wpis per zawodnik = najnowszy (sortowanie malejące).
        body_by_athlete.entry(owner).or_insert(weight);
    }

    let sinclair_of = |owner: Uuid, sex: Option<&str>| -> Option<f64> {
        let prs = prs_by_athlete.get(&owner)?;
        let total = rules::round2(prs.get("snatch")? + prs.get("clean_and_jerk")?);
        let body = body_by_athlete.get(&owner).copied()?;
        let sex = sex.and_then(Sex::parse)?;
        Some(rules::sinclair_total(total, body, sex))
    };

    let Some(sinclair) = club_athletes
        .iter()
        .find(|(owner, _)| *owner == athlete_id)
        .and_then(|(_, sex)| sinclair_of(athlete_id, sex.as_deref()))
    else {
        // Brak rwania, podrzutu, masy albo płci — Sinclair niepoliczalny.
        return Ok(());
    };
    let best_other = club_athletes
        .iter()
        .filter(|(owner, _)| *owner != athlete_id)
        .filter_map(|(owner, sex)| sinclair_of(*owner, sex.as_deref()))
        .fold(None::<f64>, |best, value| {
            Some(best.map_or(value, |current| current.max(value)))
        });
    if !is_club_leader(sinclair, best_other) {
        return Ok(());
    }

    // Dedup przed wysyłką: ten sam wynik ogłaszamy tylko raz, nawet gdy
    // kolejne zapisy rekordu znów przejdą przez to sprawdzenie.
    let inserted = dbq!(
        execute,
        pool & state.pool,
        r#"insert into club_sinclair_notifications (club_id, athlete_id, sinclair_x100)
           values ($1, $2, $3)
           on conflict do nothing"#,
        club_id,
        athlete_id,
        sinclair_x100(sinclair)
    )?;
    if inserted.rows_affected() == 0 {
        return Ok(());
    }

    let recipients: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select user_id from club_members where club_id = $1 order by user_id",
        club_id
    )?;
    let title = "Nowy rekord klubu";
    let body = format!(
        "{display_name} ma najlepszy wynik Sinclaira w klubie: {} pkt.",
        fmt_points(sinclair)
    );
    for user_id in recipients {
        // Sam zawodnik dostaje powiadomienie normalnie; pozostali
        // członkowie klubu tylko, jeśli nie wyciszyli tego zawodnika.
        let sender = (user_id != athlete_id).then_some(athlete_id);
        // Błąd jednego odbiorcy nie blokuje powiadomień do reszty klubu.
        if let Err(err) = notify_user_from(
            state,
            user_id,
            "club_record",
            title,
            &body,
            Some(EntityRef::athlete(athlete_id)),
            sender,
        )
        .await
        {
            tracing::warn!(
                error = %err,
                user_id = %user_id,
                "powiadomienie o rekordzie klubu nie wyszło"
            );
        }
    }
    Ok(())
}

/// Poniedziałek poprzedniego tygodnia, jeśli tick ma działać: poniedziałek
/// od 7:00 czasu warszawskiego. W pozostałe dni/godziny `None`.
fn previous_week_start(now: chrono::DateTime<chrono_tz::Tz>) -> Option<NaiveDate> {
    if now.weekday() != Weekday::Mon || now.hour() < 7 {
        return None;
    }
    Some(now.date_naive() - Duration::days(7))
}

/// W poniedziałek od 7:00 (Europe/Warsaw) generuje dla każdego trenera
/// z zawodnikami podsumowanie poprzedniego tygodnia (pon–nd) i wysyła je
/// powiadomieniem `weekly_summary`. Wiersz w `weekly_summaries` jest
/// dedupem: tick chodzi co 30 s przez cały poniedziałek, ale podsumowanie
/// powstaje i wychodzi tylko raz.
pub async fn weekly_summary_tick(state: &AppState) -> Result<(), AppError> {
    let Some(week_start) = previous_week_start(rules::warsaw_now()) else {
        return Ok(());
    };
    let week_end = week_start + Duration::days(6);
    let coach_ids: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select distinct coach_id from athletes order by coach_id"
    )?;
    for coach_id in coach_ids {
        // Błąd jednego trenera nie blokuje podsumowań pozostałych.
        if let Err(err) = weekly_summary_for_coach(state, coach_id, week_start, week_end).await {
            tracing::error!(
                error = %err,
                coach_id = %coach_id,
                "podsumowanie tygodniowe trenera nie powstało"
            );
        }
    }
    Ok(())
}

async fn weekly_summary_for_coach(
    state: &AppState,
    coach_id: Uuid,
    week_start: NaiveDate,
    week_end: NaiveDate,
) -> Result<(), AppError> {
    // Szybki dedup: nie generujemy treści co 30 s przez cały poniedziałek.
    // Właściwą gwarancją przy wyścigu jest insert ... on conflict poniżej.
    let existing: Option<i32> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select 1 from weekly_summaries where coach_id = $1 and week_start = $2",
        coach_id,
        week_start
    )?;
    if existing.is_some() {
        return Ok(());
    }

    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select a.user_id, u.display_name
           from athletes a
           join users u on u.id = a.user_id
           where a.coach_id = $1
           order by u.display_name, a.user_id"#,
        coach_id
    )?;
    if athletes.is_empty() {
        return Ok(());
    }
    let names: HashMap<Uuid, String> = athletes.iter().cloned().collect();

    let log_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, i64),
        r#"select wl.athlete_id, count(*)
           from workout_logs wl
           join athletes a on a.user_id = wl.athlete_id
           where a.coach_id = $1 and wl.session_date between $2 and $3
           group by wl.athlete_id"#,
        coach_id,
        week_start,
        week_end
    )?;
    let logs_by_athlete: HashMap<Uuid, i64> = log_rows.into_iter().collect();

    let absence_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, i64),
        r#"select att.athlete_id, count(*)
           from attendance att
           join athletes a on a.user_id = att.athlete_id
           where a.coach_id = $1 and att.present = false
             and att.session_date between $2 and $3
           group by att.athlete_id"#,
        coach_id,
        week_start,
        week_end
    )?;
    let absences_by_athlete: HashMap<Uuid, i64> = absence_rows.into_iter().collect();

    let readiness_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, i16, i16, i32),
        r#"select rc.athlete_id, rc.pain, rc.fatigue, rc.score
           from readiness_checkins rc
           join athletes a on a.user_id = rc.athlete_id
           where a.coach_id = $1 and rc.checkin_date between $2 and $3"#,
        coach_id,
        week_start,
        week_end
    )?;

    // Nowe rekordy tygodnia: wpis z personal_records liczy się tylko, gdy
    // pobił najlepszy wynik sprzed tygodnia (ręczny wpis historyczny
    // słabszy od rekordu nie jest nowym rekordem). Baseline = max sprzed
    // tygodnia, potem rekordy tygodnia w kolejności chronologicznej.
    let baseline_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           where a.coach_id = $1 and pr.archived_at is null
             and pr.achieved_on < $2
           group by pr.athlete_id, pr.lift"#,
        coach_id,
        week_start
    )?;
    let mut best_by_lift: HashMap<(Uuid, String), f64> = HashMap::new();
    for (owner, lift, weight) in baseline_rows {
        if let Some(weight) = weight {
            best_by_lift.insert((owner, lift), weight);
        }
    }
    let week_records = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, f64, NaiveDate),
        r#"select pr.athlete_id, pr.lift, pr.weight_kg, pr.achieved_on
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           where a.coach_id = $1 and pr.archived_at is null
             and pr.achieved_on between $2 and $3
           order by pr.achieved_on, pr.created_at, pr.id"#,
        coach_id,
        week_start,
        week_end
    )?;
    let mut new_records: Vec<(String, String, f64)> = Vec::new();
    for (owner, lift, weight, _achieved_on) in week_records {
        let key = (owner, lift.clone());
        let previous = best_by_lift.get(&key).copied();
        if previous.is_none_or(|best| weight > best + 0.001) {
            if let Some(name) = names.get(&owner) {
                new_records.push((name.clone(), lift, weight));
            }
        }
        let entry = best_by_lift.entry(key).or_insert(weight);
        *entry = entry.max(weight);
    }

    let mut trained: Vec<(String, i64)> = Vec::new();
    let mut not_trained: Vec<String> = Vec::new();
    let mut absences: Vec<(String, i64)> = Vec::new();
    for (athlete_id, name) in &athletes {
        match logs_by_athlete.get(athlete_id).copied().unwrap_or(0) {
            0 => not_trained.push(name.clone()),
            count => trained.push((name.clone(), count)),
        }
        if let Some(count) = absences_by_athlete.get(athlete_id).copied() {
            if count > 0 {
                absences.push((name.clone(), count));
            }
        }
    }

    let readiness_count = i64::try_from(readiness_rows.len()).unwrap_or(i64::MAX);
    let readiness_avg = if readiness_rows.is_empty() {
        None
    } else {
        let sum: i64 = readiness_rows.iter().map(|row| i64::from(row.3)).sum();
        Some(sum as f64 / readiness_rows.len() as f64)
    };
    // Alert gotowości: ból albo zmęczenie >= 4 w którymkolwiek check-inie
    // tygodnia; pokazujemy maksima z tygodnia.
    let mut readiness_by_athlete: HashMap<Uuid, (i16, i16, bool)> = HashMap::new();
    for (owner, pain, fatigue, _score) in &readiness_rows {
        let entry = readiness_by_athlete.entry(*owner).or_insert((0, 0, false));
        entry.0 = entry.0.max(*pain);
        entry.1 = entry.1.max(*fatigue);
        entry.2 = entry.2 || *pain >= 4 || *fatigue >= 4;
    }
    let readiness_alerts: Vec<(String, i16, i16)> = athletes
        .iter()
        .filter_map(|(athlete_id, name)| {
            let (pain, fatigue, alert) = readiness_by_athlete.get(athlete_id).copied()?;
            alert.then(|| (name.clone(), pain, fatigue))
        })
        .collect();

    let summary = format_weekly_summary(&WeeklySummaryData {
        week_start,
        week_end,
        trained,
        not_trained,
        absences,
        readiness_avg,
        readiness_count,
        readiness_alerts,
        new_records,
    });

    let inserted = dbq!(
        execute,
        pool & state.pool,
        r#"insert into weekly_summaries (coach_id, week_start, summary)
           values ($1, $2, $3)
           on conflict do nothing"#,
        coach_id,
        week_start,
        &summary
    )?;
    if inserted.rows_affected() == 0 {
        return Ok(());
    }
    notify_user(
        state,
        coach_id,
        "weekly_summary",
        "Podsumowanie poprzedniego tygodnia",
        &summary,
        None,
    )
    .await?;
    Ok(())
}

struct WeeklySummaryData {
    week_start: NaiveDate,
    week_end: NaiveDate,
    trained: Vec<(String, i64)>,
    not_trained: Vec<String>,
    absences: Vec<(String, i64)>,
    readiness_avg: Option<f64>,
    readiness_count: i64,
    readiness_alerts: Vec<(String, i16, i16)>,
    /// (zawodnik, lift, kg)
    new_records: Vec<(String, String, f64)>,
}

fn lift_label_pl(lift: &str) -> &'static str {
    match lift {
        "snatch" => "rwanie",
        "clean_and_jerk" => "podrzut",
        "total" => "dwubój",
        "back_squat" => "przysiad tylny",
        "front_squat" => "przysiad przedni",
        "deadlift" => "martwy ciąg",
        _ => "rekord",
    }
}

fn fmt_kg_trim(value: f64) -> String {
    let text = format!("{value:.2}");
    let text = text.trim_end_matches('0').trim_end_matches('.');
    text.replace('.', ",")
}

/// Polska odmiana: 1 trening, 2–4 treningi, 5+ treningów (z wyjątkami
/// 12–14, 22–24 itd. wg reguły dziesiątek).
fn plural_pl(count: i64, one: &str, few: &str, many: &str) -> String {
    let form = if count == 1 {
        one
    } else if (2..=4).contains(&(count % 10)) && !(12..=14).contains(&(count % 100)) {
        few
    } else {
        many
    };
    format!("{count} {form}")
}

fn format_weekly_summary(data: &WeeklySummaryData) -> String {
    let mut lines = vec![format!(
        "Podsumowanie tygodnia {}–{}",
        data.week_start.format("%d.%m.%Y"),
        data.week_end.format("%d.%m.%Y")
    )];
    if data.trained.is_empty() {
        lines.push("Trenowali: nikt nie zapisał treningu.".into());
    } else {
        let trained: Vec<String> = data
            .trained
            .iter()
            .map(|(name, count)| {
                format!(
                    "{name} ({})",
                    plural_pl(*count, "trening", "treningi", "treningów")
                )
            })
            .collect();
        lines.push(format!("Trenowali: {}.", trained.join(", ")));
    }
    if !data.not_trained.is_empty() {
        lines.push(format!(
            "Bez zapisanego treningu: {}.",
            data.not_trained.join(", ")
        ));
    }
    if data.absences.is_empty() {
        lines.push("Opuszczenia: brak oznaczonych nieobecności.".into());
    } else {
        let absences: Vec<String> = data
            .absences
            .iter()
            .map(|(name, count)| format!("{name} ({count})"))
            .collect();
        lines.push(format!("Opuszczenia: {}.", absences.join(", ")));
    }
    match data.readiness_avg {
        None => lines.push("Gotowość: brak check-inów.".into()),
        Some(avg) => {
            let mut line = format!(
                "Gotowość: średni wynik {}/100 ({}).",
                format!("{avg:.1}").replace('.', ","),
                plural_pl(data.readiness_count, "check-in", "check-iny", "check-inów")
            );
            if data.readiness_alerts.is_empty() {
                line.push_str(" Bez alertów bólu i zmęczenia.");
            } else {
                let alerts: Vec<String> = data
                    .readiness_alerts
                    .iter()
                    .map(|(name, pain, fatigue)| {
                        format!("{name} (ból maks. {pain}/5, zmęczenie maks. {fatigue}/5)")
                    })
                    .collect();
                line.push_str(&format!(" Uwaga na ból/zmęczenie: {}.", alerts.join(", ")));
            }
            lines.push(line);
        }
    }
    if data.new_records.is_empty() {
        lines.push("Nowe rekordy: brak.".into());
    } else {
        let records: Vec<String> = data
            .new_records
            .iter()
            .map(|(name, lift, weight)| {
                format!(
                    "{name} – {} {} kg",
                    lift_label_pl(lift),
                    fmt_kg_trim(*weight)
                )
            })
            .collect();
        lines.push(format!("Nowe rekordy: {}.", records.join(", ")));
    }
    lines.join("\n")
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
    // Push wyłącznie FCM na urządzenia Android odbiorcy
    // (opcjonalnie jednej aplikacji: "athlete" / "trainer").
    // Web dostaje powiadomienie skrzynką i WebSocketem z `deliver`.
    push_user_fcm(state, user_id, title, body, kind, entity, app).await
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
        EntityRef, WeeklySummaryData, audience_for_kind, clean_env_value, club_record_check,
        fcm_error_code, fcm_token_dead, format_weekly_summary, is_club_leader,
        normalize_private_key, previous_week_start, sinclair_x100, weekly_summary_for_coach,
    };
    use crate::rules::at_warsaw;
    use chrono::NaiveDate;
    use uuid::Uuid;

    #[test]
    fn audience_classifies_kinds_by_role() {
        for kind in [
            "plan",
            "plan_tomorrow",
            "program",
            "reminder",
            "announcement",
            "comment",
            "achievement",
            "event_new",
            "event_entry",
            "event_changed",
            "event_cancelled",
            "event_deadline",
            "event_soon",
            "event_result",
            "start_plan",
            "progression",
            "session_confirmation",
        ] {
            assert_eq!(audience_for_kind(kind), "athlete", "{kind}");
        }
        for kind in [
            "plan_request",
            "presence",
            "wellbeing",
            "question",
            "event_confirmation",
            "readiness_alert",
            "alert",
            "club_record",
            "weekly_summary",
            "test",
            "system",
            "nieznany_kind",
        ] {
            assert_eq!(audience_for_kind(kind), "coach", "{kind}");
        }
    }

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

    #[test]
    fn club_leader_must_beat_best_other() {
        assert!(is_club_leader(280.5, Some(280.4)));
        assert!(!is_club_leader(280.5, Some(280.5)));
        assert!(!is_club_leader(280.5, Some(281.0)));
        // Jedyny sklasyfikowany zawodnik klubu prowadzi.
        assert!(is_club_leader(280.5, None));
        assert_eq!(sinclair_x100(280.504), 28050);
        assert_eq!(sinclair_x100(280.505), 28051);
    }

    #[test]
    fn weekly_summary_runs_monday_from_seven_warsaw() {
        // 2026-12-21 to poniedziałek, 2026-12-22 wtorek.
        assert_eq!(previous_week_start(at_warsaw(2026, 12, 21, 6, 59)), None);
        assert_eq!(
            previous_week_start(at_warsaw(2026, 12, 21, 7, 0)),
            NaiveDate::from_ymd_opt(2026, 12, 14)
        );
        assert_eq!(
            previous_week_start(at_warsaw(2026, 12, 21, 23, 30)),
            NaiveDate::from_ymd_opt(2026, 12, 14)
        );
        assert_eq!(previous_week_start(at_warsaw(2026, 12, 22, 7, 0)), None);
    }

    #[test]
    fn weekly_summary_text_is_polish_and_complete() {
        let summary = format_weekly_summary(&WeeklySummaryData {
            week_start: NaiveDate::from_ymd_opt(2026, 12, 14).expect("data"),
            week_end: NaiveDate::from_ymd_opt(2026, 12, 20).expect("data"),
            trained: vec![("Jan Kowalski".into(), 3), ("Anna Nowak".into(), 1)],
            not_trained: vec!["Piotr Zieliński".into()],
            absences: vec![("Anna Nowak".into(), 1)],
            readiness_avg: Some(72.5),
            readiness_count: 4,
            readiness_alerts: vec![("Jan Kowalski".into(), 4, 5)],
            new_records: vec![
                ("Jan Kowalski".into(), "snatch".into(), 84.0),
                ("Anna Nowak".into(), "clean_and_jerk".into(), 62.5),
            ],
        });
        assert!(
            summary.contains("Podsumowanie tygodnia 14.12.2026–20.12.2026"),
            "{summary}"
        );
        assert!(summary.contains("Jan Kowalski (3 treningi)"), "{summary}");
        assert!(summary.contains("Anna Nowak (1 trening)"), "{summary}");
        assert!(
            summary.contains("Bez zapisanego treningu: Piotr Zieliński."),
            "{summary}"
        );
        assert!(
            summary.contains("Opuszczenia: Anna Nowak (1)."),
            "{summary}"
        );
        assert!(
            summary.contains("średni wynik 72,5/100 (4 check-iny)"),
            "{summary}"
        );
        assert!(
            summary.contains("Jan Kowalski (ból maks. 4/5, zmęczenie maks. 5/5)"),
            "{summary}"
        );
        assert!(summary.contains("rwanie 84 kg"), "{summary}");
        assert!(summary.contains("podrzut 62,5 kg"), "{summary}");

        let empty = format_weekly_summary(&WeeklySummaryData {
            week_start: NaiveDate::from_ymd_opt(2026, 12, 14).expect("data"),
            week_end: NaiveDate::from_ymd_opt(2026, 12, 20).expect("data"),
            trained: Vec::new(),
            not_trained: Vec::new(),
            absences: Vec::new(),
            readiness_avg: None,
            readiness_count: 0,
            readiness_alerts: Vec::new(),
            new_records: Vec::new(),
        });
        assert!(empty.contains("nikt nie zapisał treningu"), "{empty}");
        assert!(empty.contains("brak oznaczonych nieobecności"), "{empty}");
        assert!(empty.contains("brak check-inów"), "{empty}");
        assert!(empty.contains("Nowe rekordy: brak."), "{empty}");
    }

    /// Rekord klubu (dedup, wszyscy członkowie) i podsumowanie tygodniowe
    /// (treść + dedup) na świeżej bazie SQLite z kontami TEST z seeda.
    #[tokio::test]
    async fn club_record_and_weekly_summary_flow_sqlite() {
        let dir = std::env::temp_dir().join(format!("slavsztanga-notify-{}", Uuid::new_v4()));
        std::fs::create_dir_all(&dir).expect("katalog testu");
        let db_path = dir.join("notify.sqlite");
        let config =
            crate::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
        let (state, _app) = crate::bootstrap(config).await.expect("start");
        let pool = &state.pool;

        let user_id = |login: &'static str| {
            let pool = pool.clone();
            async move {
                dbq!(
                    scalar_one,
                    pool & pool,
                    "select id from users where login = $1",
                    login
                )
                .expect("użytkownik TEST")
            }
        };
        let coach_id: Uuid = user_id("test-trener").await;
        let athlete_id: Uuid = user_id("test-zawodnik").await;
        let athlete_f_id: Uuid = user_id("test-zawodniczka").await;
        let baseline = NaiveDate::from_ymd_opt(2026, 12, 1).expect("data");
        let week_day = NaiveDate::from_ymd_opt(2026, 12, 16).expect("data");

        for (owner, lift, kg, date) in [
            (athlete_id, "snatch", 80.0, baseline),
            (athlete_id, "clean_and_jerk", 100.0, baseline),
            (athlete_id, "back_squat", 100.0, baseline),
            (athlete_f_id, "snatch", 60.0, baseline),
            (athlete_f_id, "clean_and_jerk", 80.0, baseline),
        ] {
            dbq!(
                execute,
                pool pool,
                "insert into personal_records (athlete_id, lift, weight_kg, achieved_on) values ($1, $2, $3, $4)",
                owner,
                lift,
                kg,
                date
            )
            .expect("rekord");
        }
        for (owner, kg) in [(athlete_id, 65.0), (athlete_f_id, 55.0)] {
            dbq!(
                execute,
                pool pool,
                "insert into body_weight_entries (athlete_id, weight_kg, recorded_on) values ($1, $2, $3)",
                owner,
                kg,
                baseline
            )
            .expect("masa ciała");
        }

        let club_notifications = |pool: crate::state::Db| async move {
            let count: i64 = dbq!(
                scalar_one,
                pool & pool,
                "select count(*) from notifications where kind = 'club_record'"
            )
            .expect("liczba powiadomień");
            count
        };
        let members: i64 = dbq!(scalar_one, pool pool, "select count(*) from club_members")
            .expect("członkowie klubu");
        assert!(members >= 4, "członkowie klubu: {members}");

        // Zawodnik prowadzi w Sinclairze — powiadomienie do całego klubu,
        // ponowne sprawdzenie tego samego wyniku jest deduplikowane.
        club_record_check(&state, athlete_id).await.expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members);
        club_record_check(&state, athlete_id).await.expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members);
        // Zawodniczka z niższym wynikiem nie ogłasza rekordu.
        club_record_check(&state, athlete_f_id)
            .await
            .expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members);
        // Po pobiciu wyniku klubu ogłaszamy nowy rekord (znów cały klub).
        for (lift, kg) in [("snatch", 90.0), ("clean_and_jerk", 110.0)] {
            dbq!(
                execute,
                pool pool,
                "insert into personal_records (athlete_id, lift, weight_kg, achieved_on) values ($1, $2, $3, $4)",
                athlete_f_id,
                lift,
                kg,
                baseline
            )
            .expect("rekord zawodniczki");
        }
        club_record_check(&state, athlete_f_id)
            .await
            .expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members * 2);

        // Dane tygodnia 14–20.12.2026 dla podsumowania trenera TEST.
        dbq!(
            execute,
            pool pool,
            "insert into workout_logs (athlete_id, session_date) values ($1, $2)",
            athlete_id,
            week_day
        )
        .expect("dziennik");
        dbq!(
            execute,
            pool pool,
            "insert into attendance (athlete_id, session_date, present, marked_by) values ($1, $2, $3, $4)",
            athlete_f_id,
            week_day,
            false,
            coach_id
        )
        .expect("nieobecność");
        dbq!(
            execute,
            pool pool,
            r#"insert into readiness_checkins
               (athlete_id, checkin_date, sleep_hours, sleep_quality, pain, fatigue, score)
               values ($1, $2, $3, $4, $5, $6, $7)"#,
            athlete_id,
            week_day,
            7.0_f64,
            3_i16,
            4_i16,
            5_i16,
            60_i32
        )
        .expect("gotowość");
        // Nowy rekord tygodnia (82 > 80 sprzed tygodnia) i słabszy wpis
        // historyczny (90 < 100), który nowym rekordem nie jest.
        for (lift, kg) in [("snatch", 82.0), ("back_squat", 90.0)] {
            dbq!(
                execute,
                pool pool,
                "insert into personal_records (athlete_id, lift, weight_kg, achieved_on) values ($1, $2, $3, $4)",
                athlete_id,
                lift,
                kg,
                week_day
            )
            .expect("rekord tygodnia");
        }

        let week_start = NaiveDate::from_ymd_opt(2026, 12, 14).expect("data");
        let week_end = NaiveDate::from_ymd_opt(2026, 12, 20).expect("data");
        weekly_summary_for_coach(&state, coach_id, week_start, week_end)
            .await
            .expect("podsumowanie");
        let summary: String = dbq!(
            scalar_one,
            pool pool,
            "select summary from weekly_summaries where coach_id = $1 and week_start = $2",
            coach_id,
            week_start
        )
        .expect("treść podsumowania");
        assert!(summary.contains("TEST Zawodnik (1 trening)"), "{summary}");
        assert!(
            summary.contains("Bez zapisanego treningu: TEST Zawodniczka."),
            "{summary}"
        );
        assert!(
            summary.contains("Opuszczenia: TEST Zawodniczka (1)."),
            "{summary}"
        );
        assert!(
            summary.contains("średni wynik 60,0/100 (1 check-in)"),
            "{summary}"
        );
        assert!(
            summary.contains("ból maks. 4/5, zmęczenie maks. 5/5"),
            "{summary}"
        );
        assert!(summary.contains("rwanie 82 kg"), "{summary}");
        assert!(!summary.contains("przysiad tylny 90 kg"), "{summary}");

        // Dedup: drugie generowanie nie dokłada wiersza ani powiadomienia.
        weekly_summary_for_coach(&state, coach_id, week_start, week_end)
            .await
            .expect("podsumowanie dedup");
        let summaries: i64 = dbq!(
            scalar_one,
            pool pool,
            "select count(*) from weekly_summaries where coach_id = $1",
            coach_id
        )
        .expect("liczba podsumowań");
        assert_eq!(summaries, 1);
        let weekly_notifications: i64 = dbq!(
            scalar_one,
            pool pool,
            "select count(*) from notifications where kind = 'weekly_summary' and user_id = $1",
            coach_id
        )
        .expect("powiadomienia tygodniowe");
        assert_eq!(weekly_notifications, 1);
    }
}
