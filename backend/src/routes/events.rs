//! Kalendarz zawodów i wydarzeń: wydarzenia trenera (zawody, zgrupowania,
//! badania, inne), zgłoszenia/starty zawodników z potwierdzeniami,
//! deklaracjami, ważeniem i wynikami (dwubój + Sinclair liczone w kodzie).
//! Powiadomienia personalne przez `crate::notify::deliver` — wyłącznie do
//! odbiorców wydarzenia (widoczność: wszyscy zawodnicy trenera / grupa /
//! wybrani), nigdy do innych kont.

use crate::access;
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, EntityRef};
use crate::rules::{self, Sex};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, patch, post},
};
use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use serde_json::json;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/events", get(list_events).post(create_event))
        .route("/events/mine", get(my_entries))
        .route(
            "/events/{id}",
            get(event_detail).patch(update_event).delete(archive_event),
        )
        .route("/events/{id}/entries", post(add_entries))
        .route(
            "/events/{id}/entries/{athlete_id}",
            patch(update_entry).delete(remove_entry),
        )
        .route("/events/{id}/confirm", post(confirm_entry))
}

const KINDS: [&str; 4] = ["competition", "camp", "medical", "other"];
const STATUSES: [&str; 4] = ["draft", "published", "cancelled", "finished"];
const VISIBILITIES: [&str; 3] = ["all", "group", "selected"];
const ENTRY_STATUSES: [&str; 5] = [
    "invited",
    "confirmed",
    "declined",
    "registered",
    "withdrawn",
];

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
struct EventRow {
    id: Uuid,
    coach_id: Uuid,
    name: String,
    kind: String,
    starts_at: DateTime<Utc>,
    ends_at: Option<DateTime<Utc>>,
    location: String,
    organizer: String,
    description: String,
    url: Option<String>,
    registration_deadline: Option<DateTime<Utc>>,
    categories: String,
    status: String,
    visibility: String,
    group_id: Option<Uuid>,
    group_name: Option<String>,
    coach_name: String,
    entries_count: i64,
    confirmed_count: i64,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>,
}

const EVENT_SELECT: &str = r#"select e.id, e.coach_id, e.name, e.kind, e.starts_at, e.ends_at,
       e.location, e.organizer, e.description, e.url, e.registration_deadline,
       e.categories, e.status, e.visibility, e.group_id, g.name as group_name,
       u.display_name as coach_name,
       (select count(*) from event_entries ee where ee.event_id = e.id
          and ee.status <> 'declined' and ee.status <> 'withdrawn') as entries_count,
       (select count(*) from event_entries ee where ee.event_id = e.id
          and (ee.status = 'confirmed' or ee.status = 'registered')) as confirmed_count,
       e.created_at, e.updated_at
   from events e
   join users u on u.id = e.coach_id
   left join groups g on g.id = e.group_id"#;

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
struct EntryRow {
    event_id: Uuid,
    athlete_id: Uuid,
    display_name: String,
    login: String,
    sex: Option<String>,
    weight_category_profile: Option<String>,
    group_name: Option<String>,
    status: String,
    weight_category: Option<String>,
    declared_snatch_kg: Option<f64>,
    declared_clean_and_jerk_kg: Option<f64>,
    body_weight_kg: Option<f64>,
    snatch_kg: Option<f64>,
    clean_and_jerk_kg: Option<f64>,
    place: Option<i32>,
    note: String,
    updated_at: DateTime<Utc>,
}

const ENTRY_SELECT: &str = r#"select ee.event_id, ee.athlete_id, u.display_name, u.login, u.sex,
       a.weight_category as weight_category_profile, g.name as group_name,
       ee.status, ee.weight_category, ee.declared_snatch_kg,
       ee.declared_clean_and_jerk_kg, ee.body_weight_kg, ee.snatch_kg,
       ee.clean_and_jerk_kg, ee.place, ee.note, ee.updated_at
   from event_entries ee
   join users u on u.id = ee.athlete_id
   left join athletes a on a.user_id = ee.athlete_id
   left join groups g on g.id = a.group_id"#;

fn entry_json(row: &EntryRow) -> serde_json::Value {
    let total = match (row.snatch_kg, row.clean_and_jerk_kg) {
        (Some(snatch), Some(cj)) if snatch > 0.0 && cj > 0.0 => Some(snatch + cj),
        _ => None,
    };
    let sinclair = match (
        total,
        row.body_weight_kg,
        row.sex.as_deref().and_then(Sex::parse),
    ) {
        (Some(total), Some(body), Some(sex)) if body > 0.0 => {
            Some(rules::sinclair_total(total, body, sex))
        }
        _ => None,
    };
    let mut value = serde_json::to_value(row).unwrap_or_else(|_| json!({}));
    if let Some(object) = value.as_object_mut() {
        object.insert("total_kg".into(), json!(total));
        object.insert("sinclair".into(), json!(sinclair));
    }
    value
}

fn kind_label(kind: &str) -> &'static str {
    match kind {
        "competition" => "Zawody",
        "camp" => "Zgrupowanie",
        "medical" => "Badania",
        _ => "Wydarzenie",
    }
}

fn parse_datetime(value: &str, label: &str) -> Result<DateTime<Utc>, AppError> {
    DateTime::parse_from_rfc3339(value.trim())
        .map(|parsed| parsed.with_timezone(&Utc))
        .map_err(|_| AppError::validation(format!("{label}: podaj datę i godzinę w formacie ISO")))
}

fn optional_datetime(
    value: &Option<String>,
    label: &str,
) -> Result<Option<DateTime<Utc>>, AppError> {
    match value.as_deref().map(str::trim) {
        None | Some("") => Ok(None),
        Some(raw) => Ok(Some(parse_datetime(raw, label)?)),
    }
}

fn optional_kg(value: Option<f64>, label: &str) -> Result<Option<f64>, AppError> {
    match value {
        None => Ok(None),
        Some(0.0) => Ok(None),
        Some(kg) => Ok(Some(validate::kg(kg, label)?)),
    }
}

async fn load_event(state: &AppState, id: Uuid) -> Result<Option<EventRow>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        EventRow,
        &format!("{EVENT_SELECT} where e.id = $1 and e.archived_at is null"),
        id
    )?;
    Ok(row)
}

/// Czy zawodnik (konto) widzi wydarzenie wg widoczności albo zgłoszenia.
async fn athlete_can_see(
    state: &AppState,
    event: &EventRow,
    athlete_id: Uuid,
) -> Result<bool, AppError> {
    if event.status == "draft" {
        return Ok(false);
    }
    let entered: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from event_entries where event_id = $1 and athlete_id = $2",
        event.id,
        athlete_id
    )?;
    if entered > 0 {
        return Ok(true);
    }
    let Some(athlete) = access::load_athlete(state, athlete_id).await? else {
        return Ok(false);
    };
    Ok(match event.visibility.as_str() {
        "all" => athlete.coach_id == event.coach_id,
        "group" => athlete.coach_id == event.coach_id && athlete.group_id == event.group_id,
        _ => false,
    })
}

fn staff_can_manage(actor: &Actor, event: &EventRow) -> bool {
    actor.preview_as.is_none() && actor.is_staff() && (actor.can_manage_coach(event.coach_id))
}

async fn require_event(state: &AppState, actor: &Actor, id: Uuid) -> Result<EventRow, AppError> {
    let Some(event) = load_event(state, id).await? else {
        return Err(AppError::NotFound);
    };
    if staff_can_manage(actor, &event)
        || athlete_can_see(state, &event, actor.effective_id()).await?
    {
        Ok(event)
    } else {
        Err(AppError::NotFound)
    }
}

/// Odbiorcy powiadomień wydarzenia wg widoczności (aktywni zawodnicy).
async fn recipients(state: &AppState, event: &EventRow) -> Result<Vec<Uuid>, AppError> {
    let rows: Vec<Uuid> = match event.visibility.as_str() {
        "group" => dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid,),
            r#"select a.user_id from athletes a join users u on u.id = a.user_id
               where a.coach_id = $1 and a.group_id = $2 and u.blocked = false"#,
            event.coach_id,
            event.group_id
        )?
        .into_iter()
        .map(|row| row.0)
        .collect(),
        "selected" => dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid,),
            r#"select ee.athlete_id from event_entries ee
               join users u on u.id = ee.athlete_id
               where ee.event_id = $1 and u.blocked = false"#,
            event.id
        )?
        .into_iter()
        .map(|row| row.0)
        .collect(),
        _ => dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid,),
            r#"select a.user_id from athletes a join users u on u.id = a.user_id
               where a.coach_id = $1 and u.blocked = false"#,
            event.coach_id
        )?
        .into_iter()
        .map(|row| row.0)
        .collect(),
    };
    Ok(rows)
}

async fn notify_recipients(
    state: &AppState,
    event: &EventRow,
    kind: &str,
    title: &str,
    body: &str,
    skip: Option<Uuid>,
) -> Result<i64, AppError> {
    let mut sent = 0_i64;
    for recipient in recipients(state, event).await? {
        if Some(recipient) == skip {
            continue;
        }
        notify::deliver(
            state,
            recipient,
            kind,
            title,
            body,
            Some(EntityRef::event(event.id)),
        )
        .await?;
        sent += 1;
    }
    Ok(sent)
}

fn event_when(event: &EventRow) -> String {
    event
        .starts_at
        .with_timezone(&chrono_tz::Europe::Warsaw)
        .format("%d.%m.%Y %H:%M")
        .to_string()
}

// ---------------------------------------------------------------------------
// Lista i szczegóły
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
struct ListQuery {
    from: Option<String>,
    to: Option<String>,
    status: Option<String>,
    kind: Option<String>,
}

async fn list_events(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ListQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let from = optional_datetime(&query.from, "Od")?;
    let to = optional_datetime(&query.to, "Do")?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        EventRow,
        &format!(
            "{EVENT_SELECT} where e.archived_at is null
               and ($1::timestamptz is null or e.starts_at >= $1)
               and ($2::timestamptz is null or e.starts_at <= $2)
             order by e.starts_at asc limit 300"
        ),
        from,
        to
    )?;
    let mut out = Vec::new();
    for event in rows {
        if let Some(status) = query.status.as_deref()
            && event.status != status
        {
            continue;
        }
        if let Some(kind) = query.kind.as_deref()
            && event.kind != kind
        {
            continue;
        }
        let visible = staff_can_manage(&actor, &event)
            || athlete_can_see(&state, &event, actor.effective_id()).await?;
        if !visible {
            continue;
        }
        let my_entry = my_entry_status(&state, event.id, actor.effective_id()).await?;
        let mut value = serde_json::to_value(&event).unwrap_or_else(|_| json!({}));
        if let Some(object) = value.as_object_mut() {
            object.insert("my_entry_status".into(), json!(my_entry));
            object.insert("can_manage".into(), json!(staff_can_manage(&actor, &event)));
        }
        out.push(value);
    }
    Ok(Json(json!({ "events": out })))
}

async fn my_entry_status(
    state: &AppState,
    event_id: Uuid,
    athlete_id: Uuid,
) -> Result<Option<String>, AppError> {
    let row: Option<(String,)> = dbq!(
        fetch_optional,
        pool & state.pool,
        (String,),
        "select status from event_entries where event_id = $1 and athlete_id = $2",
        event_id,
        athlete_id
    )?;
    Ok(row.map(|row| row.0))
}

async fn event_detail(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    let entries = dbq!(
        fetch_all,
        pool & state.pool,
        EntryRow,
        &format!(
            "{ENTRY_SELECT} where ee.event_id = $1
             order by ee.place asc nulls last, u.display_name asc"
        ),
        id
    )?;
    let manage = staff_can_manage(&actor, &event);
    let me = actor.effective_id();
    // Zawodnik widzi własny start oraz wyniki pozostałych (bez deklaracji
    // i notatek); personel widzi wszystko.
    let visible_entries: Vec<serde_json::Value> = entries
        .iter()
        .filter(|entry| manage || entry.athlete_id == me || entry.snatch_kg.is_some())
        .map(|entry| {
            let mut value = entry_json(entry);
            if !manage
                && entry.athlete_id != me
                && let Some(object) = value.as_object_mut()
            {
                object.remove("declared_snatch_kg");
                object.remove("declared_clean_and_jerk_kg");
                object.remove("note");
                object.remove("login");
            }
            value
        })
        .collect();
    let mut value = serde_json::to_value(&event).unwrap_or_else(|_| json!({}));
    if let Some(object) = value.as_object_mut() {
        object.insert("entries".into(), json!(visible_entries));
        object.insert("can_manage".into(), json!(manage));
        object.insert(
            "my_entry_status".into(),
            json!(my_entry_status(&state, id, me).await?),
        );
    }
    Ok(Json(value))
}

/// Moje starty (zawodnik): zgłoszenia z danymi wydarzenia, od najnowszych.
async fn my_entries(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let me = actor.effective_id();
    let entries = dbq!(
        fetch_all,
        pool & state.pool,
        EntryRow,
        &format!("{ENTRY_SELECT} where ee.athlete_id = $1 order by ee.updated_at desc limit 100"),
        me
    )?;
    let mut out = Vec::new();
    for entry in entries {
        if let Some(event) = load_event(&state, entry.event_id).await? {
            out.push(json!({
                "event": event,
                "entry": entry_json(&entry),
            }));
        }
    }
    Ok(Json(json!({ "entries": out })))
}

// ---------------------------------------------------------------------------
// Tworzenie i edycja wydarzenia (personel)
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
struct EventBody {
    name: Option<String>,
    kind: Option<String>,
    starts_at: Option<String>,
    ends_at: Option<String>,
    location: Option<String>,
    organizer: Option<String>,
    description: Option<String>,
    url: Option<String>,
    registration_deadline: Option<String>,
    categories: Option<String>,
    status: Option<String>,
    visibility: Option<String>,
    group_id: Option<Uuid>,
}

struct EventInput {
    name: String,
    kind: String,
    starts_at: DateTime<Utc>,
    ends_at: Option<DateTime<Utc>>,
    location: String,
    organizer: String,
    description: String,
    url: Option<String>,
    registration_deadline: Option<DateTime<Utc>>,
    categories: String,
    status: String,
    visibility: String,
    group_id: Option<Uuid>,
}

fn validate_event(body: &EventBody, existing: Option<&EventRow>) -> Result<EventInput, AppError> {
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
            .ok_or_else(|| AppError::validation("Podaj datę i godzinę wydarzenia".into()))?,
    };
    let ends_at = match &body.ends_at {
        Some(_) => optional_datetime(&body.ends_at, "Koniec")?,
        None => existing.and_then(|e| e.ends_at),
    };
    if let Some(ends) = ends_at
        && ends < starts_at
    {
        return Err(AppError::validation(
            "Koniec wydarzenia nie może być przed początkiem".into(),
        ));
    }
    let registration_deadline = match &body.registration_deadline {
        Some(_) => optional_datetime(&body.registration_deadline, "Termin zgłoszeń")?,
        None => existing.and_then(|e| e.registration_deadline),
    };
    if let Some(deadline) = registration_deadline
        && deadline > starts_at
    {
        return Err(AppError::validation(
            "Termin zgłoszeń nie może być po rozpoczęciu wydarzenia".into(),
        ));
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
    let group_id = body.group_id.or_else(|| existing.and_then(|e| e.group_id));
    if visibility == "group" && group_id.is_none() {
        return Err(AppError::validation(
            "Widoczność grupowa wymaga wybrania grupy".into(),
        ));
    }
    let url = match body.url.as_deref().map(str::trim) {
        None => existing.and_then(|e| e.url.clone()),
        Some("") => None,
        Some(raw) => Some(validate::https_url(raw)?),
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

async fn create_event(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<EventBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let input = validate_event(&body, None)?;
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

async fn update_event(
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

async fn archive_event(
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
struct AddEntriesBody {
    athlete_ids: Vec<Uuid>,
    status: Option<String>,
    weight_category: Option<String>,
}

async fn add_entries(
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
        Some(raw) => Some(validate::weight_category(raw)?),
    };
    let mut added = 0_i64;
    for athlete_id in &body.athlete_ids {
        let athlete = access::require_athlete(&state, &actor, *athlete_id).await?;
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
                    "Trener zgłosił Cię na {} ({}). Potwierdź udział w aplikacji.",
                    event.name,
                    event_when(&event)
                ),
                Some(EntityRef::event(id)),
            )
            .await?;
        }
        let _ = athlete;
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

#[derive(Deserialize)]
struct EntryBody {
    status: Option<String>,
    weight_category: Option<String>,
    declared_snatch_kg: Option<f64>,
    declared_clean_and_jerk_kg: Option<f64>,
    body_weight_kg: Option<f64>,
    snatch_kg: Option<f64>,
    clean_and_jerk_kg: Option<f64>,
    place: Option<i32>,
    note: Option<String>,
}

async fn load_entry(
    state: &AppState,
    event_id: Uuid,
    athlete_id: Uuid,
) -> Result<Option<EntryRow>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        EntryRow,
        &format!("{ENTRY_SELECT} where ee.event_id = $1 and ee.athlete_id = $2"),
        event_id,
        athlete_id
    )?;
    Ok(row)
}

async fn update_entry(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, athlete_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<EntryBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    let existing = load_entry(&state, id, athlete_id)
        .await?
        .ok_or(AppError::NotFound)?;
    let status = body.status.as_deref().unwrap_or(&existing.status);
    if !ENTRY_STATUSES.contains(&status) {
        return Err(AppError::validation("Nieznany status zgłoszenia".into()));
    }
    let category = match body.weight_category.as_deref().map(str::trim) {
        None => existing.weight_category.clone(),
        Some("") => None,
        Some(raw) => Some(validate::weight_category(raw)?),
    };
    let declared_snatch =
        optional_kg(body.declared_snatch_kg, "Deklarowane rwanie")?.or(existing.declared_snatch_kg);
    let declared_cj = optional_kg(body.declared_clean_and_jerk_kg, "Deklarowany podrzut")?
        .or(existing.declared_clean_and_jerk_kg);
    let body_weight = match body.body_weight_kg {
        None => existing.body_weight_kg,
        Some(0.0) => None,
        Some(kg) => Some(validate::body_kg(kg)?),
    };
    let snatch = optional_kg(body.snatch_kg, "Rwanie")?.or(existing.snatch_kg);
    let cj = optional_kg(body.clean_and_jerk_kg, "Podrzut")?.or(existing.clean_and_jerk_kg);
    let place = match body.place {
        None => existing.place,
        Some(0) => None,
        Some(value) => Some(validate::positive_int(value, 1, 10000, "Miejsce")?),
    };
    let note = match &body.note {
        None => existing.note.clone(),
        Some(raw) => validate::trimmed(raw, 0, 1000, "Notatka")?,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update event_entries set status = $3, weight_category = $4,
               declared_snatch_kg = $5, declared_clean_and_jerk_kg = $6,
               body_weight_kg = $7, snatch_kg = $8, clean_and_jerk_kg = $9,
               place = $10, note = $11, updated_at = now()
           where event_id = $1 and athlete_id = $2"#,
        id,
        athlete_id,
        status,
        &category,
        declared_snatch,
        declared_cj,
        body_weight,
        snatch,
        cj,
        place,
        &note
    )?;
    access::audit(
        &state,
        actor.id,
        "update",
        "event_entry",
        Some(id),
        json!({"athlete_id": athlete_id, "status": status}),
    )
    .await?;
    let entry = load_entry(&state, id, athlete_id)
        .await?
        .ok_or(AppError::NotFound)?;
    let result_changed = existing.snatch_kg != entry.snatch_kg
        || existing.clean_and_jerk_kg != entry.clean_and_jerk_kg
        || existing.place != entry.place;
    if result_changed && athlete_id != actor.id {
        let value = entry_json(&entry);
        let total = value["total_kg"].as_f64();
        notify::deliver(
            &state,
            athlete_id,
            "event_result",
            &format!("Wynik: {}", event.name),
            &format!(
                "Rwanie {} kg, podrzut {} kg{} {}.",
                entry
                    .snatch_kg
                    .map(|v| v.to_string())
                    .unwrap_or_else(|| "—".into()),
                entry
                    .clean_and_jerk_kg
                    .map(|v| v.to_string())
                    .unwrap_or_else(|| "—".into()),
                total
                    .map(|v| format!(", dwubój {v} kg"))
                    .unwrap_or_default(),
                entry
                    .place
                    .map(|v| format!("· miejsce {v}"))
                    .unwrap_or_default()
            ),
            Some(EntityRef::event(id)),
        )
        .await?;
    }
    Ok(Json(json!({"entry": entry_json(&entry)})))
}

async fn remove_entry(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, athlete_id)): Path<(Uuid, Uuid)>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    if !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    dbq!(
        execute,
        pool & state.pool,
        "delete from event_entries where event_id = $1 and athlete_id = $2",
        id,
        athlete_id
    )?;
    access::audit(
        &state,
        actor.id,
        "delete",
        "event_entry",
        Some(id),
        json!({"athlete_id": athlete_id}),
    )
    .await?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
struct ConfirmBody {
    present: bool,
    weight_category: Option<String>,
    declared_snatch_kg: Option<f64>,
    declared_clean_and_jerk_kg: Option<f64>,
    note: Option<String>,
}

/// Zawodnik potwierdza (albo odrzuca) własny udział; zgłoszenie powstaje
/// samo, jeśli wydarzenie jest dla niego widoczne.
async fn confirm_entry(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ConfirmBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let event = require_event(&state, &actor, id).await?;
    if event.status != "published" {
        return Err(AppError::validation(
            "Udział można potwierdzić tylko dla opublikowanego wydarzenia".into(),
        ));
    }
    if access::load_athlete(&state, actor.id).await?.is_none() {
        return Err(AppError::validation(
            "Nie masz profilu zawodnika, więc nie możesz potwierdzić udziału".into(),
        ));
    }
    if let Some(deadline) = event.registration_deadline
        && Utc::now() > deadline
        && body.present
    {
        return Err(AppError::validation(
            "Termin zgłoszeń już minął — skontaktuj się z trenerem".into(),
        ));
    }
    let status = if body.present {
        "confirmed"
    } else {
        "declined"
    };
    let category = match body.weight_category.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(raw) => Some(validate::weight_category(raw)?),
    };
    let declared_snatch = optional_kg(body.declared_snatch_kg, "Deklarowane rwanie")?;
    let declared_cj = optional_kg(body.declared_clean_and_jerk_kg, "Deklarowany podrzut")?;
    let note = match &body.note {
        None => String::new(),
        Some(raw) => validate::trimmed(raw, 0, 1000, "Notatka")?,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into event_entries (event_id, athlete_id, status, weight_category,
               declared_snatch_kg, declared_clean_and_jerk_kg, note)
           values ($1, $2, $3, $4, $5, $6, $7)
           on conflict (event_id, athlete_id) do update
           set status = excluded.status,
               weight_category = coalesce(excluded.weight_category, event_entries.weight_category),
               declared_snatch_kg = coalesce(excluded.declared_snatch_kg, event_entries.declared_snatch_kg),
               declared_clean_and_jerk_kg = coalesce(excluded.declared_clean_and_jerk_kg, event_entries.declared_clean_and_jerk_kg),
               note = excluded.note,
               updated_at = now()"#,
        id,
        actor.id,
        status,
        &category,
        declared_snatch,
        declared_cj,
        &note
    )?;
    access::audit(
        &state,
        actor.id,
        "confirm",
        "event_entry",
        Some(id),
        json!({"present": body.present}),
    )
    .await?;
    if event.coach_id != actor.id {
        notify::deliver_from(
            &state,
            event.coach_id,
            "event_confirmation",
            &format!("Potwierdzenie: {}", event.name),
            &format!(
                "{} {} udział w {} ({}).",
                actor.display_name,
                if body.present {
                    "potwierdził(a)"
                } else {
                    "odrzucił(a)"
                },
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
    Ok(Json(json!({"entry": entry_json(&entry)})))
}

// ---------------------------------------------------------------------------
// Przypomnienia w tle (woła pętla w main.rs co 30 s; deduplikacja przez
// istniejące powiadomienie tego samego rodzaju dla wydarzenia).
// ---------------------------------------------------------------------------

pub async fn event_reminder_tick(state: &AppState) -> Result<(), AppError> {
    let now = Utc::now();
    let horizon = now + chrono::Duration::hours(48);
    let events = dbq!(
        fetch_all,
        pool & state.pool,
        EventRow,
        &format!(
            "{EVENT_SELECT} where e.archived_at is null and e.status = 'published'
               and ((e.registration_deadline is not null
                     and e.registration_deadline >= $1 and e.registration_deadline <= $2)
                    or (e.starts_at >= $1 and e.starts_at <= $2))"
        ),
        now,
        horizon
    )?;
    for event in events {
        if let Some(deadline) = event.registration_deadline
            && deadline >= now
            && deadline <= horizon
        {
            for recipient in recipients(state, &event).await? {
                if my_entry_status(state, event.id, recipient)
                    .await?
                    .is_some_and(|status| status == "confirmed" || status == "registered")
                {
                    continue;
                }
                if already_notified(state, recipient, "event_deadline", event.id).await? {
                    continue;
                }
                notify::deliver(
                    state,
                    recipient,
                    "event_deadline",
                    &format!("Termin zgłoszeń: {}", event.name),
                    &format!(
                        "Zgłoszenia na {} zamykają się {}. Potwierdź udział u trenera.",
                        event.name,
                        deadline
                            .with_timezone(&chrono_tz::Europe::Warsaw)
                            .format("%d.%m.%Y %H:%M")
                    ),
                    Some(EntityRef::event(event.id)),
                )
                .await?;
            }
        }
        if event.starts_at >= now && event.starts_at <= horizon {
            let entered: Vec<Uuid> = dbq!(
                fetch_all,
                pool & state.pool,
                (Uuid,),
                r#"select athlete_id from event_entries
                   where event_id = $1 and (status = 'confirmed' or status = 'registered')"#,
                event.id
            )?
            .into_iter()
            .map(|row| row.0)
            .collect();
            for recipient in entered {
                if already_notified(state, recipient, "event_soon", event.id).await? {
                    continue;
                }
                notify::deliver(
                    state,
                    recipient,
                    "event_soon",
                    &format!("Niedługo: {}", event.name),
                    &format!(
                        "{} · {}. Powodzenia!",
                        event_when(&event),
                        if event.location.is_empty() {
                            "miejsce do ustalenia"
                        } else {
                            &event.location
                        }
                    ),
                    Some(EntityRef::event(event.id)),
                )
                .await?;
            }
        }
    }
    Ok(())
}

async fn already_notified(
    state: &AppState,
    user_id: Uuid,
    kind: &str,
    event_id: Uuid,
) -> Result<bool, AppError> {
    let count: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from notifications
           where user_id = $1 and kind = $2 and entity_type = 'event' and entity_id = $3"#,
        user_id,
        kind,
        event_id
    )?;
    Ok(count > 0)
}
