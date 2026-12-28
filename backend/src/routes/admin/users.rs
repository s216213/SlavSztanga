use super::*;

pub(super) fn require_admin(actor: &crate::auth::Actor) -> Result<(), AppError> {
    if actor.is_superadmin() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

pub(super) const SETTING_KEYS: &[&str] = &[
    "platform_name",
    "club_name",
    "club_url",
    "training_start",
    "training_end",
    "reminder_enabled",
    "reminder_hour",
    "reminder_minute",
    "default_plan_visibility",
];

#[derive(Deserialize)]
pub(super) struct UserQuery {
    pub(super) q: Option<String>,
    pub(super) role: Option<String>,
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
    pub(super) limit: Option<i64>,
    pub(super) offset: Option<i64>,
}

#[derive(Deserialize)]
pub(super) struct NewUser {
    pub(super) login: String,
    pub(super) display_name: String,
    pub(super) password: Option<String>,
    pub(super) role: String,
    pub(super) sex: Option<String>,
    pub(super) has_athlete_profile: Option<bool>,
    pub(super) coach_id: Option<Uuid>,
    pub(super) group_id: Option<Uuid>,
    #[serde(default)]
    pub(super) group_ids: Option<Vec<Uuid>>,
    pub(super) weight_category: Option<String>,
    pub(super) plan_visibility: Option<String>,
    pub(super) club_id: Option<Uuid>,
    pub(super) club_role: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct PatchUser {
    pub(super) display_name: Option<String>,
    pub(super) role: Option<String>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) sex: Option<Option<String>>,
    pub(super) blocked: Option<bool>,
    pub(super) has_athlete_profile: Option<bool>,
    pub(super) coach_id: Option<Uuid>,
    /// null czyści grupę główną (przy braku group_ids).
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) group_id: Option<Option<Uuid>>,
    /// Pełna lista grup zawodnika; brak = członkostwa bez zmian.
    #[serde(default)]
    pub(super) group_ids: Option<Vec<Uuid>>,
    /// null czyści kategorię wagową.
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) weight_category: Option<Option<String>>,
    pub(super) plan_visibility: Option<String>,
    /// Ukryte konto (tylko superadmin — cały PATCH jest superadmina).
    pub(super) hidden: Option<bool>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct BlockBody {
    pub(super) blocked: bool,
}

#[derive(Deserialize)]
pub(super) struct SettingsBody {
    pub(super) values: std::collections::HashMap<String, Value>,
}

#[derive(Deserialize)]
pub(super) struct ReminderBody {
    pub(super) enabled: Option<bool>,
    pub(super) hour: Option<i64>,
    pub(super) minute: Option<i64>,
}

#[derive(Deserialize)]
pub(super) struct NewAchievement {
    pub(super) name: String,
    pub(super) description: String,
    pub(super) category: String,
    pub(super) rule: Value,
    pub(super) active: Option<bool>,
}

#[derive(Deserialize)]
pub(super) struct PatchAchievement {
    pub(super) name: Option<String>,
    pub(super) description: Option<String>,
    pub(super) category: Option<String>,
    pub(super) rule: Option<Value>,
    pub(super) active: Option<bool>,
}

pub(super) async fn list_users(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<UserQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let pattern = query
        .q
        .as_deref()
        .map(str::trim)
        .filter(|q| !q.is_empty())
        .map(validate::like_contains);
    let limit = query.limit.unwrap_or(50).clamp(1, 100);
    let offset = query.offset.unwrap_or(0).max(0);
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let role = query.role.filter(|role| !role.is_empty());
    let total: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from users
           where ($1::text is null or login ilike $1 escape '\' or display_name ilike $1 escape '\')
             and (($2::bool and archived_at is null) or ($3::bool and archived_at is not null))
             and ($4::text is null or role = $4)"#,
        pattern,
        filter.show_active,
        filter.show_archived,
        role
    )?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        UserAdminRow,
        r#"select id, login, display_name, role, sex,
                  must_change_password, blocked, has_athlete_profile, archived_at, hidden
           from users
           where ($1::text is null or login ilike $1 escape '\' or display_name ilike $1 escape '\')
             and (($2::bool and archived_at is null) or ($3::bool and archived_at is not null))
             and ($4::text is null or role = $4)
           order by display_name
           limit $5 offset $6"#,
        pattern,
        filter.show_active,
        filter.show_archived,
        role,
        limit,
        offset
    )?;
    Ok(Json(json!({
        "total": total,
        "users": rows.into_iter().map(|row| json!({
            "id": row.id,
            "login": row.login,
            "display_name": row.display_name,
            "role": row.role,
            "sex": row.sex,
            "has_athlete_profile": row.has_athlete_profile,
            "must_change_password": row.must_change_password,
            "blocked": row.blocked,
            "hidden": row.hidden,
            "archived": row.archived_at.is_some(),
        })).collect::<Vec<_>>()
    })))
}

#[derive(sqlx::FromRow)]
pub(super) struct UserAdminRow {
    pub(super) id: Uuid,
    pub(super) login: String,
    pub(super) display_name: String,
    pub(super) role: String,
    pub(super) sex: Option<String>,
    pub(super) must_change_password: bool,
    pub(super) blocked: bool,
    pub(super) has_athlete_profile: bool,
    pub(super) archived_at: Option<chrono::DateTime<chrono::Utc>>,
    pub(super) hidden: bool,
}

pub(super) async fn create_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewUser>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let password = body.password.unwrap_or_else(generate_password);
    let has_athlete = body.has_athlete_profile.unwrap_or(body.role == "athlete");
    if has_athlete && body.role == "athlete" && body.coach_id.is_none() {
        return Err(AppError::validation("Wybierz trenera zawodnika.".into()));
    }
    // Bez wskazanego klubu konto trafia do klubu zakładającego
    // (superadmin jest adminem CKS Slavia po migracji 014).
    let club_id = body.club_id.or_else(|| actor.primary_club_id());
    let athlete = has_athlete.then_some(accounts::AthleteSetup {
        coach_id: body.coach_id,
        group_id: body
            .group_id
            .or_else(|| body.group_ids.as_ref().and_then(|ids| ids.first().copied())),
        group_ids: body.group_ids.clone().unwrap_or_default(),
        weight_category: body.weight_category,
        plan_visibility: body.plan_visibility,
        birth_date: None,
        training_days: None,
        club_id,
    });
    let user = accounts::create_account(
        &state,
        NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: body.role.clone(),
            sex: body.sex,
            must_change_password: true,
            has_athlete_profile: has_athlete,
            club_id,
            club_role: body.club_role.clone(),
        },
        athlete,
        Some((actor.id, json!({"role": body.role}))),
    )
    .await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "temporary_password": password,
    })))
}

pub(super) async fn patch_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchUser>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let user = auth::load_user_by_id(&state, id)
        .await
        .map_err(|_| AppError::NotFound)?;
    // Walidacja wszystkiego przed pierwszą zmianą, potem jedna transakcja:
    // błąd nie zostawia konta w połowie zaktualizowanego.
    let name = match body.display_name {
        Some(value) => Some(validate::trimmed(&value, 2, 80, "Imię i nazwisko")?),
        None => None,
    };
    if let Some(role) = &body.role {
        if !matches!(role.as_str(), "superadmin" | "coach" | "athlete") {
            return Err(AppError::validation("Nieznana rola".into()));
        }
        if user.id == actor.id && role != "superadmin" {
            return Err(AppError::validation(
                "Nie można odebrać sobie roli superadmina".into(),
            ));
        }
    }
    if let Some(Some(sex)) = &body.sex {
        if sex != "male" && sex != "female" {
            return Err(AppError::validation("Płeć: male albo female".into()));
        }
    }
    if body.blocked == Some(true) && id == actor.id {
        return Err(AppError::validation(
            "Nie można zablokować własnego konta".into(),
        ));
    }
    let has_athlete = body.has_athlete_profile.unwrap_or(user.has_athlete_profile);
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
    if let Some(role) = body.role {
        dbq!(
            execute,
            tx tx,
            "update users set role = $2, updated_at = now() where id = $1",
            id,
            role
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
    if let Some(blocked) = body.blocked {
        dbq!(
            execute,
            tx tx,
            r#"update users
               set blocked = $2, session_version = session_version + 1, updated_at = now()
               where id = $1"#,
            id,
            blocked
        )?;
    }
    if let Some(hidden) = body.hidden {
        dbq!(
            execute,
            tx tx,
            "update users set hidden = $2, updated_at = now() where id = $1",
            id,
            hidden
        )?;
    }
    if has_athlete {
        // Brak pól profilu w PATCH = zachowaj bieżące (np. sam przełącznik
        // hidden nie może kasować trenera/grupy ani wywalać się na
        // coach_id = zawodnik).
        let current = crate::access::load_athlete(&state, id).await?;
        let coach_id = body
            .coach_id
            .or_else(|| current.as_ref().map(|row| row.coach_id))
            .unwrap_or(id);
        let primary = match &body.group_ids {
            Some(ids) => body
                .group_id
                .flatten()
                .filter(|group_id| ids.contains(group_id))
                .or_else(|| ids.first().copied()),
            // group_id: brak = zachowaj, null = wyczyść, wartość = ustaw.
            None => match body.group_id {
                Some(group_id) => group_id,
                None => current.as_ref().and_then(|row| row.group_id),
            },
        };
        accounts::ensure_athlete_tx(
            &mut tx,
            id,
            coach_id,
            primary,
            match body.weight_category {
                Some(category) => category,
                None => current.as_ref().and_then(|row| row.weight_category.clone()),
            },
            body.plan_visibility
                .or_else(|| current.as_ref().map(|row| row.plan_visibility.clone())),
            None,
        )
        .await?;
        if let Some(ids) = &body.group_ids {
            crate::athlete_groups::set_groups_tx(&mut tx, id, coach_id, ids, primary).await?;
        }
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "user",
        Some(id),
        json!({"hidden": body.hidden}),
    )
    .await?;
    if body.blocked.is_some() {
        auth::revoke_all_tx(&mut tx, id).await?;
    }
    tx.commit().await?;
    let fresh = auth::load_user_by_id(&state, id).await?;
    Ok(Json(json!({"user": UserDto::from(&fresh)})))
}

pub(super) async fn block_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<BlockBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    apply_block(&state, &actor, id, body.blocked).await?;
    Ok(Json(json!({"ok": true})))
}

pub(super) async fn apply_block(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
    blocked: bool,
) -> Result<(), AppError> {
    if id == actor.id && blocked {
        return Err(AppError::validation(
            "Nie można zablokować własnego konta".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        r#"update users
           set blocked = $2, session_version = session_version + 1, updated_at = now()
           where id = $1"#,
        id,
        blocked
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    auth::revoke_all_tx(&mut tx, id).await?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        if blocked { "block" } else { "unblock" },
        "user",
        Some(id),
        json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(())
}
