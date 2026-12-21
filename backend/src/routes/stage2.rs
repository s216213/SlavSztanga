//! Etap 2: plan startu na zawodach (rozgrzewka, próby, talerze),
//! propozycje automatycznej progresji (akceptacja trenera, bez cichej
//! zmiany planu) oraz codzienna gotowość zawodnika z alertami trenera.
//! Powiadomienia wyłącznie personalne przez `crate::notify::deliver`.

use crate::access;
use crate::auth::Actor;
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::notify::{self, EntityRef};
use crate::rules;
use crate::stage2::{self, LoggedSet};
use crate::state::AppState;
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    routing::{get, post, put},
};
use chrono::{DateTime, NaiveDate, Utc};
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::collections::BTreeMap;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/plate-calculator", get(plate_calculator))
        .route("/events/{id}/start-plans", get(start_plans))
        .route(
            "/events/{id}/entries/{athlete_id}/start-plan",
            put(save_start_plan),
        )
        .route("/progression/generate", post(generate_progression))
        .route("/progression/proposals", get(list_proposals))
        .route("/progression/proposals/{id}/accept", post(accept_proposal))
        .route("/progression/proposals/{id}/reject", post(reject_proposal))
        .route("/readiness/check-in", put(check_in).post(check_in))
        .route("/readiness/me", get(my_readiness))
        .route("/readiness/athletes", get(athletes_readiness))
        .route("/readiness/alerts", get(readiness_alerts))
}

// ---------------------------------------------------------------------------
// Kalkulator talerzy
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
struct PlateQuery {
    kg: f64,
    bar_kg: Option<f64>,
    collar_kg: Option<f64>,
}

async fn plate_calculator(
    Ready(_actor): Ready,
    Query(query): Query<PlateQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let kg = validate::kg(query.kg, "Ciężar")?;
    if kg <= 0.0 {
        return Err(AppError::validation(
            "Ciężar musi być większy od zera".into(),
        ));
    }
    let bar = query.bar_kg.unwrap_or(20.0);
    if bar != 15.0 && bar != 20.0 {
        return Err(AppError::validation("Gryf ma 15 albo 20 kg".into()));
    }
    let collar = query.collar_kg.unwrap_or(0.0);
    if !(0.0..=5.0).contains(&collar) {
        return Err(AppError::validation("Zacisk ma od 0 do 5 kg".into()));
    }
    Ok(Json(json!(stage2::plates_per_side(kg, bar, collar))))
}

// ---------------------------------------------------------------------------
// Plan startu na zawodach
// ---------------------------------------------------------------------------

#[derive(sqlx::FromRow)]
struct EventHead {
    coach_id: Uuid,
    name: String,
    kind: String,
    status: String,
}

async fn load_event_head(state: &AppState, id: Uuid) -> Result<EventHead, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        EventHead,
        "select coach_id, name, kind, status from events where id = $1 and archived_at is null",
        id
    )?
    .ok_or(AppError::NotFound)
}

fn can_manage(actor: &Actor, event: &EventHead) -> bool {
    actor.preview_as.is_none() && actor.is_staff() && (actor.can_manage_coach(event.coach_id))
}

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
struct StepRow {
    lift: String,
    kind: String,
    sort_order: i32,
    weight_kg: f64,
    reps: i32,
    minutes_before: Option<i32>,
    note: String,
}

#[derive(sqlx::FromRow)]
struct EntryHead {
    athlete_id: Uuid,
    display_name: String,
    status: String,
    declared_snatch_kg: Option<f64>,
    declared_clean_and_jerk_kg: Option<f64>,
    sex: Option<String>,
}

async fn record_and_form(
    state: &AppState,
    athlete_id: Uuid,
    lift: &str,
) -> Result<(Option<f64>, Option<f64>), AppError> {
    let record: Option<f64> = dbq!(
        scalar_null,
        pool & state.pool,
        r#"select max(weight_kg) from personal_records
           where athlete_id = $1 and lift = $2 and archived_at is null"#,
        athlete_id,
        lift
    )?;
    let since = rules::warsaw_now().date_naive() - chrono::Duration::days(60);
    let form: Option<f64> = dbq!(
        scalar_null,
        pool & state.pool,
        r#"select max(s.weight_kg) from log_sets s
           join workout_logs l on l.id = s.log_id
           join exercises e on e.id = s.exercise_id
           where l.athlete_id = $1 and e.record_lift = $2
             and s.success and not s.skipped and s.reps >= 1
             and l.session_date >= $3"#,
        athlete_id,
        lift,
        since
    )?;
    Ok((record, form))
}

async fn start_plan_json(
    state: &AppState,
    event_id: Uuid,
    entry: &EntryHead,
) -> Result<serde_json::Value, AppError> {
    let saved: Option<(f64, f64, String, DateTime<Utc>)> = dbq!(
        fetch_optional,
        pool & state.pool,
        (f64, f64, String, DateTime<Utc>),
        r#"select bar_kg, collar_kg, notes, updated_at from event_start_plans
           where event_id = $1 and athlete_id = $2"#,
        event_id,
        entry.athlete_id
    )?;
    let (bar_kg, collar_kg, notes, updated_at) = match saved {
        Some((bar, collar, notes, updated)) => (bar, collar, notes, Some(updated)),
        None => (
            if entry.sex.as_deref() == Some("female") {
                15.0
            } else {
                20.0
            },
            2.5,
            String::new(),
            None,
        ),
    };
    let steps = dbq!(
        fetch_all,
        pool & state.pool,
        StepRow,
        r#"select lift, kind, sort_order, weight_kg, reps, minutes_before, note
           from event_start_steps
           where event_id = $1 and athlete_id = $2
           order by lift, kind desc, sort_order"#,
        event_id,
        entry.athlete_id
    )?;
    let mut suggestions = Vec::new();
    for lift in ["snatch", "clean_and_jerk"] {
        let (record, form) = record_and_form(state, entry.athlete_id, lift).await?;
        suggestions.push(stage2::attempt_suggestion(lift, record, form, bar_kg));
    }
    let steps_json: Vec<serde_json::Value> = steps
        .iter()
        .map(|step| {
            let mut value = serde_json::to_value(step).unwrap_or_else(|_| json!({}));
            if let Some(object) = value.as_object_mut() {
                object.insert(
                    "plates".into(),
                    json!(stage2::plates_per_side(step.weight_kg, bar_kg, collar_kg)),
                );
            }
            value
        })
        .collect();
    Ok(json!({
        "athlete_id": entry.athlete_id,
        "display_name": entry.display_name,
        "entry_status": entry.status,
        "declared_snatch_kg": entry.declared_snatch_kg,
        "declared_clean_and_jerk_kg": entry.declared_clean_and_jerk_kg,
        "bar_kg": bar_kg,
        "collar_kg": collar_kg,
        "notes": notes,
        "saved": updated_at.is_some(),
        "updated_at": updated_at,
        "steps": steps_json,
        "suggestions": suggestions,
    }))
}

async fn start_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = load_event_head(&state, id).await?;
    let manage = can_manage(&actor, &event);
    let me = actor.effective_id();
    let entries = dbq!(
        fetch_all,
        pool & state.pool,
        EntryHead,
        r#"select ee.athlete_id, u.display_name, ee.status,
                  ee.declared_snatch_kg, ee.declared_clean_and_jerk_kg, u.sex
           from event_entries ee join users u on u.id = ee.athlete_id
           where ee.event_id = $1 order by u.display_name"#,
        id
    )?;
    if !manage && !entries.iter().any(|entry| entry.athlete_id == me) {
        // Zawodnik bez zgłoszenia nie widzi planów startu innych.
        return Err(AppError::NotFound);
    }
    let mut plans = Vec::new();
    for entry in &entries {
        if manage || entry.athlete_id == me {
            plans.push(start_plan_json(&state, id, entry).await?);
        }
    }
    Ok(Json(json!({
        "event_id": id,
        "event_name": event.name,
        "kind": event.kind,
        "event_status": event.status,
        "can_manage": manage,
        "plans": plans,
    })))
}

#[derive(Deserialize)]
struct StepInput {
    lift: String,
    kind: String,
    weight_kg: f64,
    reps: Option<i32>,
    minutes_before: Option<i32>,
    note: Option<String>,
}

#[derive(Deserialize)]
struct StartPlanBody {
    bar_kg: Option<f64>,
    collar_kg: Option<f64>,
    notes: Option<String>,
    steps: Vec<StepInput>,
}

async fn save_start_plan(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, athlete_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<StartPlanBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let event = load_event_head(&state, id).await?;
    if !can_manage(&actor, &event) {
        return Err(AppError::Forbidden);
    }
    let entry = dbq!(
        fetch_optional,
        pool & state.pool,
        EntryHead,
        r#"select ee.athlete_id, u.display_name, ee.status,
                  ee.declared_snatch_kg, ee.declared_clean_and_jerk_kg, u.sex
           from event_entries ee join users u on u.id = ee.athlete_id
           where ee.event_id = $1 and ee.athlete_id = $2"#,
        id,
        athlete_id
    )?
    .ok_or(AppError::NotFound)?;
    let bar = body.bar_kg.unwrap_or(20.0);
    if bar != 15.0 && bar != 20.0 {
        return Err(AppError::validation("Gryf ma 15 albo 20 kg".into()));
    }
    let collar = body.collar_kg.unwrap_or(2.5);
    if !(0.0..=5.0).contains(&collar) {
        return Err(AppError::validation("Zacisk ma od 0 do 5 kg".into()));
    }
    if body.steps.len() > 48 {
        return Err(AppError::validation(
            "Plan startu może mieć najwyżej 48 kroków".into(),
        ));
    }
    // Walidacja sekwencji: maks. 3 próby na bój, próby niemalejące,
    // rozgrzewka lżejsza od pierwszej próby.
    let mut validated: Vec<(String, String, f64, i32, Option<i32>, String)> = Vec::new();
    for lift in ["snatch", "clean_and_jerk"] {
        let lift_pl = if lift == "snatch" {
            "rwania"
        } else {
            "podrzutu"
        };
        let attempts: Vec<&StepInput> = body
            .steps
            .iter()
            .filter(|step| step.lift == lift && step.kind == "attempt")
            .collect();
        let warmup: Vec<&StepInput> = body
            .steps
            .iter()
            .filter(|step| step.lift == lift && step.kind == "warmup")
            .collect();
        if attempts.len() > 3 {
            return Err(AppError::validation(format!(
                "Próby {lift_pl}: najwyżej 3 podejścia"
            )));
        }
        if warmup.len() > 12 {
            return Err(AppError::validation(format!(
                "Rozgrzewka {lift_pl}: najwyżej 12 kroków"
            )));
        }
        let mut previous = 0.0;
        for attempt in &attempts {
            let kg = validate::kg(attempt.weight_kg, "Próba")?;
            if kg <= 0.0 || kg < previous {
                return Err(AppError::validation(format!(
                    "Próby {lift_pl} muszą rosnąć (kolejna nie może być lżejsza)"
                )));
            }
            previous = kg;
        }
        if let Some(first) = attempts.first() {
            for step in &warmup {
                if step.weight_kg >= first.weight_kg {
                    return Err(AppError::validation(format!(
                        "Rozgrzewka {lift_pl} ma być lżejsza od pierwszej próby"
                    )));
                }
            }
        }
    }
    for step in &body.steps {
        if !["snatch", "clean_and_jerk"].contains(&step.lift.as_str())
            || !["warmup", "attempt"].contains(&step.kind.as_str())
        {
            return Err(AppError::validation(
                "Nieznany bój albo rodzaj kroku".into(),
            ));
        }
        let kg = validate::kg(step.weight_kg, "Ciężar kroku")?;
        if kg <= 0.0 {
            return Err(AppError::validation(
                "Ciężar kroku musi być większy od zera".into(),
            ));
        }
        let reps = validate::positive_int(step.reps.unwrap_or(1), 1, 20, "Powtórzenia")?;
        let minutes = match step.minutes_before {
            None => None,
            Some(value) => Some(validate::positive_int(value, 0, 240, "Minuty przed próbą")?),
        };
        let note = validate::trimmed(step.note.as_deref().unwrap_or(""), 0, 200, "Notatka kroku")?;
        validated.push((
            step.lift.clone(),
            step.kind.clone(),
            kg,
            reps,
            minutes,
            note,
        ));
    }
    let notes = validate::trimmed(
        body.notes.as_deref().unwrap_or(""),
        0,
        1000,
        "Notatki planu startu",
    )?;

    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"insert into event_start_plans (event_id, athlete_id, bar_kg, collar_kg, notes, updated_by)
           values ($1, $2, $3, $4, $5, $6)
           on conflict (event_id, athlete_id) do update set
               bar_kg = excluded.bar_kg, collar_kg = excluded.collar_kg,
               notes = excluded.notes, updated_by = excluded.updated_by,
               updated_at = now()"#,
        id,
        athlete_id,
        bar,
        collar,
        &notes,
        actor.id
    )?;
    dbq!(
        execute,
        tx tx,
        "delete from event_start_steps where event_id = $1 and athlete_id = $2",
        id,
        athlete_id
    )?;
    let mut counters: BTreeMap<(String, String), i32> = BTreeMap::new();
    for (lift, kind, kg, reps, minutes, note) in &validated {
        let counter = counters.entry((lift.clone(), kind.clone())).or_insert(0);
        *counter += 1;
        dbq!(
            execute,
            tx tx,
            r#"insert into event_start_steps
                   (id, event_id, athlete_id, lift, kind, sort_order, weight_kg, reps, minutes_before, note)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)"#,
            Uuid::new_v4(),
            id,
            athlete_id,
            lift,
            kind,
            *counter,
            kg,
            reps,
            minutes,
            note
        )?;
    }
    // Pierwsza próba synchronizuje deklarację zgłoszenia.
    let first_attempt = |lift: &str| {
        validated
            .iter()
            .find(|(l, k, ..)| l == lift && k == "attempt")
            .map(|(_, _, kg, ..)| *kg)
    };
    if let Some(kg) = first_attempt("snatch") {
        dbq!(
            execute,
            tx tx,
            "update event_entries set declared_snatch_kg = $3, updated_at = now() where event_id = $1 and athlete_id = $2",
            id,
            athlete_id,
            kg
        )?;
    }
    if let Some(kg) = first_attempt("clean_and_jerk") {
        dbq!(
            execute,
            tx tx,
            "update event_entries set declared_clean_and_jerk_kg = $3, updated_at = now() where event_id = $1 and athlete_id = $2",
            id,
            athlete_id,
            kg
        )?;
    }
    access::audit_tx(
        &mut tx,
        actor.id,
        "save",
        "event_start_plan",
        Some(id),
        json!({"athlete_id": athlete_id, "steps": validated.len(), "bar_kg": bar}),
    )
    .await?;
    tx.commit().await?;

    if athlete_id != actor.id {
        let summary = ["snatch", "clean_and_jerk"]
            .iter()
            .filter_map(|lift| {
                let attempts: Vec<String> = validated
                    .iter()
                    .filter(|(l, k, ..)| l == lift && k == "attempt")
                    .map(|(_, _, kg, ..)| format!("{kg:.0}"))
                    .collect();
                if attempts.is_empty() {
                    None
                } else {
                    Some(format!(
                        "{} {} kg",
                        if *lift == "snatch" {
                            "rwanie"
                        } else {
                            "podrzut"
                        },
                        attempts.join(" / ")
                    ))
                }
            })
            .collect::<Vec<_>>()
            .join(", ");
        notify::deliver(
            &state,
            athlete_id,
            "start_plan",
            &format!("Plan startu: {}", event.name),
            &format!(
                "Trener zapisał Twój plan startu{}. Rozgrzewkę, kolejność podejść i talerze zobaczysz w szczegółach zawodów.",
                if summary.is_empty() {
                    String::new()
                } else {
                    format!(" ({summary})")
                }
            ),
            Some(EntityRef::event(id)),
        )
        .await?;
    }
    let entry = EntryHead {
        declared_snatch_kg: first_attempt("snatch").or(entry.declared_snatch_kg),
        declared_clean_and_jerk_kg: first_attempt("clean_and_jerk")
            .or(entry.declared_clean_and_jerk_kg),
        ..entry
    };
    Ok(Json(json!({
        "plan": start_plan_json(&state, id, &entry).await?,
    })))
}

// ---------------------------------------------------------------------------
// Automatyczna progresja (propozycje do akceptacji trenera)
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
struct ProposalRow {
    id: Uuid,
    coach_id: Uuid,
    athlete_id: Uuid,
    athlete_name: String,
    exercise_id: Uuid,
    exercise_name: String,
    current_kg: f64,
    proposed_kg: f64,
    delta_kg: f64,
    delta_percent: f64,
    direction: String,
    rationale: String,
    success_sets: i32,
    failed_sets: i32,
    success_rate: f64,
    based_from: NaiveDate,
    based_to: NaiveDate,
    status: String,
    applied_assignments: i32,
    created_at: DateTime<Utc>,
    decided_at: Option<DateTime<Utc>>,
}

const PROPOSAL_SELECT: &str = r#"select p.id, p.coach_id, p.athlete_id,
       u.display_name as athlete_name, p.exercise_id, e.name as exercise_name,
       p.current_kg, p.proposed_kg, p.delta_kg, p.delta_percent, p.direction,
       p.rationale, p.success_sets, p.failed_sets, p.success_rate,
       p.based_from, p.based_to, p.status, p.applied_assignments,
       p.created_at, p.decided_at
   from progression_proposals p
   join users u on u.id = p.athlete_id
   join exercises e on e.id = p.exercise_id"#;

async fn scoped_athlete_ids(
    state: &AppState,
    actor: &Actor,
    only: Option<Uuid>,
) -> Result<Vec<(Uuid, Uuid)>, AppError> {
    // (athlete_id, coach_id)
    if let Some(athlete_id) = only {
        let athlete = access::require_athlete(state, actor, athlete_id).await?;
        return Ok(vec![(athlete.user_id, athlete.coach_id)]);
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        r#"select a.user_id, a.coach_id from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(rows)
}

#[derive(Deserialize, Default)]
struct GenerateBody {
    athlete_id: Option<Uuid>,
}

async fn generate_progression(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<GenerateBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let athletes = scoped_athlete_ids(&state, &actor, body.athlete_id).await?;
    let today = rules::warsaw_now().date_naive();
    let from = today - chrono::Duration::days(13);
    let mut created = 0_i64;
    let mut updated = 0_i64;
    for (athlete_id, coach_id) in &athletes {
        let rows = dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String, f64, i32, bool, Option<f64>),
            r#"select s.exercise_id, e.name, s.weight_kg, s.reps, s.success, s.rpe
               from log_sets s
               join workout_logs l on l.id = s.log_id
               join exercises e on e.id = s.exercise_id
               where l.athlete_id = $1 and l.session_date >= $2 and l.session_date <= $3
                 and not s.skipped and s.weight_kg > 0 and s.reps >= 1
               order by e.name, l.session_date, s.set_index"#,
            athlete_id,
            from,
            today
        )?;
        let mut by_exercise: BTreeMap<Uuid, (String, Vec<LoggedSet>)> = BTreeMap::new();
        for (exercise_id, name, kg, reps, success, rpe) in rows {
            by_exercise
                .entry(exercise_id)
                .or_insert_with(|| (name, Vec::new()))
                .1
                .push(LoggedSet {
                    weight_kg: kg,
                    reps,
                    success,
                    rpe,
                });
        }
        for (exercise_id, (name, sets)) in by_exercise {
            let Some(decision) = stage2::progression_decision(&name, &sets) else {
                continue;
            };
            // Nie wskrzeszaj tej samej propozycji po decyzji trenera
            // w bieżącym oknie analizy.
            let decided_same: i64 = dbq!(
                scalar_one,
                pool & state.pool,
                r#"select count(*) from progression_proposals
                   where athlete_id = $1 and exercise_id = $2 and status <> 'pending'
                     and based_from >= $3 and current_kg = $4 and proposed_kg = $5"#,
                athlete_id,
                exercise_id,
                from,
                decision.current_kg,
                decision.proposed_kg
            )?;
            if decided_same > 0 {
                continue;
            }
            let pending: Option<Uuid> = dbq!(
                scalar_opt,
                pool & state.pool,
                r#"select id from progression_proposals
                   where athlete_id = $1 and exercise_id = $2 and status = 'pending'"#,
                athlete_id,
                exercise_id
            )?;
            if let Some(proposal_id) = pending {
                dbq!(
                    execute,
                    pool & state.pool,
                    r#"update progression_proposals set coach_id = $2, current_kg = $3,
                           proposed_kg = $4, delta_kg = $5, delta_percent = $6,
                           direction = $7, rationale = $8, success_sets = $9,
                           failed_sets = $10, success_rate = $11, based_from = $12,
                           based_to = $13, updated_at = now()
                       where id = $1"#,
                    proposal_id,
                    coach_id,
                    decision.current_kg,
                    decision.proposed_kg,
                    decision.delta_kg,
                    decision.delta_percent,
                    decision.direction,
                    &decision.rationale,
                    decision.success_sets,
                    decision.failed_sets,
                    decision.success_rate,
                    from,
                    today
                )?;
                updated += 1;
            } else {
                let proposal_id = Uuid::new_v4();
                dbq!(
                    execute,
                    pool & state.pool,
                    r#"insert into progression_proposals
                           (id, coach_id, athlete_id, exercise_id, current_kg, proposed_kg,
                            delta_kg, delta_percent, direction, rationale, success_sets,
                            failed_sets, success_rate, based_from, based_to)
                       values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15)"#,
                    proposal_id,
                    coach_id,
                    athlete_id,
                    exercise_id,
                    decision.current_kg,
                    decision.proposed_kg,
                    decision.delta_kg,
                    decision.delta_percent,
                    decision.direction,
                    &decision.rationale,
                    decision.success_sets,
                    decision.failed_sets,
                    decision.success_rate,
                    from,
                    today
                )?;
                access::audit(
                    &state,
                    actor.id,
                    "generate",
                    "progression_proposal",
                    Some(proposal_id),
                    json!({
                        "athlete_id": athlete_id,
                        "exercise_id": exercise_id,
                        "direction": decision.direction,
                        "current_kg": decision.current_kg,
                        "proposed_kg": decision.proposed_kg,
                    }),
                )
                .await?;
                created += 1;
            }
        }
    }
    Ok(Json(json!({
        "created": created,
        "updated": updated,
        "based_from": from,
        "based_to": today,
        "note": "Propozycje nie zmieniają planu — dopiero akceptacja trenera stosuje ciężar w przypisaniach na najbliższe 7 dni.",
    })))
}

#[derive(Deserialize)]
struct ProposalQuery {
    status: Option<String>,
    athlete_id: Option<Uuid>,
}

async fn list_proposals(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ProposalQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let status = query.status.as_deref().unwrap_or("pending");
    if !["pending", "accepted", "rejected", "all"].contains(&status) {
        return Err(AppError::validation("Nieznany status propozycji".into()));
    }
    let staff = actor.is_staff() && actor.preview_as.is_none();
    let athlete_filter = if staff {
        query.athlete_id
    } else {
        Some(actor.effective_id())
    };
    if let Some(athlete_id) = athlete_filter {
        access::require_athlete(&state, &actor, athlete_id).await?;
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ProposalRow,
        &format!(
            "{PROPOSAL_SELECT}
             where ($1 = 'all' or p.status = $1)
               and ($2::bool or p.coach_id = $3 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $3 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))
               and ($4::uuid is null or p.athlete_id = $4)
             order by p.created_at desc limit 200"
        ),
        status,
        actor.is_superadmin() || !staff,
        actor.id,
        athlete_filter
    )?;
    Ok(Json(json!({"proposals": rows})))
}

async fn load_proposal(state: &AppState, id: Uuid) -> Result<ProposalRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        ProposalRow,
        &format!("{PROPOSAL_SELECT} where p.id = $1"),
        id
    )?
    .ok_or(AppError::NotFound)
}

fn require_proposal_coach(actor: &Actor, proposal: &ProposalRow) -> Result<(), AppError> {
    if actor.preview_as.is_some() || !actor.is_staff() {
        return Err(AppError::Forbidden);
    }
    if actor.can_manage_coach(proposal.coach_id) {
        Ok(())
    } else {
        Err(AppError::NotFound)
    }
}

/// Akceptacja stosuje ciężar wyłącznie w przypisaniach zawodnika na
/// najbliższe 7 dni zawierających ćwiczenie: plan jest klonowany, więc
/// wspólny szablon i plany innych zawodników zostają bez zmian.
async fn accept_proposal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let proposal = load_proposal(&state, id).await?;
    require_proposal_coach(&actor, &proposal)?;
    if proposal.status != "pending" {
        return Err(AppError::validation(
            "Ta propozycja została już rozstrzygnięta".into(),
        ));
    }
    let today = rules::warsaw_now().date_naive();
    let until = today + chrono::Duration::days(7);
    let assignments = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, NaiveDate, String),
        r#"select distinct pa.id, pa.plan_id, pa.assigned_date, p.name
           from plan_assignments pa
           join plans p on p.id = pa.plan_id and p.archived_at is null
           join plan_items pi on pi.plan_id = pa.plan_id and pi.exercise_id = $4
           where pa.athlete_id = $1 and pa.archived_at is null
             and pa.assigned_date > $2 and pa.assigned_date <= $3
           order by pa.assigned_date"#,
        proposal.athlete_id,
        today,
        until,
        proposal.exercise_id
    )?;
    let mut tx = state.pool.begin().await?;
    let mut applied = 0_i32;
    if proposal.direction != "hold" {
        for (assignment_id, plan_id, _date, plan_name) in &assignments {
            let new_plan_id = Uuid::new_v4();
            dbq!(
                execute,
                tx tx,
                r#"insert into plans (id, coach_id, name, kind, notes)
                   select $1, coach_id, $3, 'day', notes from plans where id = $2"#,
                new_plan_id,
                plan_id,
                format!("{plan_name} · progresja")
            )?;
            dbq!(
                execute,
                tx tx,
                r#"insert into plan_items
                       (plan_id, exercise_id, sort_order, sets, reps, load_type,
                        load_value, percent_basis, rest_seconds, notes,
                        percent_exercise_id, tempo, complex_key, set_loads, section)
                   select $2, exercise_id, sort_order, sets, reps,
                          load_type, load_value, percent_basis, rest_seconds, notes,
                          percent_exercise_id, tempo, complex_key, set_loads, section
                   from plan_items where plan_id = $1"#,
                plan_id,
                new_plan_id
            )?;
            dbq!(
                execute,
                tx tx,
                r#"update plan_items set load_type = 'kg', load_value = $3,
                       percent_basis = null, percent_exercise_id = null, set_loads = ''
                   where plan_id = $1 and exercise_id = $2"#,
                new_plan_id,
                proposal.exercise_id,
                proposal.proposed_kg
            )?;
            dbq!(
                execute,
                tx tx,
                "update plan_assignments set plan_id = $2 where id = $1",
                assignment_id,
                new_plan_id
            )?;
            applied += 1;
        }
    }
    dbq!(
        execute,
        tx tx,
        r#"update progression_proposals set status = 'accepted',
               applied_assignments = $2, decided_by = $3, decided_at = now(),
               updated_at = now()
           where id = $1 and status = 'pending'"#,
        id,
        applied,
        actor.id
    )?;
    access::audit_tx(
        &mut tx,
        actor.id,
        "accept",
        "progression_proposal",
        Some(id),
        json!({
            "athlete_id": proposal.athlete_id,
            "exercise_id": proposal.exercise_id,
            "proposed_kg": proposal.proposed_kg,
            "applied_assignments": applied,
        }),
    )
    .await?;
    tx.commit().await?;
    if proposal.athlete_id != actor.id {
        notify::deliver(
            &state,
            proposal.athlete_id,
            "progression",
            "Progresja na następny tydzień",
            &format!(
                "{}: {} kg → {} kg. {}",
                proposal.exercise_name,
                fmt_kg(proposal.current_kg),
                fmt_kg(proposal.proposed_kg),
                if applied > 0 {
                    format!(
                        "Trener zastosował zmianę w {applied} przypisaniach na najbliższe 7 dni."
                    )
                } else if proposal.direction == "hold" {
                    "Trener potwierdził utrzymanie ciężaru.".to_string()
                } else {
                    "Trener zaakceptował ciężar — wejdzie do kolejnych planów.".to_string()
                }
            ),
            Some(EntityRef::athlete(proposal.athlete_id)),
        )
        .await?;
    }
    Ok(Json(json!({
        "proposal": load_proposal(&state, id).await?,
        "applied_assignments": applied,
    })))
}

async fn reject_proposal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let proposal = load_proposal(&state, id).await?;
    require_proposal_coach(&actor, &proposal)?;
    if proposal.status != "pending" {
        return Err(AppError::validation(
            "Ta propozycja została już rozstrzygnięta".into(),
        ));
    }
    dbq!(
        execute,
        pool & state.pool,
        r#"update progression_proposals set status = 'rejected',
               decided_by = $2, decided_at = now(), updated_at = now()
           where id = $1 and status = 'pending'"#,
        id,
        actor.id
    )?;
    access::audit(
        &state,
        actor.id,
        "reject",
        "progression_proposal",
        Some(id),
        json!({"athlete_id": proposal.athlete_id, "exercise_id": proposal.exercise_id}),
    )
    .await?;
    Ok(Json(json!({"proposal": load_proposal(&state, id).await?})))
}

fn fmt_kg(value: f64) -> String {
    if value.fract() == 0.0 {
        format!("{value:.0}")
    } else {
        format!("{value:.1}").replace('.', ",")
    }
}

// ---------------------------------------------------------------------------
// Gotowość zawodnika
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
struct CheckinRow {
    id: Uuid,
    athlete_id: Uuid,
    athlete_name: String,
    checkin_date: NaiveDate,
    sleep_hours: f64,
    sleep_quality: i16,
    pain: i16,
    fatigue: i16,
    score: i32,
    note: String,
    updated_at: DateTime<Utc>,
}

const CHECKIN_SELECT: &str = r#"select c.id, c.athlete_id, u.display_name as athlete_name,
       c.checkin_date, c.sleep_hours, c.sleep_quality, c.pain, c.fatigue,
       c.score, c.note, c.updated_at
   from readiness_checkins c join users u on u.id = c.athlete_id"#;

fn checkin_json(row: &CheckinRow, include_note: bool) -> serde_json::Value {
    let result = stage2::readiness(
        row.sleep_hours,
        i32::from(row.sleep_quality),
        i32::from(row.pain),
        i32::from(row.fatigue),
    );
    let mut value = serde_json::to_value(row).unwrap_or_else(|_| json!({}));
    if let Some(object) = value.as_object_mut() {
        object.insert("alert".into(), json!(result.alert));
        object.insert("alert_reasons".into(), json!(result.reasons));
        if !include_note {
            object.remove("note");
        }
    }
    value
}

#[derive(Deserialize)]
struct CheckinBody {
    date: Option<String>,
    sleep_hours: f64,
    sleep_quality: i32,
    pain: i32,
    fatigue: i32,
    note: Option<String>,
}

async fn check_in(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<CheckinBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let athlete = access::load_athlete(&state, actor.id)
        .await?
        .ok_or(AppError::Forbidden)?;
    let today = rules::warsaw_now().date_naive();
    let date = match &body.date {
        Some(raw) => validate::date(raw)?,
        None => today,
    };
    if date > today || date < today - chrono::Duration::days(7) {
        return Err(AppError::validation(
            "Check-in można zapisać na dziś albo do 7 dni wstecz".into(),
        ));
    }
    if !body.sleep_hours.is_finite() || !(0.0..=16.0).contains(&body.sleep_hours) {
        return Err(AppError::validation("Sen: podaj godziny od 0 do 16".into()));
    }
    let sleep_hours = rules::round2(body.sleep_hours);
    let quality = validate::positive_int(body.sleep_quality, 1, 5, "Jakość snu")?;
    let pain = validate::positive_int(body.pain, 1, 5, "Ból")?;
    let fatigue = validate::positive_int(body.fatigue, 1, 5, "Zmęczenie")?;
    let note = validate::trimmed(body.note.as_deref().unwrap_or(""), 0, 500, "Notatka")?;
    let result = stage2::readiness(sleep_hours, quality, pain, fatigue);

    let previous = dbq!(
        fetch_optional,
        pool & state.pool,
        CheckinRow,
        &format!("{CHECKIN_SELECT} where c.athlete_id = $1 and c.checkin_date = $2"),
        athlete.user_id,
        date
    )?;
    let previous_alert = previous.as_ref().is_some_and(|row| {
        stage2::readiness(
            row.sleep_hours,
            i32::from(row.sleep_quality),
            i32::from(row.pain),
            i32::from(row.fatigue),
        )
        .alert
    });
    let checkin_id = previous
        .as_ref()
        .map(|row| row.id)
        .unwrap_or_else(Uuid::new_v4);
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into readiness_checkins
               (id, athlete_id, checkin_date, sleep_hours, sleep_quality, pain, fatigue, score, note)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9)
           on conflict (athlete_id, checkin_date) do update set
               sleep_hours = excluded.sleep_hours,
               sleep_quality = excluded.sleep_quality,
               pain = excluded.pain, fatigue = excluded.fatigue,
               score = excluded.score, note = excluded.note,
               updated_at = now()"#,
        checkin_id,
        athlete.user_id,
        date,
        sleep_hours,
        i16::try_from(quality).unwrap_or(3),
        i16::try_from(pain).unwrap_or(1),
        i16::try_from(fatigue).unwrap_or(1),
        result.score,
        &note
    )?;
    // Audyt bez treści notatki — tylko wartości i wynik.
    access::audit(
        &state,
        actor.id,
        if previous.is_some() {
            "update"
        } else {
            "create"
        },
        "readiness_checkin",
        Some(checkin_id),
        json!({
            "date": date,
            "sleep_hours": sleep_hours,
            "sleep_quality": quality,
            "pain": pain,
            "fatigue": fatigue,
            "score": result.score,
            "alert": result.alert,
        }),
    )
    .await?;
    let worsened = previous
        .as_ref()
        .is_some_and(|row| result.score < row.score);
    let mut notified_coach = false;
    if result.alert && (!previous_alert || worsened) {
        notify::deliver(
            &state,
            athlete.coach_id,
            "readiness_alert",
            &format!("Gotowość: {}", athlete.display_name),
            &format!(
                "{} — wynik gotowości {}/100 ({}). Sprawdź sekcję gotowości przed treningiem.",
                athlete.display_name,
                result.score,
                result.reasons.join(", ")
            ),
            Some(EntityRef::athlete(athlete.user_id)),
        )
        .await?;
        notified_coach = true;
    }
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        CheckinRow,
        &format!("{CHECKIN_SELECT} where c.athlete_id = $1 and c.checkin_date = $2"),
        athlete.user_id,
        date
    )?
    .ok_or(AppError::NotFound)?;
    Ok(Json(json!({
        "checkin": checkin_json(&row, true),
        "notified_coach": notified_coach,
    })))
}

#[derive(Deserialize)]
struct DaysQuery {
    days: Option<i64>,
    athlete_id: Option<Uuid>,
}

fn days_range(query: &DaysQuery) -> (NaiveDate, NaiveDate) {
    let today = rules::warsaw_now().date_naive();
    let days = query.days.unwrap_or(30).clamp(1, 180);
    (today - chrono::Duration::days(days - 1), today)
}

async fn my_readiness(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<DaysQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = if actor.is_staff() && actor.preview_as.is_none() {
        match query.athlete_id {
            Some(id) => {
                access::require_athlete(&state, &actor, id).await?;
                id
            }
            None => actor.id,
        }
    } else {
        actor.effective_id()
    };
    access::require_athlete(&state, &actor, athlete_id).await?;
    let (from, to) = days_range(&query);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        CheckinRow,
        &format!(
            "{CHECKIN_SELECT} where c.athlete_id = $1
               and c.checkin_date >= $2 and c.checkin_date <= $3
             order by c.checkin_date"
        ),
        athlete_id,
        from,
        to
    )?;
    let today = rules::warsaw_now().date_naive();
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "from": from,
        "to": to,
        "today": rows.iter().find(|row| row.checkin_date == today).map(|row| checkin_json(row, true)),
        "history": rows.iter().map(|row| checkin_json(row, true)).collect::<Vec<_>>(),
    })))
}

async fn athletes_readiness(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<DaysQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    let athletes = scoped_athlete_ids(&state, &actor, query.athlete_id).await?;
    let (from, to) = days_range(&query);
    let mut out = Vec::new();
    for (athlete_id, _coach_id) in athletes {
        let athlete = access::require_athlete(&state, &actor, athlete_id).await?;
        let rows = dbq!(
            fetch_all,
            pool & state.pool,
            CheckinRow,
            &format!(
                "{CHECKIN_SELECT} where c.athlete_id = $1
                   and c.checkin_date >= $2 and c.checkin_date <= $3
                 order by c.checkin_date"
            ),
            athlete_id,
            from,
            to
        )?;
        let latest = rows.last();
        let average = if rows.is_empty() {
            None
        } else {
            Some(rules::round2(
                rows.iter().map(|row| f64::from(row.score)).sum::<f64>() / rows.len() as f64,
            ))
        };
        out.push(json!({
            "athlete_id": athlete_id,
            "display_name": athlete.display_name,
            "group_name": athlete.group_name,
            "latest": latest.map(|row| checkin_json(row, true)),
            "average_score": average,
            "checkins": rows.len(),
            "history": rows.iter().map(|row| checkin_json(row, true)).collect::<Vec<_>>(),
        }));
    }
    // Najsłabsza gotowość na górze; brak check-inu na końcu.
    out.sort_by(|a, b| {
        let score =
            |value: &serde_json::Value| value["latest"]["score"].as_i64().unwrap_or(i64::MAX);
        score(a).cmp(&score(b))
    });
    Ok(Json(json!({"from": from, "to": to, "athletes": out})))
}

async fn readiness_alerts(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    let athletes = scoped_athlete_ids(&state, &actor, None).await?;
    let today = rules::warsaw_now().date_naive();
    let since = today - chrono::Duration::days(1);
    let mut alerts = Vec::new();
    for (athlete_id, _coach_id) in athletes {
        let latest = dbq!(
            fetch_optional,
            pool & state.pool,
            CheckinRow,
            &format!(
                "{CHECKIN_SELECT} where c.athlete_id = $1 and c.checkin_date >= $2
                 order by c.checkin_date desc limit 1"
            ),
            athlete_id,
            since
        )?;
        if let Some(row) = latest {
            let value = checkin_json(&row, false);
            if value["alert"].as_bool().unwrap_or(false) {
                alerts.push(json!({
                    "athlete_id": row.athlete_id,
                    "display_name": row.athlete_name,
                    "kind": "readiness",
                    "severity": "danger",
                    "title": "Niska gotowość",
                    "detail": format!(
                        "{}: wynik {}/100 ({})",
                        row.athlete_name,
                        row.score,
                        value["alert_reasons"]
                            .as_array()
                            .map(|reasons| reasons
                                .iter()
                                .filter_map(|reason| reason.as_str())
                                .collect::<Vec<_>>()
                                .join(", "))
                            .unwrap_or_default()
                    ),
                    "date": row.checkin_date,
                    "checkin": value,
                }));
            }
        }
    }
    Ok(Json(json!({"alerts": alerts})))
}
