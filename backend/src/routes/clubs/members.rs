use super::*;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct NewClubAthlete {
    pub(super) login: String,
    pub(super) display_name: String,
    pub(super) sex: String,
    pub(super) coach_id: Uuid,
    pub(super) group_id: Option<Uuid>,
    #[serde(default)]
    pub(super) group_ids: Option<Vec<Uuid>>,
    pub(super) weight_category: Option<String>,
    pub(super) password: Option<String>,
}

/// Zawodnik zakładany przez admina klubu pod wskazanego trenera klubu.
pub(super) async fn create_club_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<NewClubAthlete>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    require_club_coach(&state, id, body.coach_id).await?;
    let password = body.password.unwrap_or_else(auth::generate_password);
    let user = accounts::create_account(
        &state,
        NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "athlete".into(),
            roles: Vec::new(),
            sex: Some(body.sex),
            must_change_password: true,
            has_athlete_profile: true,
            club_id: Some(id),
            club_role: Some("athlete".into()),
        },
        Some(AthleteSetup {
            coach_id: Some(body.coach_id),
            group_id: body
                .group_id
                .or_else(|| body.group_ids.as_ref().and_then(|ids| ids.first().copied())),
            group_ids: body.group_ids.clone().unwrap_or_default(),
            weight_category: body.weight_category,
            plan_visibility: None,
            birth_date: None,
            training_days: None,
            club_id: Some(id),
        }),
        Some((
            actor.id,
            json!({"role": "athlete", "club_id": id, "coach_id": body.coach_id}),
        )),
    )
    .await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "temporary_password": password,
        "club_id": id,
    })))
}

pub(super) async fn require_club_coach(
    state: &AppState,
    club_id: Uuid,
    coach_id: Uuid,
) -> Result<(), AppError> {
    let found: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select cm.user_id from club_members cm
           join users u on u.id = cm.user_id
           where cm.club_id = $1 and cm.user_id = $2
             and cm.club_role in ('club_admin', 'coach')
             and u.archived_at is null and u.blocked = false"#,
        club_id,
        coach_id
    )?;
    if found.is_some() {
        Ok(())
    } else {
        Err(AppError::validation(
            "Wybrany trener nie należy do tego klubu".into(),
        ))
    }
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct AddMember {
    /// Istniejące konto: po id albo po loginie (zaproszenie do klubu).
    pub(super) user_id: Option<Uuid>,
    pub(super) login: Option<String>,
    pub(super) club_role: String,
}

pub(super) async fn add_member(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<AddMember>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    if !matches!(body.club_role.as_str(), "club_admin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola klubowa".into()));
    }
    let user = match (body.user_id, body.login.as_deref()) {
        (Some(user_id), _) => auth::load_user_by_id(&state, user_id)
            .await
            .map_err(|_| AppError::validation("Nie ma takiego konta".into()))?,
        (None, Some(login)) => auth::load_user_by_login(&state, &login.trim().to_lowercase())
            .await?
            .ok_or_else(|| AppError::validation("Nie ma konta o takim loginie".into()))?,
        (None, None) => {
            return Err(AppError::validation(
                "Podaj login albo id istniejącego konta".into(),
            ));
        }
    };
    check_role_compatible(&user.role, user.has_athlete_profile, &body.club_role)?;
    if user.blocked || auth::user_archived(&state, user.id).await? {
        return Err(AppError::validation(
            "Nie można dodać zablokowanego ani zarchiwizowanego konta".into(),
        ));
    }
    // Bez kradzieży zawodnika/trenera: konto należące już do innego
    // klubu może przenieść tylko superadmin albo samo konto; admin
    // klubu dodaje wyłącznie konta bez klubu (albo już swoje).
    // Istniejąca przynależność do TEGO klubu = konflikt, rolę zmienia
    // PATCH członka, nie ponowne dodanie.
    let memberships: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select club_id from club_members where user_id = $1",
        user.id
    )?;
    if memberships.contains(&id) {
        return Err(AppError::conflict(
            "Konto jest już członkiem tego klubu — rolę zmień edycją członka".into(),
        ));
    }
    let athlete_club: Option<Option<Uuid>> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select club_id from athletes where user_id = $1",
        user.id
    )?;
    let belongs_elsewhere =
        !memberships.is_empty() || athlete_club.flatten().is_some_and(|club_id| club_id != id);
    if belongs_elsewhere && !actor.is_superadmin() && actor.id != user.id {
        return Err(AppError::conflict(
            "Konto należy już do innego klubu — najpierw musi zostać z niego usunięte albo przenieść je może superadmin".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"insert into club_members (club_id, user_id, club_role) values ($1, $2, $3)"#,
        id,
        user.id,
        body.club_role
    )?;
    if body.club_role == "athlete" {
        dbq!(
            execute,
            tx tx,
            "update athletes set club_id = $2, updated_at = now() where user_id = $1",
            user.id,
            id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "add_member",
        "club",
        Some(id),
        json!({"club_id": id, "user_id": user.id, "club_role": body.club_role}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "club_id": id,
        "club_role": body.club_role,
    })))
}

pub(super) fn check_role_compatible(
    user_role: &str,
    has_athlete_profile: bool,
    club_role: &str,
) -> Result<(), AppError> {
    match club_role {
        "club_admin" | "coach" if !matches!(user_role, "coach" | "superadmin") => Err(
            AppError::validation("Trenerem klubu może być tylko konto trenera".into()),
        ),
        "athlete" if !has_athlete_profile => Err(AppError::validation(
            "Zawodnikiem klubu może być tylko konto z profilem zawodnika".into(),
        )),
        _ => Ok(()),
    }
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct PatchMember {
    pub(super) club_role: String,
}

pub(super) async fn patch_member(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, user_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<PatchMember>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    if !matches!(body.club_role.as_str(), "club_admin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola klubowa".into()));
    }
    let user = auth::load_user_by_id(&state, user_id)
        .await
        .map_err(|_| AppError::NotFound)?;
    check_role_compatible(&user.role, user.has_athlete_profile, &body.club_role)?;
    let current: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select club_role from club_members where club_id = $1 and user_id = $2",
        id,
        user_id
    )?;
    let Some(current) = current else {
        return Err(AppError::NotFound);
    };
    if current == "club_admin" && body.club_role != "club_admin" {
        require_not_last_admin(&state, id).await?;
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update club_members set club_role = $3 where club_id = $1 and user_id = $2",
        id,
        user_id,
        body.club_role
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update_member",
        "club",
        Some(id),
        json!({"club_id": id, "user_id": user_id, "from": current, "club_role": body.club_role}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({ "ok": true, "club_role": body.club_role })))
}

pub(super) async fn require_not_last_admin(
    state: &AppState,
    club_id: Uuid,
) -> Result<(), AppError> {
    let admins: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from club_members where club_id = $1 and club_role = 'club_admin'",
        club_id
    )?;
    if admins <= 1 {
        return Err(AppError::validation(
            "Klub musi mieć co najmniej jednego admina klubu".into(),
        ));
    }
    Ok(())
}

pub(super) async fn remove_member(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, user_id)): Path<(Uuid, Uuid)>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    let current: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select club_role from club_members where club_id = $1 and user_id = $2",
        id,
        user_id
    )?;
    let Some(current) = current else {
        return Err(AppError::NotFound);
    };
    if current == "club_admin" {
        require_not_last_admin(&state, id).await?;
    }
    if matches!(current.as_str(), "club_admin" | "coach") {
        // Trenera z zawodnikami w klubie najpierw trzeba odciążyć —
        // inaczej zawodnicy zostaliby bez trenera w klubie.
        let athletes: i64 = dbq!(
            scalar_one,
            pool & state.pool,
            r#"select count(*) from athletes
               where coach_id = $2 and club_id = $1 and user_id <> $2"#,
            id,
            user_id
        )?;
        if athletes > 0 {
            return Err(AppError::validation(format!(
                "Trener ma {athletes} zawodników w tym klubie — najpierw przenieś ich do innego trenera"
            )));
        }
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "delete from club_members where club_id = $1 and user_id = $2",
        id,
        user_id
    )?;
    if current == "athlete" {
        dbq!(
            execute,
            tx tx,
            "update athletes set club_id = null, updated_at = now() where user_id = $1 and club_id = $2",
            user_id,
            id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "remove_member",
        "club",
        Some(id),
        json!({"club_id": id, "user_id": user_id, "club_role": current}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({ "ok": true })))
}
