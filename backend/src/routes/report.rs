//! Raport miesięczny zawodnika (pozycja 8): podgląd JSON do aplikacji i
//! pobranie PDF generowanego na backendzie. Dostęp jak do danych
//! zawodnika: on sam, jego trener albo superadmin (podgląd jako zawodnik
//! widzi tylko siebie). Pobranie jest audytowane.

use crate::access::{audit, require_athlete};
use crate::error::AppError;
use crate::extract::Ready;
use crate::report::{self, MonthlyReport, TopExercise, WeekSlice};
use crate::rules::{self, Sex};
use crate::state::AppState;
use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::{HeaderValue, header},
    response::IntoResponse,
    routing::get,
};
use chrono::{Datelike, NaiveDate};
use serde::Deserialize;
use serde_json::json;
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/athletes/{id}/monthly-report", get(monthly_report_pdf))
        .route(
            "/athletes/{id}/monthly-report/summary",
            get(monthly_report_summary),
        )
}

#[derive(Deserialize)]
struct MonthQuery {
    month: Option<String>,
}

fn resolve_month(query: &MonthQuery) -> Result<(i32, u32, NaiveDate, NaiveDate), AppError> {
    let today = rules::warsaw_now().date_naive();
    let raw = query
        .month
        .clone()
        .unwrap_or_else(|| format!("{:04}-{:02}", today.year(), today.month()));
    let parsed = report::parse_month(&raw)
        .ok_or_else(|| AppError::validation("Miesiąc raportu podaj w formacie RRRR-MM".into()))?;
    if parsed.2 > today {
        return Err(AppError::validation(
            "Raport z przyszłego miesiąca nie istnieje".into(),
        ));
    }
    Ok(parsed)
}

async fn build_report(
    state: &AppState,
    athlete_id: Uuid,
    month_raw: Option<&str>,
) -> Result<MonthlyReport, AppError> {
    let query = MonthQuery {
        month: month_raw.map(str::to_string),
    };
    let (year, month, from, to) = resolve_month(&query)?;
    // Wywoływany po require_athlete w handlerach; tu tylko dane.
    let athlete = crate::access::load_athlete(state, athlete_id)
        .await?
        .ok_or(AppError::NotFound)?;

    let planned: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from plan_assignments where athlete_id = $1 and assigned_date between $2 and $3",
        athlete_id,
        from,
        to
    )?;
    let marks = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool, bool, bool),
        r#"select session_date, present, late, excused from attendance
           where athlete_id = $1 and session_date between $2 and $3
           order by session_date"#,
        athlete_id,
        from,
        to
    )?;
    let present = marks.iter().filter(|(_, p, l, _)| *p && !*l).count() as i64;
    let late = marks.iter().filter(|(_, p, l, _)| *p && *l).count() as i64;
    let excused = marks.iter().filter(|(_, p, _, e)| !*p && *e).count() as i64;
    let absent = marks.iter().filter(|(_, p, _, e)| !*p && !*e).count() as i64;
    let marked = marks.len() as i64;
    let attendance_rate = (marked > 0).then(|| (present + late) as f64 / marked as f64);

    let sessions = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, Option<f64>, i64, i64, i64, i64),
        r#"select l.session_date,
                  sum(case when s.skipped or s.success = false then 0 else s.reps * s.weight_kg end),
                  count(s.id),
                  coalesce(sum(case when s.skipped then 0 else s.reps end), 0),
                  coalesce(sum(case when s.skipped then 0 when s.success then 1 else 0 end), 0),
                  coalesce(sum(case when s.skipped then 0 when s.success then 0 else 1 end), 0)
           from workout_logs l
           left join log_sets s on s.log_id = l.id
           where l.athlete_id = $1 and l.session_date between $2 and $3
           group by l.id, l.session_date
           order by l.session_date"#,
        athlete_id,
        from,
        to
    )?;
    let logged_sessions = sessions.len() as i64;
    let volume: f64 = sessions.iter().map(|s| s.1.unwrap_or(0.0)).sum();
    let sets: i64 = sessions.iter().map(|s| s.2).sum();
    let reps: i64 = sessions.iter().map(|s| s.3).sum();
    let success_sets: i64 = sessions.iter().map(|s| s.4).sum();
    let failed_sets: i64 = sessions.iter().map(|s| s.5).sum();
    let success_rate = (success_sets + failed_sets > 0)
        .then(|| success_sets as f64 / (success_sets + failed_sets) as f64);

    // Tygodnie miesiąca: 1–7, 8–14, 15–21, 22–koniec.
    let last_day = to.day();
    let bounds = [(1, 7), (8, 14), (15, 21), (22, last_day)];
    let weeks: Vec<WeekSlice> = bounds
        .iter()
        .map(|(start, end)| {
            let in_week = |date: NaiveDate| date.day() >= *start && date.day() <= *end;
            WeekSlice {
                label: format!("{start}–{end}"),
                volume_kg: rules::round2(
                    sessions
                        .iter()
                        .filter(|s| in_week(s.0))
                        .map(|s| s.1.unwrap_or(0.0))
                        .sum(),
                ),
                sessions: sessions.iter().filter(|s| in_week(s.0)).count() as i64,
                present: marks
                    .iter()
                    .filter(|(date, p, _, _)| *p && in_week(*date))
                    .count() as i64,
            }
        })
        .collect();

    let records_all = dbq!(
        fetch_all,
        pool & state.pool,
        (String, NaiveDate, f64),
        r#"select lift, achieved_on, weight_kg from personal_records
           where athlete_id = $1 and archived_at is null and achieved_on <= $2
           order by achieved_on"#,
        athlete_id,
        to
    )?;
    let records_in_month: Vec<report::MonthRecord> = records_all
        .iter()
        .filter(|(_, date, _)| *date >= from)
        .map(|(lift, date, kg)| report::MonthRecord {
            lift: lift.clone(),
            lift_label: report::lift_label(lift).to_string(),
            weight_kg: *kg,
            achieved_on: *date,
        })
        .collect();
    let best = |lift: &str, until: NaiveDate| -> Option<f64> {
        records_all
            .iter()
            .filter(|(name, date, _)| name == lift && *date <= until)
            .map(|(_, _, kg)| *kg)
            .fold(None, |acc: Option<f64>, kg| {
                Some(acc.map_or(kg, |best| best.max(kg)))
            })
    };
    let snatch = best("snatch", to);
    let clean = best("clean_and_jerk", to);
    let total = snatch.zip(clean).map(|(a, b)| rules::round2(a + b));
    let before = from - chrono::Duration::days(1);
    let total_before = best("snatch", before)
        .zip(best("clean_and_jerk", before))
        .map(|(a, b)| rules::round2(a + b));
    let total_delta = total
        .zip(total_before)
        .map(|(now, prev)| rules::round2(now - prev));

    let weights = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, f64),
        "select recorded_on, weight_kg from body_weight_entries where athlete_id = $1 and recorded_on <= $2 order by recorded_on",
        athlete_id,
        to
    )?;
    let body_weight = weights.last().map(|(_, kg)| *kg);
    let body_before = weights
        .iter()
        .rev()
        .find(|(date, _)| *date < from)
        .map(|(_, kg)| *kg);
    let body_delta = body_weight
        .zip(body_before)
        .map(|(now, prev)| rules::round2(now - prev));

    let sex = athlete.sex.as_deref().and_then(Sex::parse);
    let sinclair = match (total, body_weight, sex) {
        (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
        _ => None,
    };
    let history = rules::sinclair_history(&records_all, &weights, sex);
    // Punkty do wykresu: ostatni sprzed miesiąca + te z miesiąca (maks. 12).
    let mut points: Vec<rules::SinclairPoint> = Vec::new();
    if let Some(prev) = history.iter().rev().find(|pt| pt.date < from) {
        points.push(*prev);
    }
    points.extend(history.iter().filter(|pt| pt.date >= from).copied());
    if points.len() > 12 {
        points.drain(..points.len() - 12);
    }
    let sinclair_before = history
        .iter()
        .rev()
        .find(|pt| pt.date < from)
        .and_then(|pt| pt.sinclair);
    let sinclair_delta = sinclair
        .zip(sinclair_before)
        .map(|(now, prev)| rules::round2(now - prev));

    let readiness = dbq!(
        fetch_all,
        pool & state.pool,
        (f64, i16, i16, i32),
        r#"select sleep_hours, pain, fatigue, score from readiness_checkins
           where athlete_id = $1 and checkin_date between $2 and $3"#,
        athlete_id,
        from,
        to
    )?;
    let readiness_checkins = readiness.len() as i64;
    let avg = |values: Vec<f64>| -> Option<f64> {
        (!values.is_empty())
            .then(|| rules::round2(values.iter().sum::<f64>() / values.len() as f64))
    };
    let readiness_avg_score = avg(readiness.iter().map(|r| f64::from(r.3)).collect());
    let readiness_avg_sleep = avg(readiness.iter().map(|r| r.0).collect());
    let readiness_alerts = readiness
        .iter()
        .filter(|(sleep, pain, fatigue, _)| *pain >= 4 || *sleep < 5.0 || *fatigue >= 4)
        .count() as i64;

    let top = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, Option<f64>, Option<f64>),
        r#"select e.name, count(s.id),
                  sum(case when s.skipped or s.success = false then 0 else s.reps * s.weight_kg end),
                  max(case when s.skipped then null else s.weight_kg end)
           from workout_logs l
           join log_sets s on s.log_id = l.id
           join exercises e on e.id = s.exercise_id
           where l.athlete_id = $1 and l.session_date between $2 and $3
           group by e.id, e.name
           order by 3 desc
           limit 5"#,
        athlete_id,
        from,
        to
    )?;
    let top_exercises: Vec<TopExercise> = top
        .into_iter()
        .map(|(name, sets, volume, best)| TopExercise {
            name,
            sets,
            volume_kg: rules::round2(volume.unwrap_or(0.0)),
            best_kg: best.unwrap_or(0.0),
        })
        .collect();

    Ok(MonthlyReport {
        athlete_id,
        athlete_name: athlete.display_name,
        group_name: athlete.group_name,
        weight_category: athlete.weight_category,
        month: format!("{year:04}-{month:02}"),
        month_label: report::month_label(year, month),
        period_from: from,
        period_to: to,
        generated_on: rules::warsaw_now().date_naive(),
        planned_sessions: planned,
        present,
        late,
        excused,
        absent,
        attendance_rate,
        logged_sessions,
        volume_kg: rules::round2(volume),
        sets,
        reps,
        success_rate,
        records_in_month,
        snatch_kg: snatch,
        clean_and_jerk_kg: clean,
        total_kg: total,
        total_delta_kg: total_delta,
        body_weight_kg: body_weight,
        body_weight_delta_kg: body_delta,
        sinclair,
        sinclair_delta,
        sinclair_points: points,
        readiness_checkins,
        readiness_avg_score,
        readiness_avg_sleep_hours: readiness_avg_sleep,
        readiness_alerts,
        weeks,
        top_exercises,
    })
}

async fn monthly_report_summary(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(athlete_id): Path<Uuid>,
    Query(query): Query<MonthQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_athlete(&state, &actor, athlete_id).await?;
    let report = build_report(&state, athlete_id, query.month.as_deref()).await?;
    Ok(Json(json!(report)))
}

fn slug(name: &str) -> String {
    let folded: String = name
        .chars()
        .map(|ch| match ch {
            'ą' | 'Ą' => 'a',
            'ć' | 'Ć' => 'c',
            'ę' | 'Ę' => 'e',
            'ł' | 'Ł' => 'l',
            'ń' | 'Ń' => 'n',
            'ó' | 'Ó' => 'o',
            'ś' | 'Ś' => 's',
            'ź' | 'Ź' | 'ż' | 'Ż' => 'z',
            other if other.is_ascii_alphanumeric() => other.to_ascii_lowercase(),
            _ => '-',
        })
        .collect();
    let slug = folded
        .split('-')
        .filter(|part| !part.is_empty())
        .collect::<Vec<_>>()
        .join("-");
    if slug.is_empty() {
        "zawodnik".to_string()
    } else {
        slug
    }
}

async fn monthly_report_pdf(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(athlete_id): Path<Uuid>,
    Query(query): Query<MonthQuery>,
) -> Result<impl IntoResponse, AppError> {
    require_athlete(&state, &actor, athlete_id).await?;
    let report = build_report(&state, athlete_id, query.month.as_deref()).await?;
    let pdf = report::render_pdf(&report);
    audit(
        &state,
        actor.id,
        "monthly_report_download",
        "athlete",
        Some(athlete_id),
        json!({ "month": report.month }),
    )
    .await?;
    let filename = format!("raport-{}-{}.pdf", slug(&report.athlete_name), report.month);
    Ok((
        [
            (
                header::CONTENT_TYPE,
                HeaderValue::from_static("application/pdf"),
            ),
            (
                header::CONTENT_DISPOSITION,
                HeaderValue::from_str(&format!("attachment; filename=\"{filename}\""))
                    .unwrap_or_else(|_| HeaderValue::from_static("attachment")),
            ),
            (
                header::CACHE_CONTROL,
                HeaderValue::from_static("private, no-store"),
            ),
        ],
        pdf,
    ))
}
