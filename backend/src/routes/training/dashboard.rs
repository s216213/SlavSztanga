use super::*;

pub(super) async fn dashboard(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AttendanceQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    // Podgląd jako zawodnik widzi dashboard tylko tego zawodnika
    // (filtr preview_as w zapytaniach); preview ustawia wyłącznie
    // staff w extractorze, więc to nie otwiera dashboardu zawodnikom.
    if actor.preview_as.is_none() {
        crate::access::require_staff(&actor)?;
    }
    let date = match query.date {
        Some(value) => validate::date(&value)?,
        None => rules::warsaw_now().date_naive(),
    };
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        DashRow,
        r#"select a.user_id, u.display_name, a.slug,
                  exists(select 1 from plan_assignments pa
                           join plans p on p.id = pa.plan_id and p.archived_at is null
                          where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as has_plan,
                  (select count(*) from plan_items pi
                     join plan_assignments pa on pa.plan_id = pi.plan_id
                     join plans p on p.id = pa.plan_id and p.archived_at is null
                     join exercises e on e.id = pi.exercise_id and e.archived_at is null
                     where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as exercise_count,
                  exists(select 1 from workout_logs wl where wl.athlete_id = a.user_id and wl.session_date = $3) as logged,
                  att.present,
                  att.auto as attendance_auto,
                  (select wl.wellbeing from workout_logs wl where wl.athlete_id = a.user_id and wl.session_date = $3 order by wl.created_at desc limit 1) as wellbeing,
                  coalesce((select sum(pi.sets) from plan_items pi
                     join plan_assignments pa on pa.plan_id = pi.plan_id
                     join plans p on p.id = pa.plan_id and p.archived_at is null
                     join exercises e on e.id = pi.exercise_id and e.archived_at is null
                     where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null), 0) as sets_planned,
                  (select count(*) from log_sets ls
                     join workout_logs wl on wl.id = ls.log_id
                     where wl.athlete_id = a.user_id and wl.session_date = $3 and not ls.skipped) as sets_done,
                  coalesce((select sum(ls.reps * ls.weight_kg) from log_sets ls
                     join workout_logs wl on wl.id = ls.log_id
                     where wl.athlete_id = a.user_id and wl.session_date = $3
                       and not ls.skipped and ls.success), 0.0) as volume_kg
           from athletes a
           join users u on u.id = a.user_id
           left join attendance att on att.athlete_id = a.user_id and att.session_date = $3
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and (u.hidden = false or a.user_id = $2 or a.user_id = $4)
             and ($4::uuid is null or a.user_id = $4)
           order by u.display_name"#,
        actor.is_superadmin() || actor.preview_as.is_some(),
        actor.id,
        date,
        actor.preview_as
    )?;
    let mut rows = rows;
    for row in &mut rows {
        if row.slug.is_none() {
            row.slug = crate::access::ensure_athlete_slug(&state, row.user_id).await?;
        }
    }
    // Obciążenie tygodnia (7 dni do wybranej daty) per zawodnik i drużyny.
    let week_from = date - chrono::Duration::days(6);
    let load_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, f64),
        r#"select wl.athlete_id, wl.session_date,
                  coalesce(sum(case when ls.skipped or not ls.success then 0
                                    else ls.reps * ls.weight_kg end), 0.0)
           from workout_logs wl
           left join log_sets ls on ls.log_id = wl.id
           join athletes a on a.user_id = wl.athlete_id
           where wl.session_date between $1 and $2
             and ($3::bool or a.coach_id = $4 or exists (select 1 from club_members cm where cm.user_id = $4 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and ($5::uuid is null or wl.athlete_id = $5)
           group by wl.athlete_id, wl.session_date"#,
        week_from,
        date,
        actor.is_superadmin() || actor.preview_as.is_some(),
        actor.id,
        actor.preview_as
    )?;
    let mut week_load: HashMap<Uuid, Vec<serde_json::Value>> = HashMap::new();
    let mut team_week: HashMap<NaiveDate, f64> = HashMap::new();
    for offset in 0..7 {
        let day = week_from + chrono::Duration::days(offset);
        team_week.insert(day, 0.0);
    }
    for (_athlete_id, day, volume) in &load_rows {
        *team_week.entry(*day).or_default() += volume;
    }
    // Lookup (zawodnik, dzień) -> obciążenie zamiast skanowania load_rows
    // dla każdego zawodnika i dnia.
    let mut load_by_day: HashMap<(Uuid, NaiveDate), f64> = HashMap::new();
    for (athlete_id, day, volume) in &load_rows {
        *load_by_day.entry((*athlete_id, *day)).or_default() += volume;
    }
    for row in &rows {
        let days = (0..7)
            .map(|offset| {
                let day = week_from + chrono::Duration::days(offset);
                let volume = load_by_day.get(&(row.user_id, day)).copied().unwrap_or(0.0);
                json!({"date": day, "volume_kg": rules::round2(volume)})
            })
            .collect::<Vec<_>>();
        week_load.insert(row.user_id, days);
    }
    let weekday = i32::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
    let statuses: Vec<&str> = rows
        .iter()
        .map(|row| {
            athlete_status(
                row.has_plan,
                row.present,
                row.logged,
                row.sets_planned,
                row.sets_done,
            )
        })
        .collect();
    Ok(Json(json!({
        "date": date,
        "weekday": weekday,
        "training_start": "15:00",
        "training_end": "18:00",
        "now": rules::warsaw_now().format("%H:%M").to_string(),
        "summary": {
            "total": rows.len(),
            "not_started": statuses.iter().filter(|s| **s == "not_started").count(),
            "in_progress": statuses.iter().filter(|s| **s == "in_progress").count(),
            "finished": statuses.iter().filter(|s| **s == "finished").count(),
            "absent": statuses.iter().filter(|s| **s == "absent").count(),
        },
        "team_week_load": (0..7).map(|offset| {
            let day = week_from + chrono::Duration::days(offset);
            json!({"date": day, "volume_kg": rules::round2(team_week.get(&day).copied().unwrap_or(0.0))})
        }).collect::<Vec<_>>(),
        "athletes": rows.into_iter().zip(statuses).map(|(row, status)| json!({
            "athlete_id": row.user_id,
            "slug": row.slug,
            "display_name": row.display_name,
            "has_plan": row.has_plan,
            "exercise_count": row.exercise_count,
            "logged": row.logged,
            "present": row.present,
            "auto": row.attendance_auto.unwrap_or(false),
            "wellbeing": row.wellbeing,
            "status": status,
            "sets_planned": row.sets_planned,
            "sets_done": row.sets_done,
            "volume_kg": rules::round2(row.volume_kg),
            "week_load": week_load.remove(&row.user_id).unwrap_or_default(),
        })).collect::<Vec<_>>()
    })))
}

#[derive(sqlx::FromRow)]
pub(super) struct DashRow {
    pub(super) user_id: Uuid,
    pub(super) display_name: String,
    pub(super) slug: Option<String>,
    pub(super) has_plan: bool,
    pub(super) exercise_count: i64,
    pub(super) logged: bool,
    pub(super) present: Option<bool>,
    pub(super) attendance_auto: Option<bool>,
    pub(super) wellbeing: Option<i16>,
    pub(super) sets_planned: i64,
    pub(super) sets_done: i64,
    pub(super) volume_kg: f64,
}

/// Status zawodnika na dziś z planu, obecności i dziennika.
pub(super) fn athlete_status(
    has_plan: bool,
    present: Option<bool>,
    logged: bool,
    sets_planned: i64,
    sets_done: i64,
) -> &'static str {
    if present == Some(false) {
        return "absent";
    }
    if logged && sets_planned > 0 && sets_done >= sets_planned {
        return "finished";
    }
    if logged {
        return "in_progress";
    }
    if has_plan {
        return "not_started";
    }
    "no_plan"
}

pub(super) async fn progress(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let weights = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, f64),
        "select recorded_on, weight_kg from body_weight_entries where athlete_id = $1 order by recorded_on",
        athlete_id
    )?;
    let records = dbq!(
        fetch_all,
        pool & state.pool,
        (String, NaiveDate, f64),
        r#"select lift, achieved_on, weight_kg from personal_records
           where athlete_id = $1 and archived_at is null order by achieved_on"#,
        athlete_id
    )?;
    let sessions = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, Option<i16>, Option<f64>),
        r#"select l.session_date, l.wellbeing,
                  sum(case when s.skipped or s.success = false then 0 else s.reps * s.weight_kg end) as volume
           from workout_logs l
           left join log_sets s on s.log_id = l.id
           where l.athlete_id = $1
           group by l.id, l.session_date, l.wellbeing
           order by l.session_date"#,
        athlete_id
    )?;
    // Historia dwuboju/Sinclair do wykresu formy (aplikacje zawodnika i trenera).
    let sinclair_history = rules::sinclair_history(
        &records,
        &weights,
        athlete.sex.as_deref().and_then(Sex::parse),
    );
    // Heatmapa obecności: ostatnie ~26 tygodni oznaczeń.
    let since = rules::warsaw_now().date_naive() - chrono::Duration::days(182);
    let marks = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, bool, bool, bool),
        r#"select session_date, present, late, excused from attendance
           where athlete_id = $1 and session_date >= $2 order by session_date"#,
        athlete_id,
        since
    )?;
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "body_weight": weights.into_iter().map(|(date, kg)| json!({"date": date, "kg": kg})).collect::<Vec<_>>(),
        "records": records.into_iter().map(|(lift, date, kg)| json!({"lift": lift, "date": date, "kg": kg})).collect::<Vec<_>>(),
        "sessions": sessions.into_iter().map(|(date, wellbeing, volume)| json!({
            "date": date, "wellbeing": wellbeing, "volume_kg": volume.unwrap_or(0.0)
        })).collect::<Vec<_>>(),
        "sinclair_history": sinclair_history,
        "attendance": marks.into_iter().map(|(date, present, late, excused)| json!({
            "date": date, "present": present, "late": late, "excused": excused
        })).collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
pub(super) struct AchDefQuery {
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
}

pub(super) async fn list_achievement_defs(
    State(state): State<AppState>,
    Ready(_actor): Ready,
    Query(query): Query<AchDefQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AchDef,
        r#"select id, name, description, category, rule, active, sort_order,
                  archived_at is not null as archived
           from achievements
           where (($1::bool and archived_at is null) or ($2::bool and archived_at is not null))
             and (active or $2::bool)
           order by sort_order"#,
        filter.show_active,
        filter.show_archived
    )?;
    Ok(Json(json!({"achievements": rows})))
}

#[derive(Serialize, sqlx::FromRow)]
pub(super) struct AchDef {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) description: String,
    pub(super) category: String,
    pub(super) rule: sqlx::types::Json<serde_json::Value>,
    pub(super) active: bool,
    pub(super) sort_order: i32,
    pub(super) archived: bool,
}

pub(super) async fn my_achievements(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let id = resolve_athlete(&state, &actor, None).await?;
    achievement_view(&state, &actor, id).await
}

pub(super) async fn athlete_achievements(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
) -> Result<Json<serde_json::Value>, AppError> {
    let id = crate::access::resolve_athlete_id(&state, &id).await?;
    achievement_view(&state, &actor, id).await
}

pub(super) async fn achievement_view(
    state: &AppState,
    actor: &Actor,
    id: Uuid,
) -> Result<Json<serde_json::Value>, AppError> {
    require_athlete(state, actor, id).await?;
    let snap = notify::load_snapshot(state, id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            sqlx::types::Json<serde_json::Value>,
            Option<chrono::DateTime<chrono::Utc>>,
        ),
        r#"select a.id, a.name, a.description, a.category, a.rule, aa.earned_at
           from achievements a
           left join athlete_achievements aa
             on aa.achievement_id = a.id and aa.athlete_id = $1
           where a.active and a.archived_at is null
           order by a.sort_order"#,
        id
    )?;
    let achievements = rows
        .into_iter()
        .map(|(id, name, description, category, rule, earned_at)| {
            let parsed =
                serde_json::from_value::<crate::rules::AchievementRule>(rule.0.clone()).ok();
            let (current, target) = parsed
                .as_ref()
                .map(|item| rules::rule_progress(item, &snap))
                .unwrap_or((0.0, 1.0));
            json!({
                "id": id,
                "name": name,
                "description": description,
                "category": category,
                "earned": earned_at.is_some(),
                "earned_at": earned_at,
                "progress": current,
                "target": target,
            })
        })
        .collect::<Vec<_>>();
    Ok(Json(json!({ "achievements": achievements })))
}

/// Filtr skrzynki roli: `audience` albo aliasy `role` / `app`
/// (athlete = skrzynka zawodnika, coach/trainer = skrzynka trenera).
#[derive(Deserialize)]
pub(super) struct AudienceQuery {
    pub(super) audience: Option<String>,
    pub(super) role: Option<String>,
    pub(super) app: Option<String>,
    /// Addytywnie od 1.9.0; stare klienty ignorują `next_cursor` w odpowiedzi.
    pub(super) limit: Option<i64>,
    pub(super) cursor: Option<Uuid>,
}

impl AudienceQuery {
    pub(super) fn resolve(&self) -> Result<Option<&'static str>, AppError> {
        resolve_audience([
            self.audience.as_deref(),
            self.role.as_deref(),
            self.app.as_deref(),
        ])
    }
}

pub(super) fn resolve_audience<'a>(
    values: impl IntoIterator<Item = Option<&'a str>>,
) -> Result<Option<&'static str>, AppError> {
    let mut resolved: Option<&'static str> = None;
    for value in values.into_iter().flatten() {
        let parsed = match value.trim().to_ascii_lowercase().as_str() {
            "athlete" => "athlete",
            "coach" | "trainer" => "coach",
            _ => {
                return Err(AppError::validation(
                    "Nieznana skrzynka powiadomień: użyj athlete albo coach".into(),
                ));
            }
        };
        match resolved {
            None => resolved = Some(parsed),
            Some(previous) if previous != parsed => {
                return Err(AppError::validation(
                    "Sprzeczne filtry skrzynki powiadomień".into(),
                ));
            }
            _ => {}
        }
    }
    Ok(resolved)
}
