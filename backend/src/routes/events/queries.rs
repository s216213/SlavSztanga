use super::*;

pub(super) const KINDS: [&str; 4] = ["competition", "camp", "medical", "other"];
pub(super) const STATUSES: [&str; 4] = ["draft", "published", "cancelled", "finished"];
pub(super) const VISIBILITIES: [&str; 3] = ["all", "group", "selected"];
pub(super) const ENTRY_STATUSES: [&str; 5] = [
    "invited",
    "confirmed",
    "declined",
    "registered",
    "withdrawn",
];

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
pub(super) struct EventRow {
    pub(super) id: Uuid,
    pub(super) coach_id: Uuid,
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) starts_at: DateTime<Utc>,
    pub(super) ends_at: Option<DateTime<Utc>>,
    pub(super) location: String,
    pub(super) organizer: String,
    pub(super) description: String,
    pub(super) url: Option<String>,
    pub(super) registration_deadline: Option<DateTime<Utc>>,
    pub(super) categories: String,
    pub(super) departure_at: Option<DateTime<Utc>>,
    pub(super) departure_place: String,
    pub(super) status: String,
    pub(super) visibility: String,
    pub(super) group_id: Option<Uuid>,
    pub(super) group_name: Option<String>,
    pub(super) coach_name: String,
    pub(super) entries_count: i64,
    pub(super) confirmed_count: i64,
    pub(super) created_at: DateTime<Utc>,
    pub(super) updated_at: DateTime<Utc>,
}

pub(super) const EVENT_SELECT: &str = r#"select e.id, e.coach_id, e.name, e.kind, e.starts_at, e.ends_at,
       e.location, e.organizer, e.description, e.url, e.registration_deadline,
       e.categories, e.departure_at, e.departure_place,
       e.status, e.visibility, e.group_id, g.name as group_name,
       u.display_name as coach_name,
       ((select count(*) from event_entries ee where ee.event_id = e.id
          and ee.status <> 'declined' and ee.status <> 'withdrawn')
        + (select count(*) from event_external_participants ep
             where ep.event_id = e.id)) as entries_count,
       ((select count(*) from event_entries ee where ee.event_id = e.id
          and (ee.status = 'confirmed' or ee.status = 'registered'))
        + (select count(*) from event_external_participants ep
             where ep.event_id = e.id)) as confirmed_count,
       e.created_at, e.updated_at
   from events e
   join users u on u.id = e.coach_id
   left join groups g on g.id = e.group_id"#;

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
pub(super) struct EntryRow {
    pub(super) event_id: Uuid,
    pub(super) athlete_id: Uuid,
    pub(super) display_name: String,
    pub(super) login: String,
    pub(super) sex: Option<String>,
    pub(super) birth_date: Option<chrono::NaiveDate>,
    pub(super) weight_category_profile: Option<String>,
    pub(super) group_name: Option<String>,
    pub(super) status: String,
    pub(super) weight_category: Option<String>,
    pub(super) declared_snatch_kg: Option<f64>,
    pub(super) declared_clean_and_jerk_kg: Option<f64>,
    pub(super) body_weight_kg: Option<f64>,
    pub(super) snatch_kg: Option<f64>,
    pub(super) clean_and_jerk_kg: Option<f64>,
    pub(super) place: Option<i32>,
    pub(super) note: String,
    pub(super) withdrawal_requested_at: Option<DateTime<Utc>>,
    pub(super) updated_at: DateTime<Utc>,
    pub(super) hidden: bool,
}

pub(super) const ENTRY_SELECT: &str = r#"select ee.event_id, ee.athlete_id, u.display_name, u.login, u.sex,
       a.birth_date, a.weight_category as weight_category_profile, g.name as group_name,
       ee.status, ee.weight_category, ee.declared_snatch_kg,
       ee.declared_clean_and_jerk_kg, ee.body_weight_kg, ee.snatch_kg,
       ee.clean_and_jerk_kg, ee.place, ee.note, ee.withdrawal_requested_at,
       ee.updated_at, u.hidden
   from event_entries ee
   join users u on u.id = ee.athlete_id
   left join athletes a on a.user_id = ee.athlete_id
   left join groups g on g.id = a.group_id"#;

pub(super) fn entry_json(row: &EntryRow) -> serde_json::Value {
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

pub(super) fn kind_label(kind: &str) -> &'static str {
    match kind {
        "competition" => "Zawody",
        "camp" => "Zgrupowanie",
        "medical" => "Badania",
        _ => "Wydarzenie",
    }
}

pub(super) fn parse_datetime(value: &str, label: &str) -> Result<DateTime<Utc>, AppError> {
    let value = value.trim();
    // Sama data (zawody całodniowe) = północ Europe/Warsaw tego dnia.
    if let Ok(date) = chrono::NaiveDate::parse_from_str(value, "%Y-%m-%d") {
        return Ok(warsaw_midnight(date));
    }
    DateTime::parse_from_rfc3339(value)
        .map(|parsed| parsed.with_timezone(&Utc))
        .map_err(|_| AppError::validation(format!("{label}: podaj datę i godzinę w formacie ISO")))
}

pub(super) fn optional_datetime(
    value: &Option<String>,
    label: &str,
) -> Result<Option<DateTime<Utc>>, AppError> {
    match value.as_deref().map(str::trim) {
        None | Some("") => Ok(None),
        Some(raw) => Ok(Some(parse_datetime(raw, label)?)),
    }
}

pub(super) fn optional_kg(value: Option<f64>, label: &str) -> Result<Option<f64>, AppError> {
    match value {
        None => Ok(None),
        Some(0.0) => Ok(None),
        Some(kg) => Ok(Some(validate::kg(kg, label)?)),
    }
}

pub(super) async fn load_event(state: &AppState, id: Uuid) -> Result<Option<EventRow>, AppError> {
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
pub(super) async fn athlete_can_see(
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
    if event.visibility == "selected" {
        // Wybrani przez trenera widzą zawody jeszcze przed zgłoszeniem;
        // niewybrani nie widzą ich wcale (lista, szczegóły, powiadomienia).
        let chosen: i64 = dbq!(
            scalar_one,
            pool & state.pool,
            "select count(*) from event_audience where event_id = $1 and athlete_id = $2",
            event.id,
            athlete_id
        )?;
        return Ok(chosen > 0);
    }
    Ok(match event.visibility.as_str() {
        "all" => athlete.coach_id == event.coach_id,
        "group" => {
            athlete.coach_id == event.coach_id
                && event
                    .group_id
                    .is_some_and(|group_id| athlete.group_ids.contains(&group_id))
        }
        _ => false,
    })
}

pub(super) fn staff_can_manage(actor: &Actor, event: &EventRow) -> bool {
    actor.preview_as.is_none() && actor.is_staff() && (actor.can_manage_coach(event.coach_id))
}

pub(super) async fn require_event(
    state: &AppState,
    actor: &Actor,
    id: Uuid,
) -> Result<EventRow, AppError> {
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
pub(super) async fn recipients(state: &AppState, event: &EventRow) -> Result<Vec<Uuid>, AppError> {
    let rows: Vec<Uuid> = match event.visibility.as_str() {
        "group" => dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid,),
            r#"select a.user_id from athletes a join users u on u.id = a.user_id
               where a.coach_id = $1 and u.blocked = false and u.archived_at is null
                 and (a.group_id = $2
                      or exists (select 1 from athlete_groups ag
                                 where ag.athlete_id = a.user_id and ag.group_id = $2))"#,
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
            r#"select chosen.athlete_id from (
                   select athlete_id from event_audience where event_id = $1
                   union
                   select athlete_id from event_entries where event_id = $1
               ) chosen
               join users u on u.id = chosen.athlete_id
               where u.blocked = false and u.archived_at is null"#,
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

pub(super) async fn notify_recipients(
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

pub(super) fn event_when(event: &EventRow) -> String {
    let start = event.starts_at.with_timezone(&chrono_tz::Europe::Warsaw);
    if event.kind == "competition" {
        // Zawody są całodniowe, mogą być kilkudniowe (data od–do).
        match event.ends_at {
            Some(ends) => {
                let end = ends.with_timezone(&chrono_tz::Europe::Warsaw);
                if end.date_naive() > start.date_naive() {
                    format!(
                        "{}–{} (cały dzień)",
                        start.format("%d.%m.%Y"),
                        end.format("%d.%m.%Y")
                    )
                } else {
                    format!("{} (cały dzień)", start.format("%d.%m.%Y"))
                }
            }
            None => format!("{} (cały dzień)", start.format("%d.%m.%Y")),
        }
    } else {
        start.format("%d.%m.%Y %H:%M").to_string()
    }
}

/// Północ Europe/Warsaw danego dnia jako UTC (zawody całodniowe).
pub(super) fn warsaw_midnight(date: chrono::NaiveDate) -> DateTime<Utc> {
    date.and_hms_opt(0, 0, 0)
        .expect("północ")
        .and_local_timezone(chrono_tz::Europe::Warsaw)
        .earliest()
        .expect("północ w Warszawie istnieje")
        .with_timezone(&Utc)
}

/// Dzień zawodów/wydarzenia w strefie Europe/Warsaw.
pub(super) fn event_date(event: &EventRow) -> chrono::NaiveDate {
    event
        .starts_at
        .with_timezone(&chrono_tz::Europe::Warsaw)
        .date_naive()
}

// ---------------------------------------------------------------------------
// Lista i szczegóły
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
pub(super) struct ListQuery {
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
    pub(super) status: Option<String>,
    pub(super) kind: Option<String>,
}

pub(super) async fn list_events(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ListQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let from = optional_datetime(&query.from, "Od")?;
    let to = optional_datetime(&query.to, "Do")?;
    if let Some(status) = &query.status
        && !STATUSES.contains(&status.as_str())
    {
        return Err(AppError::validation("Nieznany status wydarzenia".into()));
    }
    if let Some(kind) = &query.kind
        && !KINDS.contains(&kind.as_str())
    {
        return Err(AppError::validation("Nieznany typ wydarzenia".into()));
    }
    // Filtry i widoczność w SQL PRZED limitem, status zgłoszenia
    // podzapytaniem — bez N+1 i bez gubienia wydarzeń za limitem 300.
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        EventRow,
        &format!(
            "{EVENT_SELECT}
             left join athletes me on me.user_id = $7
             where e.archived_at is null
               and ($1::timestamptz is null or e.starts_at >= $1)
               and ($2::timestamptz is null or e.starts_at <= $2)
               and ($3::text is null or e.status = $3)
               and ($4::text is null or e.kind = $4)
               and (
                 ($5::bool and ($8::bool or e.coach_id = $6
                   or exists (select 1 from club_members mine
                              join club_members cm on cm.club_id = mine.club_id
                              where mine.user_id = $6 and mine.club_role = 'club_admin'
                                and cm.user_id = e.coach_id
                                and cm.club_role in ('club_admin', 'coach'))))
                 or (e.status <> 'draft' and (
                   exists (select 1 from event_entries ee
                           where ee.event_id = e.id and ee.athlete_id = $7)
                   or (e.visibility = 'selected' and exists (
                         select 1 from event_audience ea
                         where ea.event_id = e.id and ea.athlete_id = $7))
                   or (e.visibility = 'all' and me.coach_id = e.coach_id)
                   or (e.visibility = 'group' and me.coach_id = e.coach_id
                       and (me.group_id = e.group_id
                            or exists (select 1 from athlete_groups ag
                                       where ag.athlete_id = $7
                                         and ag.group_id = e.group_id)))
                 ))
               )
             order by e.starts_at asc limit 300"
        ),
        from,
        to,
        query.status,
        query.kind,
        actor.is_staff(),
        actor.id,
        actor.effective_id(),
        actor.is_superadmin()
    )?;
    // my_entry_status dokładamy osobnym zapytaniem zbiorczym po id
    // wydarzeń z listy (jeden SELECT zamiast N+1).
    let my_entries: Vec<(Uuid, String)> = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        "select event_id, status from event_entries where athlete_id = $1",
        actor.effective_id()
    )?;
    let my_map: std::collections::HashMap<Uuid, String> = my_entries.into_iter().collect();
    let mut out = Vec::new();
    for event in rows {
        let mut value = serde_json::to_value(&event).unwrap_or_else(|_| json!({}));
        if let Some(object) = value.as_object_mut() {
            object.insert(
                "my_entry_status".into(),
                json!(my_map.get(&event.id).cloned()),
            );
            object.insert("can_manage".into(), json!(staff_can_manage(&actor, &event)));
        }
        out.push(value);
    }
    Ok(Json(json!({ "events": out })))
}

pub(super) async fn my_entry_status(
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

pub(super) async fn event_detail(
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
    let my_status = my_entry_status(&state, id, me).await?;
    // Po zgłoszeniu zawodnik widzi, kto jedzie (zgłoszeni + osoby bez kont);
    // przed zgłoszeniem tylko własny wpis i wyniki. Personel widzi wszystko.
    let i_am_going = manage
        || my_status
            .as_deref()
            .is_some_and(|status| matches!(status, "invited" | "confirmed" | "registered"));
    let visible_entries: Vec<serde_json::Value> = entries
        .iter()
        .filter(|entry| {
            (!entry.hidden || actor.is_superadmin() || entry.athlete_id == me)
                && (manage
                    || entry.athlete_id == me
                    || entry.snatch_kg.is_some()
                    || (i_am_going
                        && matches!(
                            entry.status.as_str(),
                            "invited" | "confirmed" | "registered"
                        )))
        })
        .map(|entry| {
            let mut value = entry_json(entry);
            if !manage
                && entry.athlete_id != me
                && let Some(object) = value.as_object_mut()
            {
                object.remove("declared_snatch_kg");
                object.remove("declared_clean_and_jerk_kg");
                object.remove("body_weight_kg");
                object.remove("birth_date");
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
        object.insert("my_entry_status".into(), json!(my_status));
        // Wybrani odbiorcy: tylko personel (zawodnik nie widzi, kto jeszcze
        // dostał dostęp przed zgłoszeniami).
        if manage {
            object.insert("audience".into(), json!(load_audience(&state, id).await?));
        }
        object.insert(
            "external_participants".into(),
            json!(if i_am_going {
                load_external_participants(&state, id).await?
            } else {
                Vec::new()
            }),
        );
    }
    Ok(Json(value))
}

/// Moje starty (zawodnik): zgłoszenia z danymi wydarzenia, od najnowszych.
pub(super) async fn my_entries(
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
    // Wydarzenia jednym zapytaniem zbiorczym zamiast load_event per wpis.
    let events = dbq!(
        fetch_all,
        pool & state.pool,
        EventRow,
        &format!(
            "{EVENT_SELECT} where e.archived_at is null
               and e.id in (select event_id from event_entries where athlete_id = $1)"
        ),
        me
    )?;
    let by_id: std::collections::HashMap<Uuid, EventRow> =
        events.into_iter().map(|event| (event.id, event)).collect();
    let mut out = Vec::new();
    for entry in entries {
        if let Some(event) = by_id.get(&entry.event_id) {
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
