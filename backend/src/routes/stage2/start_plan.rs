use super::*;

#[derive(Deserialize)]
pub(super) struct StepInput {
    pub(super) lift: String,
    pub(super) kind: String,
    pub(super) weight_kg: f64,
    pub(super) reps: Option<i32>,
    pub(super) minutes_before: Option<i32>,
    pub(super) note: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct StartPlanBody {
    pub(super) bar_kg: Option<f64>,
    pub(super) collar_kg: Option<f64>,
    pub(super) notes: Option<String>,
    pub(super) steps: Vec<StepInput>,
}

pub(super) async fn save_start_plan(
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
    // Plan startu to tylko próby deklarowane (maks. 3 na bój);
    // rozgrzewkę planuje się dynamicznie na zawodach, więc kroki
    // warmup od starszych klientów są ignorowane przy zapisie.
    let steps: Vec<&StepInput> = body
        .steps
        .iter()
        .filter(|step| step.kind != "warmup")
        .collect();
    if steps.len() > 6 {
        return Err(AppError::validation(
            "Plan startu może mieć najwyżej 3 próby na bój".into(),
        ));
    }
    // Walidacja sekwencji: maks. 3 próby na bój, próby niemalejące.
    let mut validated: Vec<(String, String, f64, i32, Option<i32>, String)> = Vec::new();
    for lift in ["snatch", "clean_and_jerk"] {
        let lift_pl = if lift == "snatch" {
            "rwania"
        } else {
            "podrzutu"
        };
        let attempts: Vec<&StepInput> = steps
            .iter()
            .copied()
            .filter(|step| step.lift == lift && step.kind == "attempt")
            .collect();
        if attempts.len() > 3 {
            return Err(AppError::validation(format!(
                "Próby {lift_pl}: najwyżej 3 podejścia"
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
    }
    for step in &steps {
        if !["snatch", "clean_and_jerk"].contains(&step.lift.as_str()) || step.kind != "attempt" {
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
                "Trener zapisał Twój plan startu{}. Kolejność podejść i talerze zobaczysz w szczegółach zawodów.",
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
