use super::*;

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
           join users u on u.id = a.user_id and u.blocked = false and u.archived_at is null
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
    let mut sent = 0_i64;
    for (athlete_id, assignment_id) in athletes {
        // Claim przed wysyłką: równoległy tick nie wyśle dubla.
        let claimed = dbq!(
            execute,
            pool & state.pool,
            "insert into reminder_sent (athlete_id, session_date) values ($1, $2) on conflict do nothing",
            athlete_id,
            today
        )?;
        if claimed.rows_affected() == 0 {
            continue;
        }
        match notify_user(
            state,
            athlete_id,
            "reminder",
            "Brak wpisu",
            "Po dzisiejszym treningu nie ma jeszcze dziennika.",
            Some(EntityRef::plan_assignment(assignment_id, today)),
        )
        .await
        {
            Ok(_) => sent += 1,
            Err(err) => {
                // Zwolnij claim, żeby kolejny tick mógł ponowić.
                let _ = dbq!(
                    execute,
                    pool & state.pool,
                    "delete from reminder_sent where athlete_id = $1 and session_date = $2",
                    athlete_id,
                    today
                );
                return Err(err);
            }
        }
    }
    crate::platform::record_tick(state, "reminder", json!({ "sent": sent })).await;
    Ok(())
}

pub async fn tomorrow_tick(state: &AppState) -> Result<(), AppError> {
    let now = rules::warsaw_now();
    // Godzina odblokowania planu na jutro z flagi plan_tomorrow_hour.
    if now.hour() < crate::flags::plan_tomorrow_hour(state).await {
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
           join users u on u.id = a.user_id and u.blocked = false and u.archived_at is null
           where a.plan_visibility <> 'today_only'
             and not exists (
               select 1 from plan_tomorrow_sent pts
               where pts.athlete_id = a.user_id and pts.session_date = $1
             )"#,
        tomorrow
    )?;
    let mut sent = 0_i64;
    for (athlete_id, assignment_id, plan) in rows {
        let claimed = dbq!(
            execute,
            pool & state.pool,
            "insert into plan_tomorrow_sent (athlete_id, session_date) values ($1, $2) on conflict do nothing",
            athlete_id,
            tomorrow
        )?;
        if claimed.rows_affected() == 0 {
            continue;
        }
        match notify_user(
            state,
            athlete_id,
            "plan_tomorrow",
            "Jutrzejszy plan",
            &format!("{plan} · {label}"),
            Some(EntityRef::plan_assignment(assignment_id, tomorrow)),
        )
        .await
        {
            Ok(_) => sent += 1,
            Err(err) => {
                let _ = dbq!(
                    execute,
                    pool & state.pool,
                    "delete from plan_tomorrow_sent where athlete_id = $1 and session_date = $2",
                    athlete_id,
                    tomorrow
                );
                return Err(err);
            }
        }
    }
    crate::platform::record_tick(state, "plan_tomorrow", json!({ "sent": sent })).await;
    Ok(())
}
