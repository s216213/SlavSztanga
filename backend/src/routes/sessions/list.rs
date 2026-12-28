use super::*;

#[derive(Deserialize)]
pub(super) struct SessionsQuery {
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
    pub(super) location_type: Option<String>,
    pub(super) session_type: Option<String>,
    pub(super) athlete_id: Option<Uuid>,
}

pub(super) async fn list_sessions(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<SessionsQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let today = rules::warsaw_now().date_naive();
    let from = match &query.from {
        Some(value) => validate::date(value)?,
        None => today - chrono::Duration::days(7),
    };
    let to = match &query.to {
        Some(value) => validate::date(value)?,
        None => today + chrono::Duration::days(28),
    };
    if from > to || (to - from).num_days() > 400 {
        return Err(AppError::validation(
            "Zakres sesji: maksymalnie 400 dni, od nie później niż do".into(),
        ));
    }
    if let Some(location) = &query.location_type {
        if !sessions::LOCATION_TYPES.contains(&location.as_str()) {
            return Err(AppError::validation("Nieznane miejsce treningu".into()));
        }
    }
    if let Some(kind) = &query.session_type {
        if !sessions::SESSION_TYPES.contains(&kind.as_str()) {
            return Err(AppError::validation("Nieznany typ sesji".into()));
        }
    }
    // Zawodnik widzi tylko swoje sesje i tylko w zakresie widoczności planu;
    // trener swoich zawodników (albo jednego wskazanego), superadmin wszystkich.
    let (athlete_filter, vis_from, vis_to) = if actor.is_staff() && actor.preview_as.is_none() {
        if let Some(athlete_id) = query.athlete_id {
            require_athlete(&state, &actor, athlete_id).await?;
        }
        (query.athlete_id, from, to)
    } else {
        let athlete_id = actor.preview_as.unwrap_or(actor.id);
        let athlete = require_athlete(&state, &actor, athlete_id).await?;
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        let (v_from, v_to) = rules::visible_range_at_hour(
            visibility,
            rules::warsaw_now(),
            crate::flags::plan_tomorrow_hour(&state).await,
        );
        // Własne sesje zawodnik widzi zawsze (sam je dodał); ograniczenie
        // widoczności dotyczy planów od trenera — egzekwowane w SQL przez
        // warunek na source, więc zakres zapytania zostaje pełny.
        let _ = (v_from, v_to);
        (Some(athlete_id), v_from, v_to)
    };
    let restrict_visibility = !(actor.is_staff() && actor.preview_as.is_none());
    #[derive(sqlx::FromRow)]
    struct SessionListRow {
        id: Uuid,
        athlete_id: Uuid,
        display_name: String,
        assigned_date: NaiveDate,
        plan_id: Uuid,
        plan_name: String,
        location_type: String,
        location_name: String,
        session_type: String,
        starts_at_time: Option<String>,
        source: String,
        confirmation_status: String,
        has_log: bool,
        program_id: Option<Uuid>,
        program_week_no: Option<i32>,
        program_status: Option<String>,
        program_visibility: Option<String>,
        program_block_status: Option<String>,
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        SessionListRow,
        r#"select pa.id, pa.athlete_id, u.display_name, pa.assigned_date,
                  pa.plan_id, p.name as plan_name, pa.location_type, pa.location_name,
                  pa.session_type, pa.starts_at_time, pa.source,
                  pa.confirmation_status,
                  exists(select 1 from workout_logs wl where wl.assignment_id = pa.id) as has_log,
                  pa.program_id, pa.program_week_no,
                  pr.status as program_status, pr.visibility as program_visibility,
                  pb.status as program_block_status
           from plan_assignments pa
           left join programs pr on pr.id = pa.program_id
           left join program_blocks pb on pb.id = pa.program_block_id
           join athletes a on a.user_id = pa.athlete_id
           join users u on u.id = pa.athlete_id
           join plans p on p.id = pa.plan_id and p.archived_at is null
           where pa.archived_at is null
             and pa.assigned_date between $1 and $2
             and ($3::uuid is null or pa.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($6::text is null or pa.location_type = $6)
             and ($7::text is null or pa.session_type = $7)
             and (not $8::bool or pa.source = 'athlete' or pa.program_id is not null
                  or pa.assigned_date between $9 and $10)
             and (u.hidden = false or pa.athlete_id = $5 or $11::bool)
           order by pa.assigned_date, pa.starts_at_time, pa.created_at
           limit 1000"#,
        from,
        to,
        athlete_filter,
        actor.is_superadmin() || !actor.is_staff(),
        actor.id,
        &query.location_type,
        &query.session_type,
        restrict_visibility,
        vis_from,
        vis_to,
        actor.is_superadmin()
    )?;
    let rows: Vec<SessionListRow> = if restrict_visibility {
        rows.into_iter()
            .filter(|row| {
                if row.source == "athlete" {
                    return true;
                }
                if row.program_id.is_some() {
                    return crate::programs::session_visible(
                        row.program_status.as_deref().unwrap_or("draft"),
                        row.program_block_status.as_deref(),
                        row.program_visibility.as_deref().unwrap_or("14_days"),
                        row.assigned_date,
                        today,
                    );
                }
                row.assigned_date >= vis_from && row.assigned_date <= vis_to
            })
            .collect()
    } else {
        rows
    };
    Ok(Json(json!({
        "from": from,
        "to": to,
        "sessions": rows.into_iter().map(|row| json!({
            "assignment_id": row.id,
            "athlete_id": row.athlete_id,
            "display_name": row.display_name,
            "date": row.assigned_date,
            "plan_id": row.plan_id,
            "plan_name": row.plan_name,
            "location_type": row.location_type,
            "location_label": sessions::location_label(&row.location_type),
            "location_name": row.location_name,
            "session_type": row.session_type,
            "session_type_label": sessions::session_type_label(&row.session_type),
            "starts_at_time": row.starts_at_time,
            "source": row.source,
            "confirmation_status": row.confirmation_status,
            "has_log": row.has_log,
            "program_id": row.program_id,
            "program_week_no": row.program_week_no,
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
pub(super) struct StatsQuery {
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
    pub(super) athlete_id: Option<Uuid>,
}

/// Frekwencja (sesje zaplanowane/wykonane/obecność) i objętość (kg z serii)
/// osobno dla każdego miejsca treningu — scenariusz 3× klub + 3× siłownia.
pub(super) async fn stats_by_location(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<StatsQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let today = rules::warsaw_now().date_naive();
    let from = match &query.from {
        Some(value) => validate::date(value)?,
        None => today - chrono::Duration::days(83),
    };
    let to = match &query.to {
        Some(value) => validate::date(value)?,
        None => today,
    };
    if from > to || (to - from).num_days() > 800 {
        return Err(AppError::validation(
            "Zakres statystyk: maksymalnie 800 dni".into(),
        ));
    }
    let athlete_filter = if actor.is_staff() && actor.preview_as.is_none() {
        if let Some(athlete_id) = query.athlete_id {
            require_athlete(&state, &actor, athlete_id).await?;
        }
        query.athlete_id
    } else {
        Some(actor.preview_as.unwrap_or(actor.id))
    };
    let scope_all = actor.is_superadmin() || !actor.is_staff();
    // Zaplanowane sesje i wykonane wpisy per miejsce.
    let planned = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, i64),
        r#"select pa.location_type, count(*),
                  sum(case when exists(select 1 from workout_logs wl where wl.assignment_id = pa.id)
                           then 1 else 0 end)
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           where pa.archived_at is null and pa.confirmation_status != 'rejected'
             and pa.assigned_date between $1 and $2
             and ($3::uuid is null or pa.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by pa.location_type"#,
        from,
        to,
        athlete_filter,
        scope_all,
        actor.id
    )?;
    // Objętość i liczba wpisów dziennika per miejsce (snapshot wpisu).
    let volume = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, f64, i64),
        r#"select wl.location_type, count(distinct wl.id),
                  coalesce(sum(case when ls.skipped = false then ls.reps * ls.weight_kg else 0 end), 0),
                  coalesce(sum(case when ls.skipped = false then ls.reps else 0 end), 0)
           from workout_logs wl
           join athletes a on a.user_id = wl.athlete_id
           left join log_sets ls on ls.log_id = wl.id
           where wl.session_date between $1 and $2
             and ($3::uuid is null or wl.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by wl.location_type"#,
        from,
        to,
        athlete_filter,
        scope_all,
        actor.id
    )?;
    // Obecność oznaczona per sesja/dzień, snapshot miejsca.
    let attendance = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, i64),
        r#"select att.location_type, count(*),
                  sum(case when att.present then 1 else 0 end)
           from attendance att
           join athletes a on a.user_id = att.athlete_id
           where att.session_date between $1 and $2
             and ($3::uuid is null or att.athlete_id = $3)
             and ($4::bool or a.coach_id = $5 or exists (select 1 from club_members cm where cm.user_id = $5 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by att.location_type"#,
        from,
        to,
        athlete_filter,
        scope_all,
        actor.id
    )?;
    let mut out = Vec::new();
    for location in sessions::LOCATION_TYPES {
        let (planned_count, done_count) = planned
            .iter()
            .find(|(key, _, _)| key == location)
            .map(|(_, planned, done)| (*planned, *done))
            .unwrap_or((0, 0));
        let (log_count, volume_kg, reps) = volume
            .iter()
            .find(|(key, _, _, _)| key == location)
            .map(|(_, logs, kg, reps)| (*logs, *kg, *reps))
            .unwrap_or((0, 0.0, 0));
        let (marked, present) = attendance
            .iter()
            .find(|(key, _, _)| key == location)
            .map(|(_, marked, present)| (*marked, *present))
            .unwrap_or((0, 0));
        out.push(json!({
            "location_type": location,
            "location_label": sessions::location_label(location),
            "planned_sessions": planned_count,
            "completed_sessions": done_count,
            "completion_percent": if planned_count > 0 {
                (done_count as f64 * 100.0 / planned_count as f64).round()
            } else { 0.0 },
            "log_entries": log_count,
            "volume_kg": (volume_kg * 10.0).round() / 10.0,
            "total_reps": reps,
            "attendance_marked": marked,
            "attendance_present": present,
            "attendance_percent": if marked > 0 {
                (present as f64 * 100.0 / marked as f64).round()
            } else { 0.0 },
        }));
    }
    Ok(Json(json!({"from": from, "to": to, "by_location": out})))
}
