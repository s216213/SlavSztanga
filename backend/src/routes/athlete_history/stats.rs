use super::*;
use chrono::Datelike;
use std::collections::BTreeMap;

/// Wiersz startu do statystyk: (data, rwanie, podrzut, dwubój, Sinclair, nazwa).
type StartTuple = (
    NaiveDate,
    Option<f64>,
    Option<f64>,
    f64,
    Option<f64>,
    String,
);

#[derive(Deserialize)]
pub(super) struct StatsQuery {
    from: Option<String>,
    to: Option<String>,
    compare_from: Option<String>,
    compare_to: Option<String>,
}

fn parse_opt_date(raw: Option<&str>, label: &str) -> Result<Option<NaiveDate>, AppError> {
    match raw.map(str::trim).filter(|value| !value.is_empty()) {
        None => Ok(None),
        Some(value) => validate::date(value)
            .map(Some)
            .map_err(|_| AppError::validation(format!("{label}: data ma mieć format RRRR-MM-DD"))),
    }
}

fn in_range(date: NaiveDate, from: NaiveDate, to: NaiveDate) -> bool {
    date >= from && date <= to
}

/// GET /athletes/{id}/stats?from=&to=&compare_from=&compare_to=
///
/// Serie czasowe (rekordy + starty): Sinclair, dwubój, rwanie, podrzut;
/// obecność miesięcznie; objętość tygodniowa (suma powtórzeń × kg
/// z dziennika); najlepsze rekordy; porównanie okresów (domyślnie
/// ostatnie 90 dni vs poprzednie 90 dni). Zakres from/to zawęża serie,
/// obecność i objętość; rekordy liczone z całości.
pub(super) async fn athlete_stats(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
    Query(query): Query<StatsQuery>,
) -> Result<Json<Value>, AppError> {
    require_flag(&state, "stats", "Statystyki").await?;
    let athlete = resolve_athlete(&state, &actor, &id).await?;
    let athlete_id = athlete.user_id;
    let today = rules::warsaw_now().date_naive();
    let from = parse_opt_date(query.from.as_deref(), "Data od")?
        .unwrap_or(today - chrono::Duration::days(364));
    let to = parse_opt_date(query.to.as_deref(), "Data do")?.unwrap_or(today);
    if from > to {
        return Err(AppError::validation("Zakres dat jest odwrócony".into()));
    }
    let compare_to = parse_opt_date(query.compare_to.as_deref(), "Porównanie do")?
        .unwrap_or(from - chrono::Duration::days(1));
    let compare_from = parse_opt_date(query.compare_from.as_deref(), "Porównanie od")?
        .unwrap_or(compare_to - (to - from));
    if compare_from > compare_to {
        return Err(AppError::validation(
            "Zakres porównania jest odwrócony".into(),
        ));
    }

    // Rekordy i masa ciała (całość — serie Sinclaira potrzebują historii).
    let records = dbq!(
        fetch_all,
        pool & state.pool,
        (String, NaiveDate, f64),
        r#"select lift, achieved_on, weight_kg from personal_records
           where athlete_id = $1 and archived_at is null
           order by achieved_on, created_at"#,
        athlete_id
    )?;
    let mut body_weights = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, f64),
        r#"select recorded_on, weight_kg from body_weight_entries
           where athlete_id = $1 order by recorded_on desc limit 2000"#,
        athlete_id
    )?;
    body_weights.reverse();
    let mut starts = dbq!(
        fetch_all,
        pool & state.pool,
        (
            NaiveDate,
            Option<f64>,
            Option<f64>,
            f64,
            Option<f64>,
            String
        ),
        r#"select date, snatch_result_kg, cj_result_kg, total_kg, sinclair,
                  competition_name
           from athlete_starts where athlete_id = $1 order by date desc limit 1000"#,
        athlete_id
    )?;
    starts.reverse();

    let sex = athlete.sex.as_deref().and_then(Sex::parse);
    // Seria Sinclaira/dwuboju: punkty z historii rekordów + starty.
    let mut sinclair_series: Vec<Value> = rules::sinclair_history(&records, &body_weights, sex)
        .into_iter()
        .filter(|point| in_range(point.date, from, to))
        .map(|point| {
            json!({
                "date": point.date,
                "total_kg": point.total_kg,
                "sinclair": point.sinclair,
                "source": "records",
            })
        })
        .collect();
    for (date, _, _, total, sinclair, name) in &starts {
        if *total > 0.0 && in_range(*date, from, to) {
            sinclair_series.push(json!({
                "date": date,
                "total_kg": total,
                "sinclair": sinclair,
                "source": "start",
                "competition_name": name,
            }));
        }
    }
    sinclair_series.sort_by(|a, b| {
        a["date"]
            .as_str()
            .unwrap_or_default()
            .cmp(b["date"].as_str().unwrap_or_default())
    });

    // Serie bojów: wpisy rekordów + wyniki startów.
    let lift_series = |lift: &str, start_value: fn(&StartTuple) -> Option<f64>| {
        let mut points: Vec<Value> = records
            .iter()
            .filter(|(name, date, _)| name == lift && in_range(*date, from, to))
            .map(|(_, date, kg)| json!({ "date": date, "kg": kg, "source": "records" }))
            .collect();
        for start in &starts {
            if let Some(kg) = start_value(start).filter(|kg| *kg > 0.0)
                && in_range(start.0, from, to)
            {
                points.push(json!({
                    "date": start.0, "kg": kg, "source": "start",
                    "competition_name": start.5,
                }));
            }
        }
        points.sort_by(|a, b| {
            a["date"]
                .as_str()
                .unwrap_or_default()
                .cmp(b["date"].as_str().unwrap_or_default())
        });
        points
    };
    let snatch_series = lift_series("snatch", |start| start.1);
    let cj_series = lift_series("clean_and_jerk", |start| start.2);
    let total_series: Vec<Value> = sinclair_series
        .iter()
        .map(|point| {
            json!({
                "date": point["date"],
                "kg": point["total_kg"],
                "source": point["source"],
            })
        })
        .collect();

    // Najlepsze wyniki z całości (rekordy i starty).
    let best_record = |lift: &str| {
        records
            .iter()
            .filter(|(name, _, _)| name == lift)
            .map(|(_, _, kg)| *kg)
            .fold(None::<f64>, |best, kg| {
                Some(best.map_or(kg, |current| current.max(kg)))
            })
    };
    let best_start = |pick: fn(&StartTuple) -> Option<f64>| {
        starts
            .iter()
            .filter_map(pick)
            .filter(|kg| *kg > 0.0)
            .fold(None::<f64>, |best, kg| {
                Some(best.map_or(kg, |current| current.max(kg)))
            })
    };
    let max_opt = |a: Option<f64>, b: Option<f64>| match (a, b) {
        (Some(a), Some(b)) => Some(a.max(b)),
        (a, b) => a.or(b),
    };
    let best_snatch = max_opt(best_record("snatch"), best_start(|s| s.1));
    let best_cj = max_opt(best_record("clean_and_jerk"), best_start(|s| s.2));
    let best_total = max_opt(
        best_record("total").or(
            match (best_record("snatch"), best_record("clean_and_jerk")) {
                (Some(snatch), Some(cj)) => Some(rules::round2(snatch + cj)),
                _ => None,
            },
        ),
        best_start(|s| Some(s.3)),
    );
    let best_sinclair = max_opt(
        rules::sinclair_history(&records, &body_weights, sex)
            .into_iter()
            .filter_map(|point| point.sinclair)
            .fold(None::<f64>, |best, value| {
                Some(best.map_or(value, |current| current.max(value)))
            }),
        best_start(|s| s.4),
    );

    // Obecność miesięcznie w zakresie.
    let attendance = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool),
        r#"select session_date, present from attendance
           where athlete_id = $1 and session_date between $2 and $3
           order by session_date"#,
        athlete_id,
        from,
        to
    )?;
    let mut months: BTreeMap<String, (i64, i64)> = BTreeMap::new();
    for (date, present) in &attendance {
        let entry = months
            .entry(format!("{:04}-{:02}", date.year(), date.month()))
            .or_default();
        if *present {
            entry.0 += 1;
        } else {
            entry.1 += 1;
        }
    }
    let attendance_monthly: Vec<Value> = months
        .into_iter()
        .map(|(month, (present, absent))| {
            let total = present + absent;
            json!({
                "month": month,
                "present": present,
                "absent": absent,
                "total": total,
                "rate_percent": if total > 0 {
                    rules::round2(present as f64 * 100.0 / total as f64)
                } else {
                    0.0
                },
            })
        })
        .collect();

    // Objętość tygodniowa z dziennika (serie niezapomniane/pominięte
    // nie liczą się: skipped = false).
    let volume_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, i64, i64, f64),
        r#"select wl.session_date, count(distinct wl.id), coalesce(sum(ls.reps), 0),
                  coalesce(sum(ls.reps * ls.weight_kg), 0.0)
           from workout_logs wl
           left join log_sets ls on ls.log_id = wl.id and ls.skipped = false
           where wl.athlete_id = $1 and wl.session_date between $2 and $3
           group by wl.session_date
           order by wl.session_date"#,
        athlete_id,
        from,
        to
    )?;
    let mut weeks: BTreeMap<NaiveDate, (i64, i64, f64)> = BTreeMap::new();
    for (date, sessions, reps, volume) in &volume_rows {
        let monday =
            *date - chrono::Duration::days(i64::from(date.weekday().num_days_from_monday()));
        let entry = weeks.entry(monday).or_default();
        entry.0 += sessions;
        entry.1 += reps;
        entry.2 += volume;
    }
    let weekly_volume: Vec<Value> = weeks
        .into_iter()
        .map(|(week_start, (sessions, reps, volume))| {
            json!({
                "week_start": week_start,
                "sessions": sessions,
                "reps": reps,
                "volume_kg": rules::round2(volume),
            })
        })
        .collect();

    // Porównanie okresów: sesje, objętość, obecność, najlepszy dwubój
    // i Sinclair (ze startów oraz punktów historii rekordów w okresie).
    let period = |period_from: NaiveDate, period_to: NaiveDate| {
        let sessions: i64 = volume_rows
            .iter()
            .filter(|(date, _, _, _)| in_range(*date, period_from, period_to))
            .map(|(_, sessions, _, _)| *sessions)
            .sum();
        let volume: f64 = volume_rows
            .iter()
            .filter(|(date, _, _, _)| in_range(*date, period_from, period_to))
            .map(|(_, _, _, volume)| *volume)
            .sum();
        let (present, absent) = attendance
            .iter()
            .filter(|(date, _)| in_range(*date, period_from, period_to))
            .fold((0_i64, 0_i64), |(present, absent), (_, is_present)| {
                if *is_present {
                    (present + 1, absent)
                } else {
                    (present, absent + 1)
                }
            });
        let period_best_total = starts
            .iter()
            .filter(|start| in_range(start.0, period_from, period_to) && start.3 > 0.0)
            .map(|start| start.3)
            .fold(None::<f64>, |best, kg| {
                Some(best.map_or(kg, |current| current.max(kg)))
            });
        let period_best_sinclair = starts
            .iter()
            .filter(|start| in_range(start.0, period_from, period_to))
            .filter_map(|start| start.4)
            .fold(None::<f64>, |best, value| {
                Some(best.map_or(value, |current| current.max(value)))
            });
        json!({
            "from": period_from,
            "to": period_to,
            "sessions": sessions,
            "volume_kg": rules::round2(volume),
            "attendance_present": present,
            "attendance_absent": absent,
            "attendance_rate_percent": if present + absent > 0 {
                Some(rules::round2(present as f64 * 100.0 / (present + absent) as f64))
            } else {
                None
            },
            "best_total_kg": period_best_total,
            "best_sinclair": period_best_sinclair,
        })
    };
    // Uwaga: objętość/obecność porównania liczymy z danych zakresu
    // from..to; okres porównania poza zakresem daje zera w tych polach,
    // dlatego dociągamy je osobnymi zapytaniami poniżej.
    let current = period(from, to);
    let mut previous = period(compare_from, compare_to);
    {
        let extra_volume = dbq!(
            fetch_all,
            pool & state.pool,
            (i64, f64),
            r#"select count(distinct wl.id), coalesce(sum(ls.reps * ls.weight_kg), 0.0)
               from workout_logs wl
               left join log_sets ls on ls.log_id = wl.id and ls.skipped = false
               where wl.athlete_id = $1 and wl.session_date between $2 and $3"#,
            athlete_id,
            compare_from,
            compare_to
        )?;
        let extra_attendance = dbq!(
            fetch_all,
            pool & state.pool,
            (bool, i64),
            r#"select present, count(*) from attendance
               where athlete_id = $1 and session_date between $2 and $3
               group by present"#,
            athlete_id,
            compare_from,
            compare_to
        )?;
        let (mut present, mut absent) = (0_i64, 0_i64);
        for (is_present, count) in extra_attendance {
            if is_present {
                present = count;
            } else {
                absent = count;
            }
        }
        if let Some(object) = previous.as_object_mut() {
            if let Some((sessions, volume)) = extra_volume.first() {
                object.insert("sessions".into(), json!(sessions));
                object.insert("volume_kg".into(), json!(rules::round2(*volume)));
            }
            object.insert("attendance_present".into(), json!(present));
            object.insert("attendance_absent".into(), json!(absent));
            object.insert(
                "attendance_rate_percent".into(),
                if present + absent > 0 {
                    json!(rules::round2(
                        present as f64 * 100.0 / (present + absent) as f64
                    ))
                } else {
                    Value::Null
                },
            );
        }
    }
    let delta = |key: &str| -> Value {
        match (current[key].as_f64(), previous[key].as_f64()) {
            (Some(now), Some(before)) => json!(rules::round2(now - before)),
            _ => Value::Null,
        }
    };

    Ok(Json(json!({
        "athlete_id": athlete_id,
        "slug": athlete.slug,
        "from": from,
        "to": to,
        "records": {
            "snatch_kg": best_snatch,
            "clean_and_jerk_kg": best_cj,
            "total_kg": best_total,
            "sinclair": best_sinclair,
        },
        "starts_count": starts.len(),
        "series": {
            "sinclair": sinclair_series,
            "total": total_series,
            "snatch": snatch_series,
            "clean_and_jerk": cj_series,
        },
        "attendance_monthly": attendance_monthly,
        "weekly_volume": weekly_volume,
        "comparison": {
            "current": current,
            "previous": previous,
            "delta": {
                "sessions": delta("sessions"),
                "volume_kg": delta("volume_kg"),
                "attendance_rate_percent": delta("attendance_rate_percent"),
                "best_total_kg": delta("best_total_kg"),
                "best_sinclair": delta("best_sinclair"),
            },
        },
    })))
}
