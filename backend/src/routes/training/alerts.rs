use super::*;

#[derive(serde::Serialize)]
pub(super) struct AlertOut {
    pub(super) athlete_id: Uuid,
    pub(super) slug: Option<String>,
    pub(super) display_name: String,
    pub(super) kind: &'static str,
    pub(super) severity: &'static str,
    pub(super) title: String,
    pub(super) detail: String,
    pub(super) date: Option<NaiveDate>,
}

pub(super) async fn compute_alerts(
    state: &AppState,
    actor: &Actor,
) -> Result<Vec<AlertOut>, AppError> {
    let athletes = scoped_athletes(state, actor).await?;
    let today = rules::warsaw_now().date_naive();
    let scoped: std::collections::HashSet<Uuid> = athletes.iter().map(|row| row.user_id).collect();
    // Jedno zapytanie na plany i rekordy zamiast N+1 per zawodnik.
    let planned_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, bool),
        r#"select pa.athlete_id, pa.assigned_date,
                  exists(select 1 from workout_logs wl
                          where wl.athlete_id = pa.athlete_id
                            and wl.session_date = pa.assigned_date) as logged
           from plan_assignments pa
           join plans p on p.id = pa.plan_id and p.archived_at is null
           where pa.archived_at is null and pa.assigned_date < $1
           order by pa.athlete_id, pa.assigned_date desc"#,
        today
    )?;
    let mut planned_by: HashMap<Uuid, Vec<(NaiveDate, bool)>> = HashMap::new();
    for (athlete_id, date, logged) in planned_rows {
        if !scoped.contains(&athlete_id) {
            continue;
        }
        let bucket = planned_by.entry(athlete_id).or_default();
        if bucket.len() < 6 {
            bucket.push((date, logged));
        }
    }
    let record_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, f64, NaiveDate),
        r#"select athlete_id, lift, weight_kg, achieved_on from personal_records
           where archived_at is null
           order by athlete_id, achieved_on desc"#,
    )?;
    let mut records_by: HashMap<Uuid, Vec<(String, f64, NaiveDate)>> = HashMap::new();
    for (athlete_id, lift, kg, date) in record_rows {
        if scoped.contains(&athlete_id) {
            records_by
                .entry(athlete_id)
                .or_default()
                .push((lift, kg, date));
        }
    }
    let mut out = Vec::new();
    for athlete in athletes {
        // 1) Brak dziennika z 2 ostatnich zaplanowanych treningów z rzędu.
        let planned = planned_by.remove(&athlete.user_id).unwrap_or_default();
        let missed = planned.iter().take_while(|(_, logged)| !logged).count();
        if missed >= 2 {
            out.push(AlertOut {
                athlete_id: athlete.user_id,
                slug: athlete.slug.clone(),
                display_name: athlete.display_name.clone(),
                kind: "missed_logs",
                severity: "warn",
                title: "Brak dziennika".into(),
                detail: format!(
                    "{}: brak wpisu z {missed} ostatnich zaplanowanych treningów",
                    athlete.display_name
                ),
                date: planned.first().map(|(date, _)| *date),
            });
        }
        // 2) Nowy PR w ostatnich 7 dniach + 3) spadek formy.
        let records = records_by.remove(&athlete.user_id).unwrap_or_default();
        let mut seen_lifts = std::collections::HashSet::new();
        for (lift, kg, date) in &records {
            if !seen_lifts.insert(lift.clone()) {
                continue;
            }
            if lift != "total" && *date >= today - chrono::Duration::days(7) {
                out.push(AlertOut {
                    athlete_id: athlete.user_id,
                    slug: athlete.slug.clone(),
                    display_name: athlete.display_name.clone(),
                    kind: "new_pr",
                    severity: "good",
                    title: "Nowy rekord".into(),
                    detail: format!("{}: nowy rekord {lift} {kg} kg", athlete.display_name),
                    date: Some(*date),
                });
            }
        }
        let totals: Vec<(f64, NaiveDate)> = records
            .iter()
            .filter(|(lift, _, _)| lift == "total")
            .map(|(_, kg, date)| (*kg, *date))
            .collect();
        let peak = totals.iter().map(|(kg, _)| *kg).fold(0.0_f64, f64::max);
        let recent = totals
            .iter()
            .filter(|(_, date)| *date >= today - chrono::Duration::days(45))
            .map(|(kg, _)| *kg)
            .fold(0.0_f64, f64::max);
        let last_total_date = totals.iter().map(|(_, date)| *date).max();
        if peak > 0.0
            && recent > 0.0
            && recent < peak * 0.97
            && last_total_date.is_some_and(|date| date < today - chrono::Duration::days(21))
        {
            out.push(AlertOut {
                athlete_id: athlete.user_id,
                slug: athlete.slug.clone(),
                display_name: athlete.display_name.clone(),
                kind: "form_drop",
                severity: "warn",
                title: "Spadek formy".into(),
                detail: format!(
                    "{}: dwubój {recent} kg wobec rekordu {peak} kg i brak poprawy od 3 tygodni",
                    athlete.display_name
                ),
                date: last_total_date,
            });
        }
    }
    Ok(out)
}

pub(super) async fn alerts(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    Ok(Json(
        json!({"alerts": compute_alerts(&state, &actor).await?}),
    ))
}

/// Wysyła alerty jako powiadomienia do trenera (w aplikacji + push FCM,
/// jeśli skonfigurowany). Bez dubli tego samego dnia.
pub(super) async fn alerts_notify(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let found = compute_alerts(&state, &actor).await?;
    let today = rules::warsaw_now().date_naive();
    let sent_today: Vec<String> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select body from notifications
           where user_id = $1 and kind = 'alert' and created_at >= $2"#,
        actor.id,
        today.and_hms_opt(0, 0, 0).expect("północ").and_utc()
    )?;
    let mut sent = 0_i64;
    for alert in &found {
        if sent_today.contains(&alert.detail) {
            continue;
        }
        notify::notify_user(
            &state,
            actor.id,
            "alert",
            &alert.title,
            &alert.detail,
            Some(notify::EntityRef::athlete(alert.athlete_id)),
        )
        .await?;
        sent += 1;
    }
    Ok(Json(json!({"alerts": found.len(), "sent": sent})))
}

#[derive(Deserialize)]
pub(super) struct PeriodQuery {
    pub(super) period: Option<String>,
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
}

pub(super) async fn ranking_period(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<PeriodQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let today = rules::warsaw_now().date_naive();
    let (from, to) = match (query.from.as_deref(), query.to.as_deref()) {
        (Some(from), Some(to)) => (validate::date(from)?, validate::date(to)?),
        _ => match query.period.as_deref() {
            Some("90d") => (today - chrono::Duration::days(89), today),
            Some("30d") => (today - chrono::Duration::days(29), today),
            _ => (first_of_month(today, 0), today),
        },
    };
    if from > to {
        return Err(AppError::validation("Zakres dat jest odwrócony".into()));
    }
    let athletes = scoped_athletes(&state, &actor).await?;
    let mut rows = Vec::new();
    for athlete in athletes {
        let records = dbq!(
            fetch_all,
            pool & state.pool,
            (String, f64, NaiveDate),
            r#"select lift, weight_kg, achieved_on from personal_records
               where athlete_id = $1 and archived_at is null and lift in ('snatch', 'clean_and_jerk')
               order by achieved_on"#,
            athlete.user_id
        )?;
        let best_until = |lift: &str, until: NaiveDate| {
            records
                .iter()
                .filter(|(name, _, date)| name == lift && *date <= until)
                .map(|(_, kg, _)| *kg)
                .fold(None::<f64>, |acc, kg| Some(acc.map_or(kg, |a| a.max(kg))))
        };
        let total_at = |until: NaiveDate| {
            best_until("snatch", until)
                .zip(best_until("clean_and_jerk", until))
                .map(|(a, b)| rules::round2(a + b))
        };
        let before = total_at(from - chrono::Duration::days(1));
        let end = total_at(to);
        let progress = match (before, end) {
            (Some(before), Some(end)) => Some(rules::round2(end - before)),
            (None, Some(end)) => Some(end),
            _ => None,
        };
        let improved = progress.is_some_and(|value| value > 0.0);
        let body = latest_body(&state, athlete.user_id).await?;
        let sinclair = match (end, body, athlete.sex.as_deref().and_then(Sex::parse)) {
            (Some(total), Some(body), Some(sex)) if improved => {
                Some(rules::sinclair_total(total, body, sex))
            }
            _ => None,
        };
        let marks = dbq!(
            fetch_all,
            pool & state.pool,
            (NaiveDate, bool, bool, bool),
            r#"select session_date, present, late, excused from attendance
               where athlete_id = $1 and session_date between $2 and $3"#,
            athlete.user_id,
            from,
            to
        )?;
        let summary = rules::attendance_summary(today, &marks);
        rows.push(json!({
            "athlete_id": athlete.user_id,
            "slug": athlete.slug,
            "display_name": athlete.display_name,
            "total_before": before,
            "total": end,
            "progress_kg": progress,
            "sinclair": sinclair,
            "attendance_rate": summary.rate_percent,
            "attendance_total": summary.total,
            "present": summary.present,
        }));
    }
    Ok(Json(json!({"from": from, "to": to, "rows": rows})))
}

pub(super) fn validate_set(set: &NewSet) -> Result<(), AppError> {
    if !(1..=80).contains(&set.set_index) || !(0..=100).contains(&set.reps) {
        return Err(AppError::validation(
            "Seria: numer 1–80, powtórzenia jako liczba całkowita 0–100".into(),
        ));
    }
    let weight = validate::kg(set.weight_kg, "Ciężar")?;
    if !set.skipped.unwrap_or(false) && weight <= 0.0 {
        return Err(AppError::validation(
            "Ciężar musi być liczbą większą od zera".into(),
        ));
    }
    if let Some(rpe) = set.rpe {
        if !(1.0..=10.0).contains(&rpe) {
            return Err(AppError::validation("RPE w skali 1–10".into()));
        }
    }
    Ok(())
}
