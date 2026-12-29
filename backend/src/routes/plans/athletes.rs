use super::*;

pub(super) async fn get_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
) -> Result<Json<crate::access::AthleteRow>, AppError> {
    let id = crate::access::resolve_athlete_id(&state, &id).await?;
    Ok(Json(
        crate::access::require_athlete(&state, &actor, id).await?,
    ))
}

pub(super) async fn create_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewAthlete>,
) -> Result<Json<CreatedAthlete>, AppError> {
    require_staff(&actor)?;
    // Trener zakłada zawodnika tylko pod siebie; admin klubu pod
    // dowolnego trenera swojego klubu, superadmin pod każdego.
    let coach_id = body.coach_id.unwrap_or(actor.id);
    if !actor.can_manage_coach(coach_id) {
        return Err(AppError::NotFound);
    }
    let password = match body.password {
        Some(value) => value,
        None => crate::auth::generate_password(),
    };
    // Profil walidujemy przed założeniem konta; konto, profil i audyt
    // powstają potem w jednej transakcji.
    let birth_date = parse_birth_date(body.birth_date.as_deref())?;
    let training_days = parse_training_days(body.training_days.as_deref())?;
    let user = crate::accounts::create_account(
        &state,
        crate::accounts::NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "athlete".into(),
            roles: Vec::new(),
            sex: Some(body.sex),
            must_change_password: true,
            has_athlete_profile: true,
            club_id: None,
            club_role: None,
        },
        Some(crate::accounts::AthleteSetup {
            coach_id: Some(coach_id),
            group_id: body
                .group_id
                .or_else(|| body.group_ids.as_ref().and_then(|ids| ids.first().copied())),
            group_ids: body.group_ids.clone().unwrap_or_default(),
            weight_category: body.weight_category,
            plan_visibility: body.plan_visibility,
            birth_date,
            training_days,
            club_id: None,
        }),
        Some((actor.id, serde_json::json!({"role": "athlete"}))),
    )
    .await?;
    Ok(Json(CreatedAthlete {
        user: crate::state::UserDto::from(&user),
        temporary_password: password,
    }))
}

pub(super) async fn patch_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
    ValidatedJson(body): ValidatedJson<PatchAthlete>,
) -> Result<Json<crate::access::AthleteRow>, AppError> {
    let id = crate::access::resolve_athlete_id(&state, &id).await?;
    let current = crate::access::require_athlete(&state, &actor, id).await?;
    if actor.id == id && !actor.is_staff() {
        if body.group_id.is_some()
            || body.group_ids.is_some()
            || body.plan_visibility.is_some()
            || body.coach_id.is_some()
        {
            return Err(AppError::Forbidden);
        }
    } else {
        require_staff(&actor)?;
    }
    let name = match body.display_name {
        Some(value) => Some(validate::trimmed(&value, 2, 80, "Imię i nazwisko")?),
        None => None,
    };
    if let Some(Some(sex)) = &body.sex {
        if sex != "male" && sex != "female" {
            return Err(AppError::validation("Płeć: male albo female".into()));
        }
    }
    // birth_date: brak = zachowaj, null/pusty = wyczyść, data = ustaw.
    let birth_date = match &body.birth_date {
        Some(Some(raw)) => Some(parse_birth_date(Some(raw))?),
        Some(None) => Some(None),
        None => None,
    };
    let training_days = parse_training_days(body.training_days.as_deref())?;
    // Przeniesienie zawodnika do innego trenera: superadmin zawsze,
    // admin klubu w obrębie klubu; zwykły trener nie przenosi.
    let coach_id = match body.coach_id {
        Some(next) if next != current.coach_id => {
            if actor.can_manage_coach(next)
                && (actor.is_superadmin() || actor.is_club_admin(current.club_id))
            {
                next
            } else {
                return Err(AppError::Forbidden);
            }
        }
        _ => current.coach_id,
    };
    let visibility_change = body.plan_visibility.clone();
    let profile_changed = body
        .sex
        .as_ref()
        .is_some_and(|sex| sex.as_deref() != current.sex.as_deref())
        || birth_date.is_some_and(|birth| birth != current.birth_date)
        // Pełny formularz profilu (web) wysyła płeć, datę i kategorię
        // razem — pusta kategoria znaczy tam „wyczyść”.
        || (body.sex.is_some() && birth_date.is_some());
    let mut tx = state.pool.begin().await?;
    if let Some(name) = name {
        dbq!(
            execute,
            tx tx,
            "update users set display_name = $2, updated_at = now() where id = $1",
            id,
            name
        )?;
    }
    if let Some(sex) = body.sex {
        dbq!(
            execute,
            tx tx,
            "update users set sex = $2, updated_at = now() where id = $1",
            id,
            sex
        )?;
    }
    // Data urodzenia przed ensure: walidacja kategorii PZPC 2026 zależy
    // od grupy wiekowej. Zmiana płci albo daty bez nowej kategorii kasuje
    // starą (web czyści pole), zamiast ją przywracać.
    crate::accounts::save_profile_tx(&mut tx, id, birth_date, training_days).await?;
    let weight_category = match body.weight_category {
        Some(Some(value)) if !value.trim().is_empty() => Some(value),
        Some(_) => None,
        None if profile_changed => None,
        None => current.weight_category,
    };
    // group_ids obecne = pełna lista członkostw (pusta czyści grupy,
    // główna = group_id albo pierwsza z listy). Samo group_id ze
    // starego klienta zmienia tylko główną i dopisuje członkostwo,
    // pozostałe grupy zostają.
    let primary = match &body.group_ids {
        Some(ids) => body
            .group_id
            .flatten()
            .filter(|group_id| ids.contains(group_id))
            .or_else(|| ids.first().copied()),
        None => match body.group_id {
            Some(group_id) => group_id,
            None => current.group_id,
        },
    };
    crate::accounts::ensure_athlete_tx(
        &mut tx,
        id,
        coach_id,
        primary,
        weight_category,
        body.plan_visibility.or(Some(current.plan_visibility)),
        None,
    )
    .await?;
    if let Some(ids) = &body.group_ids {
        crate::athlete_groups::set_groups_tx(&mut tx, id, coach_id, ids, primary).await?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "athlete",
        Some(id),
        serde_json::json!({"plan_visibility": visibility_change}),
    )
    .await?;
    tx.commit().await?;
    get_athlete(State(state), Ready(actor), Path(id.to_string())).await
}

pub(super) fn parse_birth_date(raw: Option<&str>) -> Result<Option<NaiveDate>, AppError> {
    match raw {
        Some(raw) if !raw.trim().is_empty() => Ok(Some(validate::date(raw)?)),
        _ => Ok(None),
    }
}

pub(super) fn parse_training_days(raw: Option<&str>) -> Result<Option<String>, AppError> {
    match raw {
        Some(raw) => Ok(Some(validate::training_days(raw)?)),
        None => Ok(None),
    }
}

pub(super) async fn reset_athlete_password(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<String>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let id = crate::access::resolve_athlete_id(&state, &id).await?;
    crate::access::require_athlete(&state, &actor, id).await?;
    let password = crate::auth::generate_password();
    crate::accounts::set_password_audited(&state, id, &password, true, actor.id, "reset_password")
        .await?;
    Ok(Json(serde_json::json!({"temporary_password": password})))
}

pub(super) async fn load_plan(state: &AppState, id: Uuid) -> Result<PlanDto, AppError> {
    let plan = dbq!(
        fetch_optional,
        pool & state.pool,
        PlanRow,
        "select id, coach_id, name, kind, notes, archived_at, updated_at from plans where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let items = dbq!(
        fetch_all,
        pool & state.pool,
        ItemRow,
        r#"select i.id, i.exercise_id, e.name as exercise_name, e.category, e.record_lift,
                  i.sets, i.reps, i.load_type, i.load_value, i.percent_basis,
                  i.percent_exercise_id, src.name as percent_exercise_name,
                  i.notes, i.tempo, i.complex_key, i.set_loads, i.set_load_types, i.set_reps, i.section
           from plan_items i
           join exercises e on e.id = i.exercise_id
           left join exercises src on src.id = i.percent_exercise_id
           where i.plan_id = $1
           order by i.sort_order"#,
        id
    )?;
    Ok(PlanDto {
        id: plan.id,
        name: plan.name,
        kind: plan.kind,
        notes: plan.notes,
        archived: plan.archived_at.is_some(),
        updated_at: plan.updated_at,
        items: items
            .into_iter()
            .map(|item| PlanItemDto {
                id: item.id,
                exercise_id: item.exercise_id,
                exercise_name: item.exercise_name,
                category: item.category,
                record_lift: item.record_lift,
                sets: item.sets,
                reps: item.reps,
                load_type: item.load_type.clone(),
                load_value: item.load_value,
                percent_basis: item.percent_basis,
                percent_exercise_id: item.percent_exercise_id,
                percent_exercise_name: item.percent_exercise_name,
                notes: item.notes,
                tempo: item.tempo,
                complex_key: item.complex_key,
                set_load_types: decode_load_types(
                    &item.set_load_types,
                    &item.load_type,
                    decode_loads(&item.set_loads).len(),
                ),
                set_loads: decode_loads(&item.set_loads),
                set_reps: decode_set_reps(&item.set_reps),
                section: item.section,
            })
            .collect(),
    })
}

pub(super) async fn duplicate_plan_tx(
    tx: &mut crate::pg::Tx<'_>,
    source: &PlanRow,
    coach_id: Uuid,
    name: &str,
    kind: &str,
) -> Result<Uuid, AppError> {
    let id: Uuid = dbq!(scalar_one, tx tx, r#"insert into plans (coach_id, name, kind, notes)
           values ($1, $2, $3, $4) returning id"#, coach_id, name, kind, &source.notes)?;
    dbq!(execute, tx tx, r#"insert into plan_items
           (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, notes,
            percent_exercise_id, tempo, complex_key, set_loads, set_load_types, set_reps, section)
           select $2, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, notes,
                  percent_exercise_id, tempo, complex_key, set_loads, set_load_types, set_reps, section
           from plan_items where plan_id = $1"#, source.id, id)?;
    Ok(id)
}

pub(super) async fn resolve_athletes(
    state: &AppState,
    actor: &crate::auth::Actor,
    athlete_ids: &[Uuid],
    group_id: Option<Uuid>,
) -> Result<Vec<Uuid>, AppError> {
    let mut ids = athlete_ids.to_vec();
    if let Some(group_id) = group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from groups where id = $1",
            group_id
        )?;
        let Some(owner) = owner else {
            return Err(AppError::NotFound);
        };
        if !actor.can_manage_coach(owner) {
            return Err(AppError::NotFound);
        }
        // Ukryty/zablokowany/zarchiwizowany członek grupy jest pomijany,
        // zamiast wywalać całe przypisanie grupy błędem require_athlete.
        let members: Vec<Uuid> = dbq!(
            scalar_all,
            pool & state.pool,
            r#"select a.user_id from athletes a
               join users u on u.id = a.user_id
               where (a.group_id = $1
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = $1))
                 and u.blocked = false and u.archived_at is null
                 and (u.hidden = false or a.user_id = $2 or $3::bool)"#,
            group_id,
            actor.id,
            actor.is_superadmin()
        )?;
        ids.extend(members);
    }
    if ids.is_empty() {
        return Err(AppError::validation("Wskaż zawodnika albo grupę".into()));
    }
    ids.sort();
    ids.dedup();
    for id in &ids {
        crate::access::require_athlete(state, actor, *id).await?;
    }
    Ok(ids)
}

pub(super) async fn require_template(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<(Uuid, String), AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String),
        "select coach_id, name from week_templates where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.can_manage_coach(row.0) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

/// Szablon tygodnia: 1–21 sesji; tego samego dnia może być kilka sesji
/// (np. rano klub, wieczorem siłownia publiczna), każda z własnym miejscem.
pub(super) fn validate_template_days(days: &[TemplateDayIn]) -> Result<(), AppError> {
    if days.is_empty() || days.len() > 21 {
        return Err(AppError::validation(
            "Szablon tygodnia ma od 1 do 21 sesji".into(),
        ));
    }
    for day in days {
        if !(1..=7).contains(&day.weekday) {
            return Err(AppError::validation(
                "Dzień szablonu to liczba 1 (poniedziałek) – 7 (niedziela)".into(),
            ));
        }
        sessions::validate(&day.fields)?;
    }
    Ok(())
}

pub(super) async fn save_template_days_tx(
    tx: &mut crate::pg::Tx<'_>,
    actor: &crate::auth::Actor,
    template_id: Uuid,
    days: &[TemplateDayIn],
) -> Result<(), AppError> {
    validate_template_days(days)?;
    // Najpierw sprawdzamy wszystkie plany, dopiero potem kasujemy stare dni;
    // całość w transakcji wywołującego, więc błąd niczego nie niszczy.
    for day in days {
        let coach: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
            "select coach_id from plans where id = $1 and archived_at is null",
            day.plan_id
        )?;
        match coach {
            Some(coach) if actor.can_manage_coach(coach) => {}
            _ => {
                return Err(AppError::validation(
                    "Plan dnia szablonu nie istnieje, jest w archiwum albo należy do innego trenera"
                        .into(),
                ));
            }
        }
    }
    dbq!(
        execute,
        tx tx,
        "delete from week_template_days where template_id = $1",
        template_id
    )?;
    for (index, day) in days.iter().enumerate() {
        let meta = sessions::validate(&day.fields)?;
        dbq!(
            execute,
            tx tx,
            r#"insert into week_template_days
               (template_id, weekday, plan_id, location_type, location_name,
                session_type, starts_at_time, sort_order)
               values ($1, $2, $3, $4, $5, $6, $7, $8)"#,
            template_id,
            day.weekday,
            day.plan_id,
            &meta.location_type,
            &meta.location_name,
            &meta.session_type,
            &meta.starts_at_time,
            i32::try_from(index).unwrap_or(0)
        )?;
    }
    Ok(())
}

pub(super) async fn template_days(
    state: &AppState,
    id: Uuid,
) -> Result<Vec<serde_json::Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, Uuid, String, String, String, String, Option<String>),
        r#"select d.weekday, d.plan_id, p.name, d.location_type, d.location_name,
                  d.session_type, d.starts_at_time
           from week_template_days d
           join plans p on p.id = d.plan_id
           where d.template_id = $1
           order by d.weekday, d.sort_order"#,
        id
    )?;
    Ok(rows
        .into_iter()
        .map(
            |(
                weekday,
                plan_id,
                name,
                location_type,
                location_name,
                session_type,
                starts_at_time,
            )| {
                serde_json::json!({
                    "weekday": weekday, "plan_id": plan_id, "plan_name": name,
                    "location_type": location_type,
                    "location_label": sessions::location_label(&location_type),
                    "location_name": location_name,
                    "session_type": session_type,
                    "session_type_label": sessions::session_type_label(&session_type),
                    "starts_at_time": starts_at_time,
                })
            },
        )
        .collect())
}
