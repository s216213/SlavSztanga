use super::*;

// ---------------------------------------------------------------------------
// Tick automatycznych nieobecności
// ---------------------------------------------------------------------------

pub async fn auto_absence_tick(state: &AppState) -> Result<(), AppError> {
    auto_absence_tick_at(state, rules::warsaw_now()).await
}

/// Tick z jawnym „teraz” (Europe/Warsaw) — testowalny. Sprawdza sesje
/// z dziś i wczoraj, których koniec + próg z flagi
/// `auto_absence_delay_hours` (domyślnie 3 h) już minął. Flaga
/// `auto_absence` wyłącza tick w całości.
pub async fn auto_absence_tick_at(
    state: &AppState,
    now: DateTime<chrono_tz::Tz>,
) -> Result<(), AppError> {
    auto_absence_run_at(state, now).await.map(|_| ())
}

/// Jak tick, ale zwraca raport liczbowy dla Dev tools
/// ({enabled, delay_hours, sessions, marked, notified_coaches}).
pub async fn auto_absence_run_at(
    state: &AppState,
    now: DateTime<chrono_tz::Tz>,
) -> Result<serde_json::Value, AppError> {
    if !crate::flags::flag_bool(state, "auto_absence").await {
        return Ok(json!({ "enabled": false, "sessions": 0, "marked": 0, "notified_coaches": 0 }));
    }
    let delay_hours = crate::flags::flag_i64(state, "auto_absence_delay_hours")
        .await
        .clamp(0, 48);
    let (mut sessions, mut marked, mut notified) = (0_i64, 0_i64, 0_i64);
    let today = now.date_naive();
    for date in [today - chrono::Duration::days(1), today] {
        let weekday = i16::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
        let schedules = dbq!(
            fetch_all,
            pool & state.pool,
            ScheduleRow,
            &format!("{SCHEDULE_SELECT} where active and weekday = $1"),
            weekday
        )?;
        for schedule in schedules {
            let Some(end) = NaiveTime::parse_from_str(&schedule.end_time, "%H:%M").ok() else {
                continue;
            };
            let Some(session_end) = Warsaw.from_local_datetime(&date.and_time(end)).single() else {
                continue;
            };
            if now < session_end + chrono::Duration::hours(delay_hours) {
                continue;
            }
            sessions += 1;
            let (session_marked, session_notified) =
                mark_auto_absences(state, &schedule, date, weekday).await?;
            marked += session_marked;
            notified += session_notified;
        }
    }
    let report = json!({
        "enabled": true,
        "delay_hours": delay_hours,
        "sessions": sessions,
        "marked": marked,
        "notified_coaches": notified,
    });
    crate::platform::record_tick(state, "auto_absence", report.clone()).await;
    Ok(report)
}

/// Zwraca (nowo oznaczeni, powiadomieni trenerzy).
async fn mark_auto_absences(
    state: &AppState,
    schedule: &ScheduleRow,
    date: NaiveDate,
    weekday: i16,
) -> Result<(i64, i64), AppError> {
    // Zawodnicy klubu (i grupy, jeśli wpis grupowy) bez obecności
    // i bez dziennika na ten dzień — tylko ci, którzy tego dnia mają
    // trening: dzień treningowy profilu albo przypisany plan na ten dzień.
    let missing = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select a.user_id, u.display_name
           from athletes a
           join users u on u.id = a.user_id
           where a.club_id = $1
             and ($2::uuid is null or a.group_id = $2
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $2))
             and u.blocked = false and u.archived_at is null and u.hidden = false
             and ((',' || a.training_days || ',') like '%,' || $4 || ',%'
                  or exists (select 1 from plan_assignments pa
                             join plans p on p.id = pa.plan_id and p.archived_at is null
                             where pa.athlete_id = a.user_id
                               and pa.assigned_date = $3
                               and pa.archived_at is null
                               and pa.confirmation_status <> 'rejected'))
             and not exists (
                 select 1 from attendance att
                 where att.athlete_id = a.user_id and att.session_date = $3)
             and not exists (
                 select 1 from workout_logs wl
                 where wl.athlete_id = a.user_id and wl.session_date = $3)
           order by u.display_name"#,
        schedule.club_id,
        schedule.group_id,
        date,
        weekday.to_string()
    )?;
    let mut marked = 0_i64;
    for (athlete_id, _name) in &missing {
        let inserted = dbq!(
            execute,
            pool & state.pool,
            r#"insert into attendance
               (athlete_id, session_date, assignment_id, present, marked_by,
                late, excused, note, auto)
               values ($1, $2, null, false, null, false, false, '', true)
               on conflict (athlete_id, session_date) where assignment_id is null
               do nothing"#,
            athlete_id,
            date
        )?;
        marked += i64::try_from(inserted.rows_affected()).unwrap_or(0);
    }
    // Lista do powiadomienia z bieżącego stanu auto (odporna na restart
    // między oznaczeniem a wysyłką; edycja trenera zdejmuje z listy).
    let absent: Vec<String> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select u.display_name
           from attendance att
           join athletes a on a.user_id = att.athlete_id
           join users u on u.id = a.user_id
           where a.club_id = $1
             and ($2::uuid is null or a.group_id = $2
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $2))
             and att.session_date = $3 and att.auto and att.present = false
             and u.hidden = false
           order by u.display_name"#,
        schedule.club_id,
        schedule.group_id,
        date
    )?;
    if absent.is_empty() {
        return Ok((marked, 0));
    }
    // Trenerzy klubu: członkowie z rolą coach/club_admin; awaryjnie
    // trenerzy oznaczonych zawodników.
    let mut coaches: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select cm.user_id from club_members cm
           join users u on u.id = cm.user_id
           where cm.club_id = $1 and cm.club_role in ('club_admin', 'coach')
             and u.blocked = false and u.archived_at is null"#,
        schedule.club_id
    )?;
    if coaches.is_empty() {
        coaches = dbq!(
            scalar_all,
            pool & state.pool,
            r#"select distinct a.coach_id
               from attendance att
               join athletes a on a.user_id = att.athlete_id
               where a.club_id = $1
                 and ($2::uuid is null or a.group_id = $2
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $2))
                 and att.session_date = $3 and att.auto and att.present = false"#,
            schedule.club_id,
            schedule.group_id,
            date
        )?;
    }
    let body = format!(
        "Sesja {} ({}–{}): nieobecni bez wpisu dziennika: {}. \
         Oznaczono automatycznie — możesz poprawić w obecności.",
        date.format("%d.%m.%Y"),
        schedule.start_time,
        schedule.end_time,
        absent.join(", ")
    );
    let mut notified = 0_i64;
    for coach_id in coaches {
        let inserted = dbq!(
            execute,
            pool & state.pool,
            r#"insert into auto_absence_notifications (coach_id, session_date, schedule_id)
               values ($1, $2, $3)
               on conflict do nothing"#,
            coach_id,
            date,
            schedule.id
        )?;
        if inserted.rows_affected() == 0 {
            continue;
        }
        notify::notify_user(
            state,
            coach_id,
            "auto_absence",
            "Automatyczne nieobecności",
            &body,
            None,
        )
        .await?;
        notified += 1;
    }
    Ok((marked, notified))
}
