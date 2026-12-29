use super::*;

#[derive(sqlx::FromRow)]
pub(super) struct ClubRow {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) city: String,
    pub(super) address: String,
    pub(super) description: String,
}

pub(super) async fn load_club(state: &AppState, id: Uuid) -> Result<ClubRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        ClubRow,
        r#"select id, name, city, address, description from clubs
           where id = $1 and archived_at is null"#,
        id
    )?
    .ok_or(AppError::NotFound)
}

/// Dostęp do panelu klubu: członek klubu albo superadmin. Zawodnik
/// (rola klubowa athlete bez roli personelu) panelu nie widzi.
pub(super) fn require_club_view(actor: &Actor, club_id: Uuid) -> Result<(), AppError> {
    if actor.is_superadmin() {
        return Ok(());
    }
    match actor.club_role(club_id) {
        Some("club_admin" | "coach") if actor.is_staff() => Ok(()),
        _ => Err(AppError::Forbidden),
    }
}

pub(super) fn require_club_admin(actor: &Actor, club_id: Uuid) -> Result<(), AppError> {
    if actor.is_superadmin() || actor.is_club_admin(Some(club_id)) {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

pub(super) fn club_json(club: &ClubRow, my_role: Option<&str>) -> Value {
    json!({
        "id": club.id,
        "name": club.name,
        "city": club.city,
        "address": club.address,
        "description": club.description,
        "my_role": my_role,
    })
}

pub(super) async fn club_counts(state: &AppState, club_id: Uuid) -> Result<Value, AppError> {
    let (coaches, athletes, groups): (i64, i64, i64) = dbq!(
        fetch_one,
        pool & state.pool,
        (i64, i64, i64),
        r#"select
             (select count(*) from club_members cm join users u on u.id = cm.user_id
              where cm.club_id = $1 and cm.club_role in ('club_admin', 'coach')
                and u.archived_at is null and u.hidden = false),
             (select count(*) from athletes a join users u on u.id = a.user_id
              where a.club_id = $1 and u.archived_at is null and u.blocked = false
                and u.hidden = false),
             (select count(*) from groups where club_id = $1)"#,
        club_id
    )?;
    Ok(json!({"coaches": coaches, "athletes": athletes, "groups": groups}))
}

pub(super) async fn list_clubs(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    // Superadmin widzi wszystkie kluby, personel tylko swoje.
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ClubRow,
        r#"select id, name, city, address, description from clubs
           where archived_at is null
             and ($1::bool or id in (select club_id from club_members where user_id = $2))
           order by name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut out = Vec::new();
    for club in rows {
        // Zawodnik bez roli personelu nie widzi panelu klubu.
        if !actor.is_superadmin() && !actor.is_staff() {
            continue;
        }
        let mut value = club_json(&club, actor.club_role(club.id));
        if let Some(object) = value.as_object_mut() {
            object.insert("counts".into(), club_counts(&state, club.id).await?);
        }
        out.push(value);
    }
    Ok(Json(json!({ "clubs": out })))
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct NewClub {
    pub(super) name: String,
    pub(super) city: Option<String>,
    pub(super) address: Option<String>,
    pub(super) description: Option<String>,
    /// Istniejące konto personelu, które od razu zostaje adminem klubu.
    pub(super) admin_user_id: Option<Uuid>,
}

pub(super) async fn create_club(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewClub>,
) -> Result<Json<Value>, AppError> {
    if !actor.is_superadmin() {
        return Err(AppError::Forbidden);
    }
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa klubu")?;
    let city = optional_text(body.city, 80, "Miasto")?;
    let address = optional_text(body.address, 160, "Adres")?;
    let description = optional_text(body.description, 500, "Opis klubu")?;
    if let Some(admin_id) = body.admin_user_id {
        let role: Option<String> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select role from users where id = $1 and archived_at is null",
            admin_id
        )?;
        if !matches!(role.as_deref(), Some("coach" | "superadmin")) {
            return Err(AppError::validation(
                "Adminem klubu może być tylko trener albo superadmin".into(),
            ));
        }
    }
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into clubs (name, city, address, description)
           values ($1, $2, $3, $4) returning id"#,
        name,
        city,
        address,
        description
    )?;
    // Zakładający superadmin też jest adminem nowego klubu.
    accounts::ensure_member_tx(&mut tx, id, actor.id, "club_admin").await?;
    if let Some(admin_id) = body.admin_user_id {
        accounts::ensure_member_tx(&mut tx, id, admin_id, "club_admin").await?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "club",
        Some(id),
        json!({"name": name, "club_id": id}),
    )
    .await?;
    tx.commit().await?;
    let club = load_club(&state, id).await?;
    Ok(Json(
        json!({ "club": club_json(&club, Some("club_admin")) }),
    ))
}

pub(super) fn optional_text(
    value: Option<String>,
    max: usize,
    label: &str,
) -> Result<String, AppError> {
    match value {
        None => Ok(String::new()),
        Some(raw) if raw.trim().is_empty() => Ok(String::new()),
        Some(raw) => validate::trimmed(&raw, 1, max, label),
    }
}

pub(super) async fn club_detail(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    let club = load_club(&state, id).await?;
    require_club_view(&actor, id)?;
    let admin = actor.is_superadmin() || actor.is_club_admin(Some(id));

    // Trenerzy klubu (personel) z liczbą zawodników i grup.
    let coaches = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, String, String, bool, i64, i64),
        r#"select u.id, u.login, u.display_name, u.role, cm.club_role, u.blocked,
                  (select count(*) from athletes a join users au on au.id = a.user_id
                   where a.coach_id = u.id and a.club_id = $1
                     and au.archived_at is null and au.blocked = false and au.hidden = false),
                  (select count(*) from groups g where g.coach_id = u.id and g.club_id = $1)
           from club_members cm
           join users u on u.id = cm.user_id
           where cm.club_id = $1 and cm.club_role in ('club_admin', 'coach')
             and u.archived_at is null and (u.hidden = false or u.id = $2)
           order by case cm.club_role when 'club_admin' then 0 else 1 end, u.display_name"#,
        id,
        actor.id
    )?;

    // Grupy: admin klubu wszystkie, trener tylko swoje.
    let groups = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, String, i64),
        r#"select g.id, g.coach_id, g.name, u.display_name,
                  (select count(*) from athletes a join users au on au.id = a.user_id
                   where au.hidden = false
                     and (a.group_id = g.id
                          or exists (select 1 from athlete_groups ag
                                     where ag.athlete_id = a.user_id
                                       and ag.group_id = g.id)))
           from groups g
           join users u on u.id = g.coach_id
           where g.club_id = $1 and ($2::bool or g.coach_id = $3)
           order by g.name"#,
        id,
        admin,
        actor.id
    )?;

    // Zawodnicy: admin klubu wszystkich, trener tylko swoich.
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            Uuid,
            String,
            Option<Uuid>,
            Option<String>,
            Option<String>
        ),
        r#"select a.user_id, u.login, u.display_name, a.coach_id, cu.display_name,
                  a.group_id, g.name, a.weight_category
           from athletes a
           join users u on u.id = a.user_id
           join users cu on cu.id = a.coach_id
           left join groups g on g.id = a.group_id
           where a.club_id = $1 and ($2::bool or a.coach_id = $3)
             and u.archived_at is null and u.blocked = false
             and (u.hidden = false or a.user_id = $3)
           order by u.display_name"#,
        id,
        admin,
        actor.id
    )?;

    let group_map = crate::athlete_groups::load_map(&state.pool).await?;
    Ok(Json(json!({
        "club": club_json(&club, actor.club_role(id)),
        "counts": club_counts(&state, id).await?,
        "can_manage": admin,
        "coaches": coaches.into_iter().map(|(user_id, login, display_name, role, club_role, blocked, athlete_count, group_count)| json!({
            "user_id": user_id, "login": login, "display_name": display_name,
            "role": role, "club_role": club_role, "blocked": blocked,
            "athlete_count": athlete_count, "group_count": group_count,
        })).collect::<Vec<_>>(),
        "groups": groups.into_iter().map(|(group_id, coach_id, name, coach_name, athlete_count)| json!({
            "id": group_id, "coach_id": coach_id, "name": name,
            "coach_name": coach_name, "athlete_count": athlete_count, "club_id": id,
        })).collect::<Vec<_>>(),
        "athletes": athletes.into_iter().map(|(user_id, login, display_name, coach_id, coach_name, group_id, group_name, weight_category)| {
            let groups = group_map.get(&user_id).cloned().unwrap_or_default();
            json!({
                "user_id": user_id, "login": login, "display_name": display_name,
                "coach_id": coach_id, "coach_name": coach_name,
                "group_id": group_id, "group_name": group_name,
                "group_ids": groups.iter().map(|(id, _)| *id).collect::<Vec<_>>(),
                "group_names": groups.iter().map(|(_, name)| name.clone()).collect::<Vec<_>>(),
                "weight_category": weight_category, "club_id": id,
            })
        }).collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct PatchClub {
    pub(super) name: Option<String>,
    pub(super) city: Option<String>,
    pub(super) address: Option<String>,
    pub(super) description: Option<String>,
}

pub(super) async fn patch_club(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchClub>,
) -> Result<Json<Value>, AppError> {
    let club = load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    let name = match body.name {
        Some(raw) => validate::trimmed(&raw, 2, 120, "Nazwa klubu")?,
        None => club.name.clone(),
    };
    let city = match body.city {
        Some(raw) => optional_text(Some(raw), 80, "Miasto")?,
        None => club.city.clone(),
    };
    let address = match body.address {
        Some(raw) => optional_text(Some(raw), 160, "Adres")?,
        None => club.address.clone(),
    };
    let description = match body.description {
        Some(raw) => optional_text(Some(raw), 500, "Opis klubu")?,
        None => club.description.clone(),
    };
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update clubs set name = $2, city = $3, address = $4, description = $5,
               updated_at = now()
           where id = $1"#,
        id,
        name,
        city,
        address,
        description
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "club",
        Some(id),
        json!({"club_id": id, "name": name}),
    )
    .await?;
    tx.commit().await?;
    let club = load_club(&state, id).await?;
    Ok(Json(
        json!({ "club": club_json(&club, actor.club_role(id)) }),
    ))
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct NewCoach {
    pub(super) login: String,
    pub(super) display_name: String,
    pub(super) sex: Option<String>,
    pub(super) password: Option<String>,
    /// `coach` (domyślnie) albo `club_admin`.
    pub(super) club_role: Option<String>,
    /// Trener z własnym profilem zawodnika (trenuje też sam).
    pub(super) has_athlete_profile: Option<bool>,
}

/// Tworzenie konta trenerskiego przez admina klubu (hasło tymczasowe
/// do przekazania trenerowi; wymuszona zmiana przy pierwszym logowaniu).
pub(super) async fn create_coach(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<NewCoach>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    let club_role = body.club_role.as_deref().unwrap_or("coach");
    if !matches!(club_role, "coach" | "club_admin") {
        return Err(AppError::validation(
            "Rola klubowa trenera to coach albo club_admin".into(),
        ));
    }
    let password = body.password.unwrap_or_else(auth::generate_password);
    let has_athlete = body.has_athlete_profile.unwrap_or(false);
    let athlete = has_athlete.then_some(AthleteSetup {
        coach_id: None,
        group_id: None,
        group_ids: Vec::new(),
        weight_category: None,
        plan_visibility: None,
        birth_date: None,
        training_days: None,
        club_id: Some(id),
    });
    let user = accounts::create_account(
        &state,
        NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "coach".into(),
            roles: Vec::new(),
            sex: body.sex,
            must_change_password: true,
            has_athlete_profile: has_athlete,
            club_id: Some(id),
            club_role: Some(club_role.to_string()),
        },
        athlete,
        Some((
            actor.id,
            json!({"role": "coach", "club_id": id, "club_role": club_role}),
        )),
    )
    .await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "temporary_password": password,
        "club_id": id,
        "club_role": club_role,
    })))
}
