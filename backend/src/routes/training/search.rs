use super::*;

pub(super) async fn plan_preview(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let id = crate::access::resolve_athlete_id(&state, &id).await?;
    let athlete = require_athlete(&state, &actor, id).await?;
    let now = rules::warsaw_now();
    let today = now.date_naive();
    let tomorrow = today + chrono::Duration::days(1);
    let visibility = rules::PlanVisibility::parse(&athlete.plan_visibility)
        .unwrap_or(rules::PlanVisibility::TodayAndTomorrowAfter18);
    let tomorrow_visible = rules::date_is_visible_at_hour(
        visibility,
        now,
        tomorrow,
        crate::flags::plan_tomorrow_hour(&state).await,
    );
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, String, Option<String>),
        r#"select pa.assigned_date, p.name, e.name
           from plan_assignments pa
           join plans p on p.id = pa.plan_id and p.archived_at is null
           left join plan_items pi on pi.plan_id = p.id
           left join exercises e on e.id = pi.exercise_id and e.archived_at is null
           where pa.athlete_id = $1 and pa.archived_at is null
             and pa.assigned_date in ($2, $3)
           order by pa.assigned_date, pi.sort_order"#,
        id,
        today,
        tomorrow
    )?;
    let mut today_items = Vec::new();
    let mut tomorrow_items = Vec::new();
    let mut today_plan = None;
    let mut tomorrow_plan = None;
    for (date, plan, exercise) in rows {
        if date == today {
            today_plan = Some(plan);
            if let Some(exercise) = exercise {
                today_items.push(exercise);
            }
        } else {
            tomorrow_plan = Some(plan);
            if let Some(exercise) = exercise {
                tomorrow_items.push(exercise);
            }
        }
    }
    Ok(Json(json!({
        "athlete_id": id,
        "slug": athlete.slug,
        "today": { "plan": today_plan, "exercises": today_items, "visible": true },
        "tomorrow": {
            "plan": tomorrow_plan,
            "exercises": tomorrow_items,
            "visible": tomorrow_visible,
        },
        "now": now.format("%H:%M").to_string(),
    })))
}

pub(super) async fn search(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<SearchQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let raw = query.q.unwrap_or_default();
    let pattern = if raw.trim().is_empty() {
        None
    } else {
        Some(validate::like_contains(&raw))
    };
    let exercises = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select id, name from exercises
           where archived_at is null and ($1::text is null or name ilike $1 escape '\')
           order by name limit 8"#,
        pattern
    )?;
    let staff_view = actor.is_staff() && actor.preview_as.is_none();
    let athletes = if staff_view {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String, Option<String>),
            r#"select a.user_id, u.display_name, a.slug
               from athletes a
               join users u on u.id = a.user_id
               where u.archived_at is null and u.blocked = false
                 and (u.hidden = false or a.user_id = $2)
                 and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
                 and ($3::text is null or u.display_name ilike $3 escape '\' or u.login ilike $3 escape '\')
               order by u.display_name limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern
        )?
    } else {
        Vec::new()
    };
    let mut athletes = athletes;
    for (id, _name, slug) in &mut athletes {
        if slug.is_none() {
            *slug = crate::access::ensure_athlete_slug(&state, *id).await?;
        }
    }
    let plans = if staff_view {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String),
            r#"select id, name from plans
               where archived_at is null and ($1::bool or coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = coach_id))
                 and ($3::text is null or name ilike $3 escape '\')
               order by name limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern
        )?
    } else {
        Vec::new()
    };
    let from = query.from.as_deref().map(validate::date).transpose()?;
    let to = query.to.as_deref().map(validate::date).transpose()?;
    let logs = if staff_view {
        dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String, NaiveDate),
            r#"select l.id, u.display_name, l.session_date
               from workout_logs l
               join users u on u.id = l.athlete_id
               join athletes a on a.user_id = l.athlete_id
               where ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
                 and ($3::text is null or u.display_name ilike $3 escape '\')
                 and ($4::date is null or l.session_date >= $4)
                 and ($5::date is null or l.session_date <= $5)
               order by l.session_date desc
               limit 8"#,
            actor.is_superadmin(),
            actor.id,
            pattern,
            from,
            to
        )?
    } else {
        Vec::new()
    };
    Ok(Json(json!({
        "exercises": exercises.into_iter().map(|(id, name)| json!({"id": id, "name": name, "kind": "exercise"})).collect::<Vec<_>>(),
        "athletes": athletes.into_iter().map(|(id, name, slug)| json!({"id": id, "slug": slug, "name": name, "kind": "athlete"})).collect::<Vec<_>>(),
        "plans": plans.into_iter().map(|(id, name)| json!({"id": id, "name": name, "kind": "plan"})).collect::<Vec<_>>(),
        "logs": logs.into_iter().map(|(id, name, date)| json!({"id": id, "name": name, "date": date, "kind": "log"})).collect::<Vec<_>>(),
    })))
}

// ---------------------------------------------------------------------------
// Forma zawodnika, alerty trenera i rankingi okresowe (premium P1).

#[derive(sqlx::FromRow)]
pub(super) struct ScopedAthlete {
    pub(super) user_id: Uuid,
    pub(super) display_name: String,
    pub(super) slug: Option<String>,
    pub(super) sex: Option<String>,
    #[allow(dead_code)]
    pub(super) group_id: Option<Uuid>,
}

/// Zawodnicy w zakresie aktora: trener — swoi, superadmin — wszyscy,
/// zawodnik/podgląd — grupa oglądanego zawodnika (albo tylko on).
pub(super) async fn scoped_athletes(
    state: &AppState,
    actor: &Actor,
) -> Result<Vec<ScopedAthlete>, AppError> {
    let athlete_mode = !actor.is_staff() || actor.preview_as.is_some();
    // Zawodnik/podgląd: suma wszystkich grup oglądanego zawodnika
    // (warunek wspólnej grupy w zapytaniu), bez filtra jednej grupy.
    if athlete_mode {
        require_athlete(state, actor, actor.effective_id()).await?;
    }
    let group_filter: Option<Uuid> = None;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ScopedAthlete,
        r#"select a.user_id, u.display_name, a.slug, u.sex, a.group_id
           from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and (u.hidden = false or a.user_id = $5)
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($3::uuid is null or a.group_id = $3
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $3))
             and (not $4::bool or $3::uuid is not null or a.user_id = $5
                  or exists (select 1 from athlete_groups mine
                             join athlete_groups theirs
                               on theirs.group_id = mine.group_id
                             where mine.athlete_id = $5
                               and theirs.athlete_id = a.user_id)
                  or (a.group_id is not null and a.group_id in
                        (select group_id from athlete_groups where athlete_id = $5))
                  or exists (select 1 from athletes me
                             where me.user_id = $5 and me.group_id is not null
                               and (me.group_id = a.group_id
                                    or exists (select 1 from athlete_groups ag2
                                               where ag2.athlete_id = a.user_id
                                                 and ag2.group_id = me.group_id))))
           order by u.display_name"#,
        actor.is_superadmin() || athlete_mode,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    let mut rows = rows;
    for row in &mut rows {
        if row.slug.is_none() {
            row.slug = crate::access::ensure_athlete_slug(state, row.user_id).await?;
        }
    }
    Ok(rows)
}

pub(super) async fn athlete_form(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
) -> Result<Json<serde_json::Value>, AppError> {
    let id = crate::access::resolve_athlete_id(&state, &id).await?;
    let athlete = require_athlete(&state, &actor, id).await?;
    let prs = current_prs(&state, id).await?;
    let body = latest_body(&state, id).await?;
    let total = prs
        .get("snatch")
        .copied()
        .zip(prs.get("clean_and_jerk").copied())
        .map(|(a, b)| rules::round2(a + b));
    let sinclair = match (total, body, athlete.sex.as_deref().and_then(Sex::parse)) {
        (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
        _ => None,
    };
    let history = dbq!(
        fetch_all,
        pool & state.pool,
        (String, f64, NaiveDate),
        r#"select lift, weight_kg, achieved_on from personal_records
           where athlete_id = $1 and archived_at is null
           order by achieved_on, created_at"#,
        id
    )?;
    // Trend dwuboju: najlepszy łączny wynik na koniec każdego z 6 miesięcy.
    let today = rules::warsaw_now().date_naive();
    let mut trend = Vec::new();
    for back in (0..6).rev() {
        let month_start = first_of_month(today, -back);
        let month_end = first_of_month(today, -back + 1) - chrono::Duration::days(1);
        let best = |lift: &str| {
            history
                .iter()
                .filter(|(name, _, date)| name == lift && *date <= month_end)
                .map(|(_, kg, _)| *kg)
                .fold(None::<f64>, |acc, kg| Some(acc.map_or(kg, |a| a.max(kg))))
        };
        let month_total = best("snatch")
            .zip(best("clean_and_jerk"))
            .map(|(a, b)| rules::round2(a + b));
        trend.push(json!({
            "month": month_start.format("%Y-%m").to_string(),
            "total": month_total,
            "sinclair": match (month_total, body, athlete.sex.as_deref().and_then(Sex::parse)) {
                (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
                _ => None,
            },
        }));
    }
    let recent_prs: Vec<serde_json::Value> = history
        .iter()
        .rev()
        .filter(|(lift, _, _)| lift != "total")
        .take(5)
        .map(|(lift, kg, date)| json!({"lift": lift, "weight_kg": kg, "achieved_on": date}))
        .collect();
    let since = today - chrono::Duration::days(182);
    let marks = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool, bool, bool),
        r#"select session_date, present, late, excused from attendance
           where athlete_id = $1 and session_date >= $2 order by session_date"#,
        id,
        since
    )?;
    let summary = rules::attendance_summary(today, &marks);
    Ok(Json(json!({
        "athlete_id": id,
        "slug": athlete.slug,
        "display_name": athlete.display_name,
        "sex": athlete.sex,
        "current": {
            "snatch": prs.get("snatch"),
            "clean_and_jerk": prs.get("clean_and_jerk"),
            "total": total,
            "body_weight_kg": body,
            "sinclair": sinclair,
        },
        "trend": trend,
        "recent_prs": recent_prs,
        "attendance": {
            "summary": summary,
            "heatmap": marks.into_iter().map(|(date, present, late, excused)| json!({
                "date": date, "present": present, "late": late, "excused": excused
            })).collect::<Vec<_>>(),
        },
    })))
}

pub(super) fn first_of_month(today: NaiveDate, offset: i32) -> NaiveDate {
    let total = today.year() * 12 + today.month() as i32 - 1 + offset;
    let year = total.div_euclid(12);
    let month = (total.rem_euclid(12) + 1) as u32;
    NaiveDate::from_ymd_opt(year, month, 1).unwrap_or(today)
}
