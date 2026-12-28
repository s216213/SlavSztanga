use super::*;

pub(super) async fn audit(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AuditQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let limit = query.limit.unwrap_or(100).clamp(1, 500);
    let offset = query.offset.unwrap_or(0).clamp(0, 100_000);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        AuditRow,
        r#"select a.id, a.actor_id, u.login as actor_login, a.action, a.entity, a.entity_id, a.details, a.created_at
           from audit_log a
           left join users u on u.id = a.actor_id
           order by a.created_at desc
           limit $1 offset $2"#,
        limit,
        offset
    )?;
    Ok(Json(json!({"entries": rows})))
}

#[derive(serde::Serialize, sqlx::FromRow)]
pub(super) struct AuditRow {
    pub(super) id: Uuid,
    pub(super) actor_id: Option<Uuid>,
    pub(super) actor_login: Option<String>,
    pub(super) action: String,
    pub(super) entity: String,
    pub(super) entity_id: Option<Uuid>,
    pub(super) details: sqlx::types::Json<Value>,
    pub(super) created_at: chrono::DateTime<chrono::Utc>,
}

pub(super) async fn stats(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let users: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from users where archived_at is null"
    )?;
    let athletes: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from athletes a
           join users u on u.id = a.user_id
           where u.archived_at is null"#
    )?;
    let logs: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from workout_logs"
    )?;
    let exercises: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from exercises where archived_at is null"
    )?;
    let since = rules::warsaw_now().date_naive() - chrono::Duration::days(13);
    let series = dbq!(
        fetch_all,
        pool & state.pool,
        (chrono::NaiveDate, i64, i64),
        r#"select d.session_date,
                  (select count(*) from workout_logs l where l.session_date = d.session_date),
                  (select count(*) from attendance a where a.session_date = d.session_date and a.present)
           from (
             select session_date from workout_logs where session_date >= $1
             union
             select session_date from attendance where session_date >= $1
           ) d
           order by d.session_date"#,
        since
    )?;
    Ok(Json(json!({
        "users": users,
        "athletes": athletes,
        "logs": logs,
        "exercises": exercises,
        "series": series.into_iter().map(|(date, logs, present)| json!({
            "date": date, "logs": logs, "present": present
        })).collect::<Vec<_>>(),
    })))
}

pub(super) async fn admin_settings(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    Ok(Json(load_settings(&state).await?))
}

pub(super) async fn public_settings(
    State(state): State<AppState>,
    Ready(_actor): Ready,
) -> Result<Json<Value>, AppError> {
    Ok(Json(load_settings(&state).await?))
}

pub(super) async fn load_settings(state: &AppState) -> Result<Value, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, sqlx::types::Json<Value>),
        "select key, value from platform_settings order by key"
    )?;
    let mut map = serde_json::Map::new();
    for (key, value) in rows {
        // Markery seeda to stan wewnętrzny, nie ustawienie platformy.
        if key.starts_with("seed:") {
            continue;
        }
        map.insert(key, value.0);
    }
    Ok(Value::Object(map))
}

pub(super) async fn patch_settings(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<SettingsBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    save_settings(&state, &body.values).await?;
    crate::access::audit(
        &state,
        actor.id,
        "update",
        "settings",
        None,
        json!({"keys": body.values.keys().collect::<Vec<_>>()}),
    )
    .await?;
    Ok(Json(load_settings(&state).await?))
}

pub(super) async fn patch_reminders(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ReminderBody>,
) -> Result<Json<Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let mut values = std::collections::HashMap::new();
    if let Some(enabled) = body.enabled {
        values.insert("reminder_enabled".into(), json!(enabled));
    }
    if let Some(hour) = body.hour {
        if !(0..=23).contains(&hour) {
            return Err(AppError::validation("Godzina przypomnienia: 0–23".into()));
        }
        values.insert("reminder_hour".into(), json!(hour));
    }
    if let Some(minute) = body.minute {
        if !(0..=59).contains(&minute) {
            return Err(AppError::validation("Minuta przypomnienia: 0–59".into()));
        }
        values.insert("reminder_minute".into(), json!(minute));
    }
    save_settings(&state, &values).await?;
    crate::access::audit(
        &state,
        actor.id,
        "update",
        "settings",
        None,
        json!({"reminders": true}),
    )
    .await?;
    Ok(Json(load_settings(&state).await?))
}

pub(super) async fn save_settings(
    state: &AppState,
    values: &std::collections::HashMap<String, Value>,
) -> Result<(), AppError> {
    // Najpierw walidacja całości, potem jedna transakcja — błąd nie zapisuje
    // połowy ustawień.
    for (key, value) in values {
        if !SETTING_KEYS.contains(&key.as_str()) {
            return Err(AppError::validation(format!("Nieznane ustawienie {key}")));
        }
        if key == "default_plan_visibility" {
            let Some(raw) = value.as_str() else {
                return Err(AppError::validation(
                    "Widoczność planu musi być tekstem".into(),
                ));
            };
            if rules::PlanVisibility::parse(raw).is_none() {
                return Err(AppError::validation("Nieznana widoczność planu".into()));
            }
        }
        if key == "club_url" {
            if let Some(url) = value.as_str() {
                validate::https_url(url)?;
            }
        }
    }
    let mut tx = state.pool.begin().await?;
    for (key, value) in values {
        dbq!(
            execute,
            tx tx,
            r#"insert into platform_settings (key, value) values ($1, $2)
               on conflict (key) do update set value = excluded.value"#,
            key,
            sqlx::types::Json(value)
        )?;
    }
    tx.commit().await?;
    Ok(())
}
