//! Ważenie przed zawodami (migracja 026): ten sam wpis masy co
//! masa ciała — zapis ważenia aktualizuje `body_weight_entries`
//! na dziś, a wpis masy w dniu checkpointu zalicza ważenie.
//! Wpisy masy na punktach
//! kontrolnych 14d/7d/1d (albo ręczne), status per zawody dla trenera
//! i tick przypomnień dla zgłoszonych zawodników. Flaga
//! `weigh_in_reminders` wyłącza tylko przypomnienia — wpisy i status
//! działają zawsze.

use super::*;

pub(super) const CHECKPOINTS: [&str; 3] = ["14d", "7d", "1d"];

fn checkpoint_days(checkpoint: &str) -> i64 {
    match checkpoint {
        "14d" => 14,
        "7d" => 7,
        _ => 1,
    }
}

fn checkpoint_label(checkpoint: &str) -> &'static str {
    match checkpoint {
        "14d" => "14 dni przed zawodami",
        "7d" => "7 dni przed zawodami",
        "1d" => "dzień przed zawodami",
        _ => "wpis ręczny",
    }
}

#[derive(sqlx::FromRow)]
struct WeighRow {
    id: Uuid,
    athlete_id: Uuid,
    checkpoint: String,
    bodyweight_kg: f64,
    created_by: Option<Uuid>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>,
}

fn weigh_json(row: &WeighRow) -> serde_json::Value {
    json!({
        "id": row.id,
        "athlete_id": row.athlete_id,
        "checkpoint": row.checkpoint,
        "bodyweight_kg": row.bodyweight_kg,
        "created_by": row.created_by,
        "created_at": row.created_at,
        "updated_at": row.updated_at,
    })
}

#[derive(Deserialize)]
pub(super) struct WeighInBody {
    athlete_id: Option<Uuid>,
    bodyweight_kg: f64,
    checkpoint: Option<String>,
}

/// POST /events/{id}/weigh-ins — wpis masy: zawodnik dla siebie albo
/// trener zarządzający wydarzeniem dla swojego zgłoszonego zawodnika.
/// Punkt kontrolny nadpisuje poprzedni wpis tego punktu; `manual`
/// (domyślny) dopisuje kolejny. Aktualizuje też masę w zgłoszeniu
/// i powiadamia trenera (`weigh_in_submitted`, skrzynka trenera;
/// wyciszony/ukryty nadawca = brak powiadomienia).
pub(super) async fn create_weigh_in(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<WeighInBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    let athlete_id = body.athlete_id.unwrap_or_else(|| actor.effective_id());
    if athlete_id != actor.effective_id() && !staff_can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let entry = load_entry(&state, id, athlete_id).await?.ok_or_else(|| {
        AppError::validation(
            "Zawodnik nie jest zgłoszony na te zawody — najpierw dodaj zgłoszenie".into(),
        )
    })?;
    if matches!(entry.status.as_str(), "declined" | "withdrawn") {
        return Err(AppError::validation(
            "Zgłoszenie jest odrzucone/wycofane — ważenie nie ma sensu".into(),
        ));
    }
    let checkpoint = match body.checkpoint.as_deref().map(str::trim) {
        None | Some("") => "manual",
        Some(value @ ("14d" | "7d" | "1d" | "manual")) => value,
        Some(_) => {
            return Err(AppError::validation(
                "Punkt kontrolny ważenia: 14d, 7d, 1d albo manual".into(),
            ));
        }
    };
    let bodyweight = validate::body_kg(body.bodyweight_kg)?;
    let row_id: Uuid = if checkpoint == "manual" {
        dbq!(
            scalar_one,
            pool & state.pool,
            r#"insert into weigh_ins (athlete_id, event_id, checkpoint, bodyweight_kg, created_by)
               values ($1, $2, $3, $4, $5) returning id"#,
            athlete_id,
            id,
            checkpoint,
            bodyweight,
            actor.id
        )?
    } else {
        dbq!(
            scalar_one,
            pool & state.pool,
            r#"insert into weigh_ins (athlete_id, event_id, checkpoint, bodyweight_kg, created_by)
               values ($1, $2, $3, $4, $5)
               on conflict (athlete_id, event_id, checkpoint)
               where checkpoint <> 'manual'
               do update set bodyweight_kg = excluded.bodyweight_kg,
                             created_by = excluded.created_by,
                             updated_at = now()
               returning id"#,
            athlete_id,
            id,
            checkpoint,
            bodyweight,
            actor.id
        )?
    };
    dbq!(
        execute,
        pool & state.pool,
        "update event_entries set body_weight_kg = $3, updated_at = now() where event_id = $1 and athlete_id = $2",
        id,
        athlete_id,
        bodyweight
    )?;
    // Jeden wpis masy: ważenie przed zawodami jest też wpisem masy
    // ciała na dziś (Sinclair, wykres, cel) — bez osobnego formularza.
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into body_weight_entries (athlete_id, weight_kg, recorded_on)
           values ($1, $2, $3)
           on conflict (athlete_id, recorded_on) do update set weight_kg = excluded.weight_kg"#,
        athlete_id,
        bodyweight,
        rules::warsaw_now().date_naive()
    )?;
    access::audit(
        &state,
        actor.id,
        "weigh_in",
        "event",
        Some(id),
        json!({
            "athlete_id": athlete_id,
            "checkpoint": checkpoint,
            "bodyweight_kg": bodyweight,
        }),
    )
    .await?;
    // Powiadomienie trenera wydarzenia (nie do siebie, gdy wpisuje
    // trener albo zawodnik jest własnym trenerem wydarzenia).
    if event.coach_id != actor.id {
        let category = entry
            .weight_category
            .as_deref()
            .or(entry.weight_category_profile.as_deref());
        let over = category_limit(category).is_some_and(|limit| bodyweight > limit);
        let text = format!(
            "{}: {} kg ({}) na {} — {}{}.",
            entry.display_name,
            fmt_kg(bodyweight),
            checkpoint_label(checkpoint),
            event.name,
            match category {
                Some(category) => format!("kategoria {category}"),
                None => "bez kategorii".into(),
            },
            if over {
                ", UWAGA: powyżej limitu kategorii"
            } else {
                ""
            }
        );
        let _ = notify::deliver_from(
            &state,
            event.coach_id,
            "weigh_in_submitted",
            "Wpis ważenia",
            &text,
            Some(EntityRef::event(id)),
            Some(athlete_id),
        )
        .await;
    }
    let row = load_weigh_in(&state, row_id).await?;
    Ok(Json(weigh_json(&row)))
}

async fn load_weigh_in(state: &AppState, id: Uuid) -> Result<WeighRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        WeighRow,
        r#"select id, athlete_id, checkpoint, bodyweight_kg, created_by,
                  created_at, updated_at
           from weigh_ins where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)
}

/// Limit kategorii wagowej w kg; kategorie otwarte („+86”, „+110” itd.) limitu nie mają.
fn category_limit(category: Option<&str>) -> Option<f64> {
    let category = category?.trim();
    if category.starts_with('+') {
        return None;
    }
    category.parse::<f64>().ok()
}

fn fmt_kg(value: f64) -> String {
    format!("{value:.2}")
        .trim_end_matches('0')
        .trim_end_matches('.')
        .replace('.', ",")
}

/// GET /events/{id}/weigh-ins — status ważenia zgłoszonych: masa vs
/// kategoria, wpisy per punkt kontrolny, braki na wymagalnych punktach.
/// Trener zarządzający widzi wszystkich (bez ukrytych kont), zawodnik
/// tylko siebie, superadmin wszystkich (ukryci oznaczeni `hidden`).
pub(super) async fn weigh_in_status(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = require_event(&state, &actor, id).await?;
    let staff = staff_can_manage(&actor, &event);
    let entries = dbq!(
        fetch_all,
        pool & state.pool,
        EntryRow,
        &format!(
            "{ENTRY_SELECT} where ee.event_id = $1
               and ee.status in ('invited', 'confirmed', 'registered')
             order by u.display_name"
        ),
        id
    )?;
    let weigh_rows = dbq!(
        fetch_all,
        pool & state.pool,
        WeighRow,
        r#"select id, athlete_id, checkpoint, bodyweight_kg, created_by,
                  created_at, updated_at
           from weigh_ins where event_id = $1
           order by created_at"#,
        id
    )?;
    let hidden: std::collections::HashMap<Uuid, bool> = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, bool),
        r#"select ee.athlete_id, u.hidden from event_entries ee
           join users u on u.id = ee.athlete_id where ee.event_id = $1"#,
        id
    )?
    .into_iter()
    .collect();
    let event_date = event
        .starts_at
        .with_timezone(&chrono_tz::Europe::Warsaw)
        .date_naive();
    let today = rules::warsaw_now().date_naive();
    let days_until = (event_date - today).num_days();
    // Wymagalne punkty: te, których termin już minął (albo dziś).
    let due: Vec<&str> = CHECKPOINTS
        .into_iter()
        .filter(|checkpoint| days_until <= checkpoint_days(checkpoint))
        .collect();

    let mut athletes = Vec::new();
    for entry in entries {
        let is_hidden = hidden.get(&entry.athlete_id).copied().unwrap_or(false);
        let own = entry.athlete_id == actor.effective_id();
        if !staff && !own {
            continue;
        }
        if staff && is_hidden && !actor.is_superadmin() && !own {
            continue;
        }
        let mine: Vec<&WeighRow> = weigh_rows
            .iter()
            .filter(|row| row.athlete_id == entry.athlete_id)
            .collect();
        let mut checkpoints = serde_json::Map::new();
        for checkpoint in CHECKPOINTS {
            let found = mine.iter().find(|row| row.checkpoint == checkpoint);
            checkpoints.insert(
                checkpoint.into(),
                found
                    .map(|row| weigh_json(row))
                    .unwrap_or(serde_json::Value::Null),
            );
        }
        let latest = mine.last();
        let category = entry
            .weight_category
            .clone()
            .or_else(|| entry.weight_category_profile.clone());
        let limit = category_limit(category.as_deref());
        let latest_kg = latest.map(|row| row.bodyweight_kg);
        let missing: Vec<&str> = due
            .iter()
            .copied()
            .filter(|checkpoint| !mine.iter().any(|row| row.checkpoint == *checkpoint))
            .collect();
        athletes.push(json!({
            "athlete_id": entry.athlete_id,
            "display_name": entry.display_name,
            "entry_status": entry.status,
            "weight_category": category,
            "category_limit_kg": limit,
            "latest_bodyweight_kg": latest_kg,
            "diff_kg": match (latest_kg, limit) {
                (Some(kg), Some(limit)) => Some(rules::round2(kg - limit)),
                _ => None,
            },
            "over_category": match (latest_kg, limit) {
                (Some(kg), Some(limit)) => kg > limit,
                _ => false,
            },
            "checkpoints": checkpoints,
            "missing_checkpoints": missing,
            "hidden": is_hidden,
        }));
    }
    Ok(Json(json!({
        "event_id": event.id,
        "event_name": event.name,
        "event_date": event_date,
        "days_until": days_until,
        "due_checkpoints": due,
        "athletes": athletes,
    })))
}

/// Tick przypomnień o ważeniu: w dniu punktu kontrolnego (14/7/1 dzień
/// przed zawodami, data Europe/Warsaw) zgłoszeni (confirmed/registered)
/// bez wpisu na ten punkt dostają `weigh_in_reminder` (skrzynka
/// zawodnika). Dedup w `weigh_in_reminder_sent`. Ukryte konto dostaje
/// własne przypomnienie (działa normalnie dla właściciela); status dla
/// trenera ukrytych nie pokazuje (patrz `weigh_in_status`).
pub async fn weigh_in_reminder_tick(state: &AppState) -> Result<(), AppError> {
    weigh_in_reminder_run_at(state, rules::warsaw_now())
        .await
        .map(|_| ())
}

/// Jak tick, z jawnym „teraz” i raportem dla Dev tools.
pub async fn weigh_in_reminder_run_at(
    state: &AppState,
    now: chrono::DateTime<chrono_tz::Tz>,
) -> Result<serde_json::Value, AppError> {
    if !crate::flags::flag_bool(state, "weigh_in_reminders").await {
        return Ok(json!({ "enabled": false, "sent": 0, "events": 0 }));
    }
    let today = now.date_naive();
    let mut sent = 0_i64;
    let mut events_seen = 0_i64;
    for checkpoint in CHECKPOINTS {
        let target_date = today + chrono::Duration::days(checkpoint_days(checkpoint));
        // Zawody startujące dokładnie za tyle dni (data warszawska
        // liczona w kodzie, zakres UTC z zapasem doby).
        let from = (target_date - chrono::Duration::days(1))
            .and_hms_opt(0, 0, 0)
            .expect("północ")
            .and_utc();
        let to = (target_date + chrono::Duration::days(2))
            .and_hms_opt(0, 0, 0)
            .expect("północ")
            .and_utc();
        let events = dbq!(
            fetch_all,
            pool & state.pool,
            EventRow,
            &format!(
                "{EVENT_SELECT} where e.archived_at is null
                   and e.status = 'published' and e.kind = 'competition'
                   and e.starts_at >= $1 and e.starts_at < $2"
            ),
            from,
            to
        )?;
        for event in events {
            let event_date = event
                .starts_at
                .with_timezone(&chrono_tz::Europe::Warsaw)
                .date_naive();
            if event_date != target_date {
                continue;
            }
            events_seen += 1;
            let entered = dbq!(
                fetch_all,
                pool & state.pool,
                (Uuid, Option<String>, Option<String>),
                r#"select ee.athlete_id,
                          coalesce(ee.weight_category, a.weight_category),
                          u.display_name
                   from event_entries ee
                   join users u on u.id = ee.athlete_id
                   left join athletes a on a.user_id = ee.athlete_id
                   where ee.event_id = $1
                     and ee.status in ('confirmed', 'registered')
                     and u.blocked = false and u.archived_at is null
                     and not exists (
                         select 1 from weigh_ins w
                         where w.event_id = ee.event_id
                           and w.athlete_id = ee.athlete_id
                           and w.checkpoint = $2)
                   order by u.display_name"#,
                event.id,
                checkpoint
            )?;
            for (athlete_id, category, _name) in entered {
                let inserted = dbq!(
                    execute,
                    pool & state.pool,
                    r#"insert into weigh_in_reminder_sent (event_id, athlete_id, checkpoint)
                       values ($1, $2, $3) on conflict do nothing"#,
                    event.id,
                    athlete_id,
                    checkpoint
                )?;
                if inserted.rows_affected() == 0 {
                    continue;
                }
                let category_text = match category.as_deref() {
                    Some(category) => format!(" Twoja kategoria: {category} kg."),
                    None => String::new(),
                };
                notify::deliver(
                    state,
                    athlete_id,
                    "weigh_in_reminder",
                    "Ważenie przed zawodami",
                    &format!(
                        "{}: wpisz masę ciała ({}) w aplikacji.{category_text}",
                        event.name,
                        checkpoint_label(checkpoint)
                    ),
                    Some(EntityRef::event(event.id)),
                )
                .await?;
                sent += 1;
            }
        }
    }
    let report = json!({ "enabled": true, "sent": sent, "events": events_seen });
    crate::platform::record_tick(state, "weigh_in_reminders", report.clone()).await;
    Ok(report)
}
