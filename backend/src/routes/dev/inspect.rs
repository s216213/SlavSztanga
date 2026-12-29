use super::*;

// ---------------------------------------------------------------------------
// Podgląd powiadomień, wyciszeń i ukrytych kont
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
pub(super) struct NotificationsQuery {
    user_id: Option<Uuid>,
    kind: Option<String>,
    audience: Option<String>,
    q: Option<String>,
    from: Option<String>,
    to: Option<String>,
    limit: Option<i64>,
}

fn parse_bound(
    raw: Option<&str>,
    label: &str,
    end_of_day: bool,
) -> Result<Option<chrono::DateTime<chrono::Utc>>, AppError> {
    let Some(raw) = raw.map(str::trim).filter(|value| !value.is_empty()) else {
        return Ok(None);
    };
    if let Ok(parsed) = chrono::DateTime::parse_from_rfc3339(raw) {
        return Ok(Some(parsed.with_timezone(&chrono::Utc)));
    }
    let date = chrono::NaiveDate::parse_from_str(raw, "%Y-%m-%d").map_err(|_| {
        AppError::validation(format!(
            "{label}: podaj datę RRRR-MM-DD albo datę i godzinę ISO"
        ))
    })?;
    let time = if end_of_day {
        chrono::NaiveTime::from_hms_opt(23, 59, 59).expect("23:59:59")
    } else {
        chrono::NaiveTime::from_hms_opt(0, 0, 0).expect("00:00:00")
    };
    Ok(Some(date.and_time(time).and_utc()))
}

/// GET /admin/dev/notifications?user_id=&kind=&audience=athlete|coach
/// &q=&from=&to=&limit= — podgląd skrzynki powiadomień (superadmin).
pub(super) async fn list_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<NotificationsQuery>,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let audience = match query.audience.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(value @ ("athlete" | "coach")) => Some(value),
        Some(_) => {
            return Err(AppError::validation(
                "Skrzynka powiadomień: athlete albo coach".into(),
            ));
        }
    };
    let kind = query
        .kind
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty());
    let text = query
        .q
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty())
        .map(crate::validate::like_contains);
    let from = parse_bound(query.from.as_deref(), "Data od", false)?;
    let to = parse_bound(query.to.as_deref(), "Data do", true)?;
    let limit = query.limit.unwrap_or(100).clamp(1, 500);
    #[derive(sqlx::FromRow)]
    struct Row {
        id: Uuid,
        user_id: Uuid,
        display_name: String,
        login: String,
        kind: String,
        audience: String,
        title: String,
        body: String,
        entity_type: Option<String>,
        entity_id: Option<Uuid>,
        deep_link: Option<String>,
        read_at: Option<chrono::DateTime<chrono::Utc>>,
        created_at: chrono::DateTime<chrono::Utc>,
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        r#"select n.id, n.user_id, u.display_name, u.login, n.kind, n.audience,
                  n.title, n.body, n.entity_type, n.entity_id, n.deep_link,
                  n.read_at, n.created_at
           from notifications n
           join users u on u.id = n.user_id
           where ($1::uuid is null or n.user_id = $1)
             and ($2::text is null or n.kind = $2)
             and ($3::text is null or n.audience = $3)
             and ($4::text is null or (n.title ilike $4 escape '\' or n.body ilike $4 escape '\'))
             and ($5::timestamptz is null or n.created_at >= $5)
             and ($6::timestamptz is null or n.created_at <= $6)
           order by n.created_at desc limit $7"#,
        query.user_id,
        kind,
        audience,
        text,
        from,
        to,
        limit
    )?;
    Ok(Json(json!({
        "notifications": rows.into_iter().map(|row| json!({
            "id": row.id,
            "user_id": row.user_id,
            "display_name": row.display_name,
            "login": row.login,
            "kind": row.kind,
            "audience": row.audience,
            "title": row.title,
            "body": row.body,
            "entity_type": row.entity_type,
            "entity_id": row.entity_id,
            "deep_link": row.deep_link,
            "read_at": row.read_at,
            "created_at": row.created_at,
        })).collect::<Vec<_>>()
    })))
}

/// GET /admin/dev/mutes — wyciszenia trener→zawodnik i ukryte konta.
pub(super) async fn list_mutes(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let mutes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Uuid, String, chrono::DateTime<chrono::Utc>),
        r#"select m.coach_id, coach.display_name, m.athlete_id,
                  athlete.display_name, m.created_at
           from muted_athletes m
           join users coach on coach.id = m.coach_id
           join users athlete on athlete.id = m.athlete_id
           order by coach.display_name, athlete.display_name"#
    )?;
    let hidden = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, String, bool),
        r#"select id, login, display_name, role, blocked from users
           where hidden = true and archived_at is null
           order by display_name"#
    )?;
    Ok(Json(json!({
        "mutes": mutes.into_iter().map(|(coach_id, coach_name, athlete_id, athlete_name, created_at)| json!({
            "coach_id": coach_id,
            "coach_name": coach_name,
            "athlete_id": athlete_id,
            "athlete_name": athlete_name,
            "created_at": created_at,
        })).collect::<Vec<_>>(),
        "hidden_accounts": hidden.into_iter().map(|(id, login, display_name, role, blocked)| json!({
            "id": id,
            "login": login,
            "display_name": display_name,
            "role": role,
            "blocked": blocked,
        })).collect::<Vec<_>>(),
    })))
}

// ---------------------------------------------------------------------------
// Inspekcja konta (bez haseł i wartości tokenów)
// ---------------------------------------------------------------------------

/// GET /admin/dev/accounts/{id} — profil, kluby, sesje (metadane
/// refresh tokenów), urządzenia/push (metadane, bez tokenów),
/// liczniki powiadomień, wyciszenia i ukrycie konta.
pub(super) async fn inspect_account(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    #[derive(sqlx::FromRow)]
    struct UserRow {
        id: Uuid,
        login: String,
        display_name: String,
        role: String,
        roles: String,
        sex: Option<String>,
        has_athlete_profile: bool,
        blocked: bool,
        hidden: bool,
        must_change_password: bool,
        session_version: i32,
        archived_at: Option<chrono::DateTime<chrono::Utc>>,
        created_at: chrono::DateTime<chrono::Utc>,
        updated_at: chrono::DateTime<chrono::Utc>,
    }
    let user = dbq!(
        fetch_optional,
        pool & state.pool,
        UserRow,
        r#"select id, login, display_name, role, roles, sex, has_athlete_profile,
                  blocked, hidden, must_change_password, session_version,
                  archived_at, created_at, updated_at
           from users where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    let athlete = crate::access::load_athlete(&state, id).await?;
    let clubs = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String),
        r#"select cm.club_id, c.name, cm.club_role
           from club_members cm
           join clubs c on c.id = cm.club_id
           where cm.user_id = $1 order by c.name"#,
        id
    )?;
    let sessions = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            chrono::DateTime<chrono::Utc>,
            Option<chrono::DateTime<chrono::Utc>>,
            chrono::DateTime<chrono::Utc>
        ),
        r#"select id, family_id, expires_at, revoked_at, created_at
           from refresh_tokens where user_id = $1
           order by created_at desc limit 50"#,
        id
    )?;
    let devices = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, chrono::DateTime<chrono::Utc>),
        r#"select id, platform, app, created_at from device_tokens
           where user_id = $1 order by created_at desc"#,
        id
    )?;
    let notification_counts = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64, i64),
        r#"select audience, count(*),
                  sum(case when read_at is null then 1 else 0 end)
           from notifications where user_id = $1 group by audience"#,
        id
    )?;
    let muted_by_me = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select m.athlete_id, u.display_name from muted_athletes m
           join users u on u.id = m.athlete_id
           where m.coach_id = $1 order by u.display_name"#,
        id
    )?;
    let muted_by = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String),
        r#"select m.coach_id, u.display_name from muted_athletes m
           join users u on u.id = m.coach_id
           where m.athlete_id = $1 order by u.display_name"#,
        id
    )?;
    let now = chrono::Utc::now();
    Ok(Json(json!({
        "user": {
            "id": user.id,
            "login": user.login,
            "display_name": user.display_name,
            "role": user.role,
            "roles": crate::state::parse_roles(&user.roles, &user.role, user.has_athlete_profile),
            "sex": user.sex,
            "has_athlete_profile": user.has_athlete_profile,
            "blocked": user.blocked,
            "hidden": user.hidden,
            "must_change_password": user.must_change_password,
            "session_version": user.session_version,
            "archived_at": user.archived_at,
            "created_at": user.created_at,
            "updated_at": user.updated_at,
        },
        "athlete": athlete,
        "clubs": clubs.into_iter().map(|(club_id, name, club_role)| json!({
            "club_id": club_id, "name": name, "club_role": club_role,
        })).collect::<Vec<_>>(),
        "sessions": sessions.into_iter().map(|(session_id, family_id, expires_at, revoked_at, created_at)| json!({
            "id": session_id,
            "family_id": family_id,
            "created_at": created_at,
            "expires_at": expires_at,
            "revoked_at": revoked_at,
            "active": revoked_at.is_none() && expires_at > now,
        })).collect::<Vec<_>>(),
        "devices": devices.into_iter().map(|(device_id, platform, app, created_at)| json!({
            "id": device_id,
            "platform": platform,
            "app": app,
            "created_at": created_at,
            "token_present": true,
        })).collect::<Vec<_>>(),
        "notifications": notification_counts.into_iter().map(|(audience, total, unread)| json!({
            "audience": audience, "total": total, "unread": unread,
        })).collect::<Vec<_>>(),
        "muted_athletes": muted_by_me.into_iter().map(|(athlete_id, name)| json!({
            "athlete_id": athlete_id, "display_name": name,
        })).collect::<Vec<_>>(),
        "muted_by_coaches": muted_by.into_iter().map(|(coach_id, name)| json!({
            "coach_id": coach_id, "display_name": name,
        })).collect::<Vec<_>>(),
    })))
}
