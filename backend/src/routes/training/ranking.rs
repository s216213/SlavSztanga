use super::*;

pub(super) async fn ranking(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<RankQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    if let Some(sex) = &query.sex
        && !matches!(sex.as_str(), "male" | "female")
    {
        return Err(AppError::validation("Płeć: male albo female".into()));
    }
    if let Some(category) = &query.category
        && !validate::WEIGHT_CATEGORIES.contains(&category.as_str())
    {
        return Err(AppError::validation(
            "Nieznana kategoria wagowa PZPC 2026".into(),
        ));
    }
    for age in [query.min_age, query.max_age].into_iter().flatten() {
        if !(0..=100).contains(&age) {
            return Err(AppError::validation("Wiek: od 0 do 100 lat".into()));
        }
    }
    if query
        .min_age
        .zip(query.max_age)
        .is_some_and(|(min, max)| min > max)
    {
        return Err(AppError::validation(
            "Minimalny wiek nie może być większy od maksymalnego".into(),
        ));
    }
    if let Some(group_id) = query.group_id {
        let exists: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select id from groups where id = $1",
            group_id
        )?;
        if exists.is_none() {
            return Err(AppError::validation("Wybrana grupa nie istnieje".into()));
        }
    }
    // Podgląd jako zawodnik = ranking widziany oczami tego zawodnika
    // (jego grupa), nie zakres trenera.
    let athlete_mode = !actor.is_staff() || actor.preview_as.is_some();
    // Zawodnik widzi sumę wszystkich swoich grup; jawny filtr działa
    // tylko dla grupy, do której należy. Trener filtruje po dowolnej.
    let group_filter = if athlete_mode {
        let athlete = require_athlete(&state, &actor, actor.effective_id()).await?;
        query
            .group_id
            .filter(|group_id| athlete.group_ids.contains(group_id))
    } else {
        query.group_id
    };
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        RankSql,
        r#"select a.user_id, u.display_name, u.sex, a.group_id, g.name as group_name,
                  a.weight_category, a.birth_date, a.coach_id, a.club_id, a.slug
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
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
                                                 and ag2.group_id = me.group_id))))"#,
        actor.is_superadmin() || athlete_mode,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    // Batch zamiast N+1: rekordy i najnowsza masa dla wszystkich zawodników
    // z rankingu w dwóch zapytaniach zbiorczych (ten sam zakres widoczności
    // co główne zapytanie), potem tylko lookupy w pamięci.
    let scope_all = actor.is_superadmin() || athlete_mode;
    let pr_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           join users u on u.id = a.user_id
           where pr.archived_at is null and u.blocked = false and u.archived_at is null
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
           group by pr.athlete_id, pr.lift"#,
        scope_all,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    let mut prs_by_athlete: HashMap<Uuid, HashMap<String, f64>> = HashMap::new();
    for (athlete_id, lift, weight) in pr_rows {
        if let Some(weight) = weight {
            prs_by_athlete
                .entry(athlete_id)
                .or_default()
                .insert(lift, weight);
        }
    }
    let body_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, f64),
        r#"select bw.athlete_id, bw.weight_kg
           from body_weight_entries bw
           join athletes a on a.user_id = bw.athlete_id
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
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
           order by bw.athlete_id, bw.recorded_on desc"#,
        scope_all,
        actor.id,
        group_filter,
        athlete_mode,
        actor.effective_id()
    )?;
    let mut body_by_athlete: HashMap<Uuid, f64> = HashMap::new();
    for (athlete_id, weight) in body_rows {
        // Pierwszy wpis per zawodnik = najnowszy (sortowanie malejące).
        body_by_athlete.entry(athlete_id).or_insert(weight);
    }
    let group_map = crate::athlete_groups::load_map(&state.pool).await?;
    let empty_prs: HashMap<String, f64> = HashMap::new();
    let mut ranked = Vec::new();
    for mut row in rows {
        if row.slug.is_none() {
            row.slug = crate::access::ensure_athlete_slug(&state, row.user_id).await?;
        }
        // Te same reguły co require_athlete/can_see_athlete, ale bez zapytania
        // per wiersz: trener widzi swoich, admin klubu zawodników klubu.
        if !athlete_mode && !actor.is_superadmin() && actor.is_staff() {
            let visible = (actor.role == "coach" && row.coach_id == Some(actor.id))
                || actor.is_club_admin(row.club_id)
                || row.user_id == actor.id;
            if !visible {
                continue;
            }
        }
        if query
            .sex
            .as_deref()
            .is_some_and(|sex| row.sex.as_deref() != Some(sex))
        {
            continue;
        }
        if query
            .category
            .as_deref()
            .is_some_and(|category| row.weight_category.as_deref() != Some(category))
        {
            continue;
        }
        if query.min_age.is_some() || query.max_age.is_some() {
            let Some(birth) = row.birth_date else {
                continue;
            };
            let today = rules::warsaw_now().date_naive();
            let mut age = today.year() - birth.year();
            if (today.month(), today.day()) < (birth.month(), birth.day()) {
                age -= 1;
            }
            if query.min_age.is_some_and(|min| age < min)
                || query.max_age.is_some_and(|max| age > max)
            {
                continue;
            }
        }
        let prs = prs_by_athlete.get(&row.user_id).unwrap_or(&empty_prs);
        let body = body_by_athlete.get(&row.user_id).copied();
        let total = prs
            .get("snatch")
            .copied()
            .zip(prs.get("clean_and_jerk").copied())
            .map(|(a, b)| rules::round2(a + b));
        let sinclair = match (total, body, row.sex.as_deref().and_then(Sex::parse)) {
            (Some(total), Some(body), Some(sex)) => Some(rules::sinclair_total(total, body, sex)),
            _ => None,
        };
        ranked.push(json!({
            "athlete_id": row.user_id,
            "slug": row.slug,
            "display_name": row.display_name,
            "group_id": row.group_id,
            "group_name": row.group_name,
            "group_ids": group_map.get(&row.user_id).map(|groups| groups.iter().map(|(id, _)| *id).collect::<Vec<_>>()).unwrap_or_default(),
            "group_names": group_map.get(&row.user_id).map(|groups| groups.iter().map(|(_, name)| name.clone()).collect::<Vec<_>>()).unwrap_or_default(),
            "body_weight_kg": body,
            "sex": row.sex,
            "weight_category": row.weight_category,
            "snatch": prs.get("snatch"),
            "clean_and_jerk": prs.get("clean_and_jerk"),
            "total": total,
            "sinclair": sinclair,
        }));
    }
    // Remis Sinclaira = ta sama lokata (1, 1, 3); kolejność w remisie
    // deterministyczna: dwubój malejąco, potem nazwisko.
    ranked.sort_by(|a, b| {
        let sinclair =
            |row: &serde_json::Value| row.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        let total =
            |row: &serde_json::Value| row.get("total").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        sinclair(b)
            .partial_cmp(&sinclair(a))
            .unwrap_or(std::cmp::Ordering::Equal)
            .then_with(|| {
                total(b)
                    .partial_cmp(&total(a))
                    .unwrap_or(std::cmp::Ordering::Equal)
            })
            .then_with(|| {
                a.get("display_name")
                    .and_then(|v| v.as_str())
                    .unwrap_or_default()
                    .cmp(
                        b.get("display_name")
                            .and_then(|v| v.as_str())
                            .unwrap_or_default(),
                    )
            })
    });
    let mut rank = 0_i64;
    let mut previous: Option<f64> = None;
    for (index, row) in ranked.iter_mut().enumerate() {
        let sinclair = row.get("sinclair").and_then(|v| v.as_f64());
        if sinclair != previous {
            rank = i64::try_from(index + 1).unwrap_or(i64::MAX);
            previous = sinclair;
        }
        row.as_object_mut()
            .expect("obiekt")
            .insert("rank".into(), json!(rank));
    }
    Ok(Json(json!({"rows": ranked})))
}

#[derive(Deserialize)]
pub(super) struct RankQuery {
    pub(super) group_id: Option<Uuid>,
    pub(super) sex: Option<String>,
    pub(super) category: Option<String>,
    pub(super) min_age: Option<i32>,
    pub(super) max_age: Option<i32>,
}

#[derive(sqlx::FromRow)]
pub(super) struct RankSql {
    pub(super) user_id: Uuid,
    pub(super) display_name: String,
    pub(super) slug: Option<String>,
    pub(super) sex: Option<String>,
    pub(super) group_id: Option<Uuid>,
    pub(super) group_name: Option<String>,
    pub(super) weight_category: Option<String>,
    pub(super) birth_date: Option<NaiveDate>,
    pub(super) coach_id: Option<Uuid>,
    pub(super) club_id: Option<Uuid>,
}

#[derive(Deserialize)]
pub(super) struct AttendanceQuery {
    pub(super) date: Option<String>,
    pub(super) athlete_id: Option<Uuid>,
}

#[derive(Deserialize)]
pub(super) struct MarkIn {
    pub(super) athlete_id: Uuid,
    /// Oznaczenie per sesja (przypisanie planu); brak = oznaczenie dzienne
    /// jak dotychczas (wsteczna zgodność).
    #[serde(default)]
    pub(super) assignment_id: Option<Uuid>,
    pub(super) present: Option<bool>,
    #[serde(default)]
    pub(super) late: Option<bool>,
    #[serde(default)]
    pub(super) excused: Option<bool>,
    #[serde(default)]
    pub(super) note: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct AttendanceBody {
    pub(super) date: String,
    pub(super) marks: Vec<MarkIn>,
}

pub(super) async fn list_attendance(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AttendanceQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let date = match query.date {
        Some(value) => validate::date(&value)?,
        None => rules::warsaw_now().date_naive(),
    };
    // Podgląd jako zawodnik pokazuje obecność tego zawodnika.
    let athlete_filter = actor.preview_as.or(query.athlete_id);
    if let Some(athlete_id) = athlete_filter {
        require_athlete(&state, &actor, athlete_id).await?;
        let rows = dbq!(
            fetch_all,
            pool & state.pool,
            (
                NaiveDate,
                bool,
                bool,
                bool,
                String,
                Option<Uuid>,
                String,
                bool
            ),
            r#"select session_date, present, late, excused, note, assignment_id, location_type, auto
               from attendance
               where athlete_id = $1 order by session_date desc limit 1000"#,
            athlete_id
        )?;
        let marks: Vec<(NaiveDate, bool, bool, bool)> = rows
            .iter()
            .map(|(date, present, late, excused, _, _, _, _)| (*date, *present, *late, *excused))
            .collect();
        let summary = rules::attendance_summary(rules::warsaw_now().date_naive(), &marks);
        return Ok(Json(json!({
            "athlete_id": athlete_id,
            "summary": summary,
            "stats": summary,
            "marks": rows.into_iter().map(|(session_date, present, late, excused, note, assignment_id, location_type, auto)| json!({
                "date": session_date, "present": present, "late": late, "excused": excused,
                "auto": auto,
                "note": note, "assignment_id": assignment_id,
                "location_type": location_type,
                "location_label": sessions::location_label(&location_type),
            })).collect::<Vec<_>>()
        })));
    }
    crate::access::require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            Option<bool>,
            Option<bool>,
            Option<bool>,
            Option<String>,
            String,
            Option<bool>,
            bool
        ),
        r#"select a.user_id, u.display_name, att.present, att.late, att.excused, att.note, a.training_days, att.auto,
                  exists(select 1 from plan_assignments pa
                           join plans p on p.id = pa.plan_id and p.archived_at is null
                          where pa.athlete_id = a.user_id and pa.assigned_date = $3 and pa.archived_at is null) as has_plan
           from athletes a
           join users u on u.id = a.user_id
           left join attendance att on att.athlete_id = a.user_id and att.session_date = $3
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
             and (u.hidden = false or a.user_id = $2)
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id,
        date
    )?;
    // Statystyki per zawodnik z całej historii, jednym zapytaniem.
    let history = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, bool, bool, bool),
        r#"select att.athlete_id, att.session_date, att.present, att.late, att.excused
           from attendance att
           join athletes a on a.user_id = att.athlete_id
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut by_athlete: HashMap<Uuid, Vec<(NaiveDate, bool, bool, bool)>> = HashMap::new();
    for (athlete_id, session_date, present, late, excused) in history {
        by_athlete
            .entry(athlete_id)
            .or_default()
            .push((session_date, present, late, excused));
    }
    let today = rules::warsaw_now().date_naive();
    let weekday = i32::try_from(date.weekday().num_days_from_monday()).unwrap_or(0) + 1;
    Ok(Json(json!({
        "date": date,
        "weekday": weekday,
        "marks": rows.into_iter().map(|(athlete_id, display_name, present, late, excused, note, training_days, auto, has_plan)| {
            let training_day = training_days.split(',').any(|part| part.trim() == weekday.to_string());
            let summary = rules::attendance_summary(
                today,
                by_athlete.get(&athlete_id).map(Vec::as_slice).unwrap_or(&[]),
            );
            json!({
                "athlete_id": athlete_id,
                "display_name": display_name,
                "present": present,
                "late": late.unwrap_or(false),
                "excused": excused.unwrap_or(false),
                "auto": auto.unwrap_or(false),
                "note": note.unwrap_or_default(),
                "training_day": training_day || has_plan,
                "status": if present.is_none() { if training_day || has_plan { "unmarked" } else { "no_training" } } else if present == Some(true) && late.unwrap_or(false) { "late" } else if present == Some(true) { "present" } else if excused.unwrap_or(false) { "excused" } else { "absent" },
                "has_plan": has_plan,
                "summary": summary,
                "stats": summary,
            })
        }).collect::<Vec<_>>()
    })))
}
