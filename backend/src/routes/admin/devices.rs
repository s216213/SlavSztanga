use super::*;

#[derive(sqlx::FromRow)]
pub(super) struct DeviceTarget {
    pub(super) id: Uuid,
    pub(super) login: String,
    pub(super) display_name: String,
    pub(super) devices: i64,
    pub(super) athlete_devices: i64,
    pub(super) trainer_devices: i64,
}

pub(super) async fn list_devices(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        DeviceTarget,
        r#"select u.id, u.login, u.display_name, count(d.token) as devices,
                  sum(case when d.app = 'athlete' then 1 else 0 end) as athlete_devices,
                  sum(case when d.app = 'trainer' then 1 else 0 end) as trainer_devices
           from users u
           join device_tokens d on d.user_id = u.id and d.platform = 'android'
           where u.archived_at is null and u.blocked = false
           group by u.id, u.login, u.display_name
           order by u.display_name"#,
    )?;
    Ok(Json(json!({
        "fcm_configured": crate::notify::fcm_configured(&state),
        "targets": rows.into_iter().map(|row| json!({
            "id": row.id,
            "login": row.login,
            "display_name": row.display_name,
            "devices": row.devices,
            "athlete_devices": row.athlete_devices,
            "trainer_devices": row.trainer_devices,
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
pub(super) struct TestPushBody {
    pub(super) user_id: Uuid,
    pub(super) title: Option<String>,
    pub(super) body: Option<String>,
    /// Aplikacja docelowa: athlete | trainer (brak = wszystkie tokeny).
    pub(super) app: Option<String>,
    /// Rola/skrzynka docelowa: athlete | coach. Odpowiednik `app`
    /// (coach = aplikacja trenera); gdy podano oba, muszą się zgadzać.
    pub(super) role: Option<String>,
}

#[derive(sqlx::FromRow)]
pub(super) struct UserGate {
    pub(super) blocked: bool,
    pub(super) archived_at: Option<chrono::DateTime<chrono::Utc>>,
}

pub(super) async fn test_notification(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<TestPushBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let gate = dbq!(
        fetch_optional,
        pool & state.pool,
        UserGate,
        "select blocked, archived_at from users where id = $1",
        body.user_id
    )?;
    let Some(gate) = gate else {
        return Err(AppError::NotFound);
    };
    if gate.blocked {
        return Err(AppError::validation(
            "Konto jest zablokowane i nie dostanie powiadomienia.".into(),
        ));
    }
    if gate.archived_at.is_some() {
        return Err(AppError::validation(
            "Konto jest w archiwum i nie dostanie powiadomienia.".into(),
        ));
    }
    let app = body
        .app
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty());
    if let Some(app) = app {
        if app != "athlete" && app != "trainer" {
            return Err(AppError::validation("Nieznany rodzaj aplikacji".into()));
        }
    }
    let role_app = match body.role.as_deref().map(str::trim) {
        None | Some("") => None,
        Some("athlete") => Some("athlete"),
        Some("coach") => Some("trainer"),
        Some(_) => {
            return Err(AppError::validation(
                "Rola powiadomienia testowego: athlete albo coach".into(),
            ));
        }
    };
    if let (Some(app), Some(role_app)) = (app, role_app)
        && app != role_app
    {
        return Err(AppError::validation(
            "Aplikacja i rola powiadomienia testowego się nie zgadzają".into(),
        ));
    }
    let app = app.or(role_app);
    if !crate::notify::fcm_configured(&state) {
        return Err(AppError::validation(
            "Powiadomienia push Android nie są włączone na serwerze.".into(),
        ));
    }
    let android_devices: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from device_tokens
           where user_id = $1 and platform = 'android'
             and ($2::text is null or app = $2)"#,
        body.user_id,
        app
    )?;
    if android_devices == 0 {
        return Err(AppError::validation(match app {
            Some("trainer") => "To konto nie ma zarejestrowanej aplikacji trenera. Otwórz ją na telefonie i zaloguj się.".into(),
            Some(_) => "To konto nie ma zarejestrowanej aplikacji zawodnika. Otwórz ją na telefonie i zaloguj się.".into(),
            None => "To konto nie ma zarejestrowanej aplikacji Android.".into(),
        }));
    }
    let title = optional_text(body.title.as_deref(), 1, 80, "Tytuł")?
        .unwrap_or_else(|| "Test powiadomienia".into());
    let message = optional_text(body.body.as_deref(), 1, 500, "Treść")?
        .unwrap_or_else(|| "Wiadomość testowa ze SlavSztanga.".into());
    let (id, stats) =
        crate::notify::deliver_app(&state, body.user_id, "test", &title, &message, None, app)
            .await?;
    crate::access::audit(
        &state,
        actor.id,
        "test_push",
        "user",
        Some(body.user_id),
        json!({
            "title": title,
            "app": app,
            "devices": stats.devices,
            "accepted": stats.accepted,
        }),
    )
    .await?;
    Ok(Json(json!({
        "id": id,
        "user_id": body.user_id,
        "app": app,
        "audience": match app {
            Some("athlete") => Some("athlete"),
            Some(_) => Some("coach"),
            None => None,
        },
        "fcm": stats.fcm,
        "devices": stats.devices,
        "accepted": stats.accepted,
        "failed": stats.failed,
        "error": stats.error,
    })))
}

pub(super) fn optional_text(
    value: Option<&str>,
    min: usize,
    max: usize,
    label: &str,
) -> Result<Option<String>, AppError> {
    let Some(raw) = value.map(str::trim).filter(|text| !text.is_empty()) else {
        return Ok(None);
    };
    Ok(Some(validate::trimmed(raw, min, max, label)?))
}
