use super::*;

/// W poniedziałek od 7:00 (Europe/Warsaw) generuje dla każdego trenera
/// z zawodnikami podsumowanie poprzedniego tygodnia (pon–nd) i wysyła je
/// powiadomieniem `weekly_summary`. Wiersz w `weekly_summaries` jest
/// dedupem: tick chodzi co 30 s przez cały poniedziałek, ale podsumowanie
/// powstaje i wychodzi tylko raz.
pub async fn weekly_summary_tick(state: &AppState) -> Result<(), AppError> {
    weekly_summary_run_at(state, rules::warsaw_now(), false)
        .await
        .map(|_| ())
}

/// Przebieg podsumowania z jawnym „teraz”. `force` (ręczne zadanie dev)
/// pomija bramkę poniedziałku 7:00 i generuje podsumowanie poprzedniego
/// tygodnia względem podanej daty; dedup w `weekly_summaries` nadal
/// chroni przed podwójną wysyłką. Flaga `weekly_summary` wyłącza całość.
/// Zwraca raport liczbowy dla Dev tools.
pub async fn weekly_summary_run_at(
    state: &AppState,
    now: chrono::DateTime<chrono_tz::Tz>,
    force: bool,
) -> Result<serde_json::Value, AppError> {
    if !crate::flags::flag_bool(state, "weekly_summary").await {
        return Ok(json!({ "enabled": false, "created": 0, "coaches": 0 }));
    }
    let week_start = if force {
        let today = now.date_naive();
        today - Duration::days(i64::from(today.weekday().num_days_from_monday()) + 7)
    } else {
        match previous_week_start(now) {
            Some(week_start) => week_start,
            None => {
                return Ok(json!({
                    "enabled": true,
                    "skipped": "nie_poniedzialek_po_7",
                    "created": 0,
                    "coaches": 0,
                }));
            }
        }
    };
    let week_end = week_start + Duration::days(6);
    let coach_ids: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select distinct coach_id from athletes order by coach_id"
    )?;
    let mut created = 0_i64;
    for coach_id in &coach_ids {
        // Błąd jednego trenera nie blokuje podsumowań pozostałych.
        match weekly_summary_for_coach(state, *coach_id, week_start, week_end).await {
            Ok(true) => created += 1,
            Ok(false) => {}
            Err(err) => {
                tracing::error!(
                    error = %err,
                    coach_id = %coach_id,
                    "podsumowanie tygodniowe trenera nie powstało"
                );
            }
        }
    }
    let report = json!({
        "enabled": true,
        "week_start": week_start,
        "week_end": week_end,
        "coaches": coach_ids.len(),
        "created": created,
    });
    crate::platform::record_tick(state, "weekly_summary", report.clone()).await;
    Ok(report)
}

pub(super) async fn weekly_summary_for_coach(
    state: &AppState,
    coach_id: Uuid,
    week_start: NaiveDate,
    week_end: NaiveDate,
) -> Result<bool, AppError> {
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
        return Ok(false);
    }

    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select a.user_id, u.display_name
           from athletes a
           join users u on u.id = a.user_id
           where a.coach_id = $1 and u.hidden = false
           order by u.display_name, a.user_id"#,
        coach_id
    )?;
    if athletes.is_empty() {
        return Ok(false);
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

    let summary = format_weekly_summary(&WeeklySummaryData {
        week_start,
        week_end,
        trained,
        not_trained,
        absences,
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
        return Ok(false);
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
    Ok(true)
}

pub(super) struct WeeklySummaryData {
    pub(super) week_start: NaiveDate,
    pub(super) week_end: NaiveDate,
    pub(super) trained: Vec<(String, i64)>,
    pub(super) not_trained: Vec<String>,
    pub(super) absences: Vec<(String, i64)>,
    /// (zawodnik, lift, kg)
    pub(super) new_records: Vec<(String, String, f64)>,
}

pub(super) fn lift_label_pl(lift: &str) -> &'static str {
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

pub(super) fn fmt_kg_trim(value: f64) -> String {
    let text = format!("{value:.2}");
    let text = text.trim_end_matches('0').trim_end_matches('.');
    text.replace('.', ",")
}

/// Polska odmiana: 1 trening, 2–4 treningi, 5+ treningów (z wyjątkami
/// 12–14, 22–24 itd. wg reguły dziesiątek).
pub(super) fn plural_pl(count: i64, one: &str, few: &str, many: &str) -> String {
    let form = if count == 1 {
        one
    } else if (2..=4).contains(&(count % 10)) && !(12..=14).contains(&(count % 100)) {
        few
    } else {
        many
    };
    format!("{count} {form}")
}

pub(super) fn format_weekly_summary(data: &WeeklySummaryData) -> String {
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

pub(super) async fn setting_value(state: &AppState, key: &str) -> Option<Value> {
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

pub(super) async fn setting_bool(state: &AppState, key: &str, default: bool) -> bool {
    setting_value(state, key)
        .await
        .and_then(|v| v.as_bool())
        .unwrap_or(default)
}

pub(super) async fn setting_i64(state: &AppState, key: &str, default: i64) -> i64 {
    setting_value(state, key)
        .await
        .and_then(|v| v.as_i64())
        .unwrap_or(default)
}
