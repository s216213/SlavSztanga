use super::*;

pub(super) async fn list_groups(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<serde_json::Value>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, Option<Uuid>, String),
        r#"select g.id, g.coach_id, g.name, g.club_id, u.display_name from groups g
           join users u on u.id = g.coach_id
           where ($1::bool or g.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = g.coach_id))
           order by g.name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    // Członkowie grup w jednym zapytaniu (bez N+1), zakres jak lista grup.
    let members = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        r#"select g.id, a.user_id from athletes a
           join groups g on g.id = a.group_id
                or exists (select 1 from athlete_groups ag
                           where ag.athlete_id = a.user_id and ag.group_id = g.id)
           join users u on u.id = a.user_id
           where ($1::bool or g.coach_id = $2 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $2 and mine.club_role = 'club_admin' where cm.user_id = g.coach_id))
             and u.blocked = false and u.archived_at is null
             and (u.hidden = false or a.user_id = $2)
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(
        rows.into_iter()
            .map(|(id, coach_id, name, club_id, coach_name)| {
                let athlete_ids: Vec<Uuid> = members
                    .iter()
                    .filter(|(group_id, _)| *group_id == id)
                    .map(|(_, athlete_id)| *athlete_id)
                    .collect();
                serde_json::json!({
                    "id": id,
                    "coach_id": coach_id,
                    "coach_name": coach_name,
                    "club_id": club_id,
                    "name": name,
                    "athlete_count": athlete_ids.len(),
                    "athlete_ids": athlete_ids,
                })
            })
            .collect(),
    ))
}

pub(super) async fn create_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewGroup>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    // Trener tworzy grupę dla siebie; admin klubu także dla trenerów
    // swojego klubu, superadmin dla każdego.
    let coach_id = body.coach_id.unwrap_or(actor.id);
    if !actor.can_manage_coach(coach_id) {
        return Err(AppError::NotFound);
    }
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa grupy")?;
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into groups (coach_id, name, club_id)
           values ($1, $2, (select club_id from club_members where user_id = $1
                            order by case club_role when 'club_admin' then 0 when 'coach' then 1 else 2 end
                            limit 1))
           returning id"#,
        coach_id,
        &name
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "group",
        Some(id),
        serde_json::json!({"name": name, "coach_id": coach_id}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(
        serde_json::json!({"id": id, "name": name, "coach_id": coach_id}),
    ))
}

pub(super) async fn patch_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchGroup>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let owner: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select coach_id from groups where id = $1",
        id
    )?;
    let Some(owner) = owner else {
        return Err(AppError::NotFound);
    };
    if !actor.can_manage_coach(owner) {
        return Err(AppError::NotFound);
    }
    let name = validate::trimmed(&body.name, 2, 80, "Nazwa grupy")?;
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update groups set name = $2 where id = $1",
        id,
        &name
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "group",
        Some(id),
        serde_json::json!({"name": name}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({"id": id, "name": name})))
}

/// Grupa widoczna dla aktora: właściciel albo superadmin, inaczej 404
/// (nie zdradzamy cudzych grup).
pub(super) async fn own_group(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<(Uuid, String), AppError> {
    let row: Option<(Uuid, String)> = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String),
        "select coach_id, name from groups where id = $1",
        id
    )?;
    let Some((owner, name)) = row else {
        return Err(AppError::NotFound);
    };
    if !actor.can_manage_coach(owner) {
        return Err(AppError::NotFound);
    }
    Ok((owner, name))
}

/// Usunięcie grupy NIE kasuje zawodników: tracą tylko to jedno
/// członkostwo (athlete_groups kasuje FK), grupa główna przechodzi
/// na kolejną grupę zawodnika, a przypisania planów/wydarzenia
/// tracą tylko powiązanie z grupą (FK on delete set null).
pub(super) async fn delete_group(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name) = own_group(&state, &actor, id).await?;
    let mut tx = state.pool.begin().await?;
    let detached = dbq!(
        execute,
        tx tx,
        r#"update athletes set group_id = (
               select ag.group_id from athlete_groups ag
               join groups g on g.id = ag.group_id
               where ag.athlete_id = athletes.user_id and ag.group_id <> $1
               order by g.name limit 1)
           where group_id = $1"#,
        id
    )?
    .rows_affected();
    dbq!(execute, tx tx, "delete from groups where id = $1", id)?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete",
        "group",
        Some(id),
        serde_json::json!({"name": name, "detached_athletes": detached}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(
        serde_json::json!({"ok": true, "detached_athletes": detached}),
    ))
}

/// Ustawia skład TEJ grupy dokładnie na podaną listę: dopisani
/// trafiają do grupy, pominięci dotychczasowi członkowie zostają
/// wypisani tylko z niej — inne grupy zawodnika zostają bez zmian.
/// Trener może przypisywać tylko swoich zawodników, superadmin —
/// wszystkich; cudzy zawodnik = błąd walidacji po polsku.
pub(super) async fn set_group_members(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<GroupMembers>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (owner, name) = own_group(&state, &actor, id).await?;
    if body.athlete_ids.len() > 200 {
        return Err(AppError::validation(
            "Grupa może mieć co najwyżej 200 zawodników".into(),
        ));
    }
    let mut wanted: Vec<Uuid> = Vec::new();
    for athlete_id in &body.athlete_ids {
        if !wanted.contains(athlete_id) {
            wanted.push(*athlete_id);
        }
    }
    // Weryfikacja przed zapisem: każdy zawodnik istnieje i należy do
    // trenera grupy (superadmin może przypisać każdego).
    for athlete_id in &wanted {
        let coach: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from athletes where user_id = $1",
            athlete_id
        )?;
        match coach {
            None => {
                return Err(AppError::validation(
                    "Jeden z wybranych zawodników nie istnieje".into(),
                ));
            }
            Some(coach_id) if coach_id != owner && !actor.can_manage_coach(coach_id) => {
                return Err(AppError::validation(
                    "Możesz przypisać do grupy tylko swoich zawodników".into(),
                ));
            }
            _ => {}
        }
    }
    let mut tx = state.pool.begin().await?;
    // Członkowie niewidoczni na liście (ukryci/zablokowani/zarchiwizowani)
    // nie są usuwani przez zapis składu, którego ich nie zawierał —
    // klient ich nie widzi, więc nie mógł ich świadomie wypisać.
    let current: Vec<Uuid> = dbq!(
        fetch_all,
        tx tx,
        (Uuid,),
        r#"select a.user_id from athletes a
           join users u on u.id = a.user_id
           where (a.group_id = $1
              or exists (select 1 from athlete_groups ag
                         where ag.athlete_id = a.user_id and ag.group_id = $1))
             and u.blocked = false and u.archived_at is null
             and (u.hidden = false or a.user_id = $2 or $3::bool)"#,
        id,
        actor.id,
        actor.is_superadmin()
    )?
    .into_iter()
    .map(|(user_id,)| user_id)
    .collect();
    for athlete_id in &current {
        if !wanted.contains(athlete_id) {
            crate::athlete_groups::remove_group_tx(&mut tx, *athlete_id, id).await?;
        }
    }
    for athlete_id in &wanted {
        crate::athlete_groups::add_group_tx(&mut tx, *athlete_id, id).await?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "set_members",
        "group",
        Some(id),
        serde_json::json!({"name": name, "athlete_ids": wanted}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({
        "id": id,
        "name": name,
        "athlete_count": wanted.len(),
        "athlete_ids": wanted,
    })))
}

pub(super) async fn list_athletes(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Vec<crate::access::AthleteRow>>, AppError> {
    require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        crate::access::AthleteRow,
        r#"select a.user_id, a.coach_id, a.group_id, a.weight_category, a.plan_visibility,
                  u.display_name, u.login, u.sex, g.name as group_name,
                  a.birth_date, a.training_days, a.club_id, c.name as club_name, a.slug, u.hidden,
                  u.blocked, u.archived_at is not null as archived
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           left join clubs c on c.id = a.club_id
           where ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id)) and u.blocked = false and u.archived_at is null
             and (u.hidden = false or a.user_id = $2)
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut rows = rows;
    for row in &mut rows {
        if row.slug.is_none() {
            row.slug = crate::access::ensure_athlete_slug(&state, row.user_id).await?;
        }
    }
    crate::access::fill_athlete_groups(&state, &mut rows).await?;
    Ok(Json(rows))
}
