use super::*;

pub(super) async fn create_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewLog>,
) -> Result<Json<LogWrite>, AppError> {
    Ok(Json(write_log(&state, &actor, body).await?))
}

pub(super) async fn sync_logs(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<SyncBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    if body.logs.len() > 30 {
        return Err(AppError::validation(
            "Jednorazowo można wysłać do 30 treningów".into(),
        ));
    }
    let mut results = Vec::new();
    for log in body.logs {
        let client_id = log.client_id;
        match write_log(&state, &actor, log).await {
            Ok(written) => results.push(json!({
                "client_id": client_id,
                "status": "ok",
                "log_id": written.log.id,
                "pr_candidates": written.pr_candidates,
                "achievements": written.achievements,
            })),
            // Błąd jednego wpisu nie blokuje reszty kolejki; kod mówi
            // klientowi, co dalej (np. assignment_gone = dosyłać jako
            // trening wolny, validation = wpis wymaga poprawki).
            Err(err) => results.push(json!({
                "client_id": client_id,
                "status": "error",
                "code": err.code(),
                "error": err.public_message(),
            })),
        }
    }
    Ok(Json(json!({"results": results})))
}

pub(super) async fn write_log(
    state: &AppState,
    actor: &Actor,
    body: NewLog,
) -> Result<LogWrite, AppError> {
    let athlete_id = resolve_athlete(state, actor, body.athlete_id).await?;
    let athlete = require_athlete(state, actor, athlete_id).await?;
    let date = validate::date(&body.date)?;
    let staff_for_other = actor.is_staff() && athlete_id != actor.id;
    if !staff_for_other {
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        let now = rules::warsaw_now();
        let allowed = date <= now.date_naive()
            || rules::date_is_visible_at_hour(
                visibility,
                now,
                date,
                crate::flags::plan_tomorrow_hour(state).await,
            );
        if !allowed {
            return Err(AppError::validation(
                "Tej daty nie można jeszcze zapisać".into(),
            ));
        }
    }
    // Idempotencja kolejki offline: ten sam client_id aktualizuje ten sam
    // wpis (ponowna wysyłka po utracie odpowiedzi nie dubluje treningu,
    // a poprawka serii przed synchronizacją nie ginie).
    let client_existing: Option<Uuid> = match body.client_id {
        Some(client_id) => dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from workout_logs where athlete_id = $1 and client_id = $2",
            athlete_id,
            client_id
        )?,
        None => None,
    };
    if let Some(wellbeing) = body.wellbeing {
        if !(1..=5).contains(&wellbeing) {
            return Err(AppError::validation("Samopoczucie w skali 1–5".into()));
        }
    }
    if body.sets.len() > 80 {
        return Err(AppError::validation("Za dużo serii".into()));
    }
    let log_notes = notes(body.notes.as_deref().unwrap_or(""))?;
    let log_title = match body.title.as_deref().map(str::trim) {
        Some(value) if !value.is_empty() => validate::trimmed(value, 2, 120, "Tytuł treningu")?,
        _ => String::new(),
    };
    let explicit_fields = body.fields.location_type.is_some()
        || body.fields.session_type.is_some()
        || body.fields.starts_at_time.is_some()
        || body.fields.location_name.is_some();
    let mut meta = sessions::validate(&body.fields)?;
    if let Some(assignment_id) = body.assignment_id {
        let assignment = dbq!(
            fetch_optional,
            pool & state.pool,
            (Uuid, String, String, String, Option<String>),
            r#"select athlete_id, location_type, location_name, session_type, starts_at_time
               from plan_assignments where id = $1"#,
            assignment_id
        )?;
        let Some((owner, location_type, location_name, session_type, starts_at_time)) = assignment
        else {
            // Trener usunął/zmienił plan, gdy wpis czekał offline:
            // klient dosyła serie jako trening wolny, nic nie ginie.
            return Err(AppError::AssignmentGone);
        };
        if owner != athlete_id {
            return Err(AppError::AssignmentGone);
        }
        if !explicit_fields {
            // Snapshot miejsca/typu/godziny z sesji planu.
            meta = sessions::SessionMeta {
                location_type,
                location_name,
                session_type,
                starts_at_time,
            };
        }
    }
    let mut tx = state.pool.begin().await?;
    let existing: Option<Uuid> = match (client_existing, body.assignment_id) {
        (Some(id), _) => Some(id),
        (None, Some(assignment_id)) => dbq!(
            scalar_opt,
            tx tx,
            r#"select id from workout_logs
               where athlete_id = $1 and session_date = $2 and assignment_id = $3
               order by created_at desc limit 1"#,
            athlete_id,
            date,
            assignment_id
        )?,
        (None, None) => None,
    };
    let log_id: Uuid = if let Some(existing) = existing {
        dbq!(
            execute,
            tx tx,
            r#"update workout_logs
               set wellbeing = $2, notes = $3, title = $4, location_type = $5,
                   location_name = $6, session_type = $7, starts_at_time = $8,
                   assignment_id = coalesce($9, assignment_id),
                   client_id = coalesce(client_id, $10)
               where id = $1"#,
            existing,
            body.wellbeing,
            &log_notes,
            &log_title,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time,
            body.assignment_id,
            body.client_id
        )?;
        if body.replace_all_sets {
            dbq!(execute, tx tx, "delete from log_sets where log_id = $1", existing)?;
        } else {
            // Zapis per ćwiczenie (aplikacja/kolejka offline): podmieniamy
            // tylko serie ćwiczeń z tego zapisu, pozostałe zostają.
            let mut seen: Vec<Uuid> = Vec::new();
            for set in &body.sets {
                if seen.contains(&set.exercise_id) {
                    continue;
                }
                seen.push(set.exercise_id);
                dbq!(
                    execute,
                    tx tx,
                    "delete from log_sets where log_id = $1 and exercise_id = $2",
                    existing,
                    set.exercise_id
                )?;
            }
        }
        existing
    } else {
        dbq!(
            scalar_one,
            tx tx,
            r#"insert into workout_logs
               (athlete_id, session_date, assignment_id, wellbeing, notes, client_id,
                title, location_type, location_name, session_type, starts_at_time)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11)
               returning id"#,
            athlete_id,
            date,
            body.assignment_id,
            body.wellbeing,
            &log_notes,
            body.client_id,
            &log_title,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time
        )?
    };

    let mut candidates: HashMap<String, Candidate> = HashMap::new();
    // Zawodnicy z nowym rekordem rwania/podrzutu z tego zapisu: sprawdzenie
    // rekordu klubu leci dopiero po commit transakcji (patrz niżej).
    let mut club_check_athletes: Vec<Uuid> = Vec::new();
    for set in &body.sets {
        validate_set(set)?;
        let record_lift: Option<String> = dbq!(scalar_opt, tx tx, "select record_lift from exercises where id = $1 and archived_at is null", set.exercise_id)?
        .flatten();
        let found: Option<Uuid> =
            dbq!(scalar_opt, tx tx, "select id from exercises where id = $1", set.exercise_id)?;
        let Some(_) = found else {
            return Err(AppError::validation("Nieznane ćwiczenie w serii".into()));
        };
        let success = set.success.unwrap_or(true);
        let set_id: Uuid = dbq!(scalar_one, tx tx, r#"insert into log_sets
               (log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, notes, confirm_record, success, rir)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11)
               returning id"#, log_id, set.exercise_id, set.set_index, set.reps, rules::round2(set.weight_kg), set.rpe, set.skipped.unwrap_or(false), notes(set.notes.as_deref().unwrap_or(""))?, set.confirm_record.unwrap_or(false) && success, success, set.rir.filter(|rir| (0.0..=10.0).contains(rir)))?;
        let skipped = set.skipped.unwrap_or(false);
        if skipped || !success || set.reps < 1 {
            continue;
        }
        let Some(lift) = record_lift else {
            continue;
        };
        if set.weight_kg < 15.0 {
            continue;
        }
        let previous = records::max_lift(&mut tx, athlete_id, &lift).await?;
        let heavier = previous.is_none_or(|kg| set.weight_kg > kg + 0.001);
        if !heavier {
            continue;
        }
        if set.confirm_record.unwrap_or(false) {
            let promoted = records::promote_if_heavier(
                &mut tx,
                athlete_id,
                &lift,
                set.weight_kg,
                date,
                Some(set_id),
            )
            .await?;
            if promoted
                && matches!(lift.as_str(), "snatch" | "clean_and_jerk")
                && !club_check_athletes.contains(&athlete_id)
            {
                club_check_athletes.push(athlete_id);
            }
        } else {
            let replace = candidates
                .get(&lift)
                .is_none_or(|candidate| set.weight_kg > candidate.weight_kg);
            if replace {
                candidates.insert(
                    lift.clone(),
                    Candidate {
                        lift,
                        weight_kg: rules::round2(set.weight_kg),
                        previous_kg: previous,
                        log_set_id: set_id,
                    },
                );
            }
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        if existing.is_some() {
            "update"
        } else {
            "create"
        },
        "workout_log",
        Some(log_id),
        json!({"athlete_id": athlete_id, "date": date, "sets": body.sets.len()}),
    )
    .await?;
    tx.commit().await?;
    let achievements = notify::evaluate(state, athlete_id)
        .await
        .unwrap_or_else(|err| {
            tracing::error!(error = %err, "ocena osiągnięć");
            Vec::new()
        });
    for club_athlete_id in club_check_athletes {
        club_record_check_logged(state, club_athlete_id).await;
    }
    Ok(LogWrite {
        log: load_log(state, log_id).await?,
        pr_candidates: candidates.into_values().collect(),
        achievements,
    })
}

pub(super) async fn list_logs(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<Vec<LogDto>>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let from = query
        .from
        .as_deref()
        .map(validate::date)
        .transpose()?
        .unwrap_or_else(|| NaiveDate::from_ymd_opt(2000, 1, 1).expect("data"));
    let to = query
        .to
        .as_deref()
        .map(validate::date)
        .transpose()?
        .unwrap_or_else(|| NaiveDate::from_ymd_opt(2999, 1, 1).expect("data"));
    let ids = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select id from workout_logs
           where athlete_id = $1 and session_date between $2 and $3
           order by session_date desc, created_at desc
           limit 200"#,
        athlete_id,
        from,
        to
    )?;
    let mut logs = Vec::new();
    for id in ids {
        logs.push(load_log(&state, id).await?);
    }
    Ok(Json(logs))
}

pub(super) async fn get_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<LogDto>, AppError> {
    let log = load_log(&state, id).await?;
    require_athlete(&state, &actor, log.athlete_id).await?;
    Ok(Json(log))
}

/// Usuwa wpis dziennika (właściciel, jego trener albo superadmin).
/// Serie i komentarze znikają kaskadowo, rekordy z tego wpisu tracą
/// powiązanie z serią, a osiągnięcia zawodnika są przeliczane —
/// wpis TEST nie zawyża już statystyk ani medali.
pub(super) async fn delete_log(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    let log = load_log(&state, id).await?;
    require_athlete(&state, &actor, log.athlete_id).await?;
    let mut tx = state.pool.begin().await?;
    let deleted = dbq!(
        execute,
        tx tx,
        "delete from workout_logs where id = $1",
        id
    )?;
    if deleted.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "workout_log",
        Some(id),
        json!({"athlete_id": log.athlete_id, "date": log.date}),
    )
    .await?;
    tx.commit().await?;
    let revoked = notify::reevaluate(&state, log.athlete_id)
        .await
        .unwrap_or_else(|err| {
            tracing::error!(error = %err, "przeliczenie osiągnięć po usunięciu wpisu");
            0
        });
    Ok(Json(json!({"ok": true, "revoked_achievements": revoked})))
}

#[derive(Deserialize)]
pub(super) struct ClearLogsQuery {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) confirm: Option<bool>,
}

/// DELETE /logs?confirm=true — czyści całą historię treningów
/// zawodnika (właściciel, jego trener albo superadmin; podgląd
/// jako zawodnik nie może). Serie i komentarze znikają kaskadowo,
/// osiągnięcia są przeliczane, operacja trafia do audytu z liczbą
/// usuniętych wpisów. Bez confirm=true odrzuca — zabezpieczenie
/// przed przypadkowym wywołaniem.
pub(super) async fn clear_logs(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ClearLogsQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    if query.confirm != Some(true) {
        return Err(AppError::validation(
            "Czyszczenie historii wymaga potwierdzenia (confirm=true).".into(),
        ));
    }
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let mut tx = state.pool.begin().await?;
    let deleted = dbq!(
        execute,
        tx tx,
        "delete from workout_logs where athlete_id = $1",
        athlete_id
    )?;
    let count = deleted.rows_affected();
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete_all",
        "workout_log",
        Some(athlete_id),
        json!({"athlete_id": athlete_id, "deleted": count}),
    )
    .await?;
    tx.commit().await?;
    let revoked = notify::reevaluate(&state, athlete_id)
        .await
        .unwrap_or_else(|err| {
            tracing::error!(error = %err, "przeliczenie osiągnięć po czyszczeniu historii");
            0
        });
    Ok(Json(json!({
        "ok": true,
        "deleted": count,
        "revoked_achievements": revoked,
    })))
}

/// Sprawdzenie rekordu klubu po zapisie rekordu rwania/podrzutu. Błąd
/// sprawdzenia nigdy nie wywala zapisu rekordu — tylko log.
pub(super) async fn club_record_check_logged(state: &AppState, athlete_id: Uuid) {
    if let Err(err) = notify::club_record_check(state, athlete_id).await {
        tracing::warn!(
            error = %err,
            athlete_id = %athlete_id,
            "sprawdzenie rekordu klubu nie wyszło"
        );
    }
}
