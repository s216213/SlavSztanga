use super::*;

pub(super) async fn list_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AudienceQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let audience = query.resolve()?;
    let limit = page_limit(query.limit, 100, 100);
    let rows = if let Some(cursor) = query.cursor {
        dbq!(
            fetch_all,
            pool & state.pool,
            NoteRow,
            r#"select id, kind, audience, title, body, entity_type, entity_id, deep_link, read_at, created_at
               from notifications
               where user_id = $1 and deleted_at is null
                 and ($2::text is null or audience = $2)
                 and (created_at, id) < (select created_at, id from notifications where id = $3)
               order by created_at desc, id desc
               limit $4"#,
            actor.effective_id(),
            audience,
            cursor,
            limit
        )?
    } else {
        dbq!(
            fetch_all,
            pool & state.pool,
            NoteRow,
            r#"select id, kind, audience, title, body, entity_type, entity_id, deep_link, read_at, created_at
               from notifications
               where user_id = $1 and deleted_at is null
                 and ($2::text is null or audience = $2)
               order by created_at desc, id desc
               limit $3"#,
            actor.effective_id(),
            audience,
            limit
        )?
    };
    let next_cursor = if i64::try_from(rows.len()).unwrap_or(0) == limit {
        rows.last().map(|row| row.id)
    } else {
        None
    };
    // Nieprzeczytane per rola zawsze dla obu skrzynek (badge aplikacji
    // zawodnika i trenera), niezależnie od filtra listy.
    let unread_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, i64),
        r#"select audience, count(*) from notifications
           where user_id = $1 and deleted_at is null and read_at is null
           group by audience"#,
        actor.effective_id()
    )?;
    let mut unread_athlete = 0_i64;
    let mut unread_coach = 0_i64;
    for (row_audience, count) in unread_rows {
        match row_audience.as_str() {
            "athlete" => unread_athlete = count,
            _ => unread_coach += count,
        }
    }
    Ok(Json(json!({
        "notifications": rows,
        "next_cursor": next_cursor,
        "unread": {
            "athlete": unread_athlete,
            "coach": unread_coach,
            "total": unread_athlete + unread_coach,
        },
    })))
}

#[derive(Serialize, sqlx::FromRow)]
pub(super) struct NoteRow {
    pub(super) id: Uuid,
    pub(super) kind: String,
    pub(super) audience: String,
    pub(super) title: String,
    pub(super) body: String,
    pub(super) entity_type: Option<String>,
    pub(super) entity_id: Option<Uuid>,
    pub(super) deep_link: Option<String>,
    pub(super) read_at: Option<chrono::DateTime<chrono::Utc>>,
    pub(super) created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Deserialize)]
pub(super) struct ReadBody {
    pub(super) ids: Option<Vec<Uuid>>,
    pub(super) audience: Option<String>,
    pub(super) role: Option<String>,
    pub(super) app: Option<String>,
}

pub(super) async fn read_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ReadBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let audience = resolve_audience([
        body.audience.as_deref(),
        body.role.as_deref(),
        body.app.as_deref(),
    ])?;
    if let Some(ids) = body.ids {
        for id in ids {
            dbq!(
                execute,
                pool & state.pool,
                r#"update notifications set read_at = now()
                   where user_id = $1 and id = $2 and read_at is null"#,
                actor.effective_id(),
                id
            )?;
        }
    } else {
        // Mark-all opcjonalnie tylko jednej skrzynki roli.
        dbq!(
            execute,
            pool & state.pool,
            r#"update notifications set read_at = now()
               where user_id = $1 and read_at is null
                 and ($2::text is null or audience = $2)"#,
            actor.effective_id(),
            audience
        )?;
    }
    Ok(Json(json!({"ok": true})))
}

/// Miękkie usunięcie własnego powiadomienia (Cofnij = restore).
/// Personalnie: cudzych powiadomień nie da się usunąć, a w podglądzie
/// (impersonacja) skrzynka jest tylko do odczytu.
pub(super) async fn delete_notification(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let result = dbq!(
        execute,
        pool & state.pool,
        "update notifications set deleted_at = now() where user_id = $1 and id = $2 and deleted_at is null",
        actor.id,
        id
    )?;
    if result.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(
        &state,
        actor.id,
        "delete_notification",
        "notification",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({ "ok": true })))
}

pub(super) async fn restore_notification(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let result = dbq!(
        execute,
        pool & state.pool,
        "update notifications set deleted_at = null where user_id = $1 and id = $2 and deleted_at is not null",
        actor.id,
        id
    )?;
    if result.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit(
        &state,
        actor.id,
        "restore_notification",
        "notification",
        Some(id),
        json!({}),
    )
    .await?;
    Ok(Json(json!({ "ok": true })))
}

#[derive(Deserialize)]
pub(super) struct AudienceBody {
    pub(super) audience: Option<String>,
    pub(super) role: Option<String>,
    pub(super) app: Option<String>,
}

pub(super) async fn delete_read_notifications(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<AudienceQuery>,
    body: Bytes,
) -> Result<Json<serde_json::Value>, AppError> {
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    // Audience opcjonalnie w query albo w body (starzy klienci wołają
    // bez body); sprzeczne wartości to błąd walidacji.
    let mut values = vec![
        query.audience.as_deref().map(str::to_string),
        query.role.as_deref().map(str::to_string),
        query.app.as_deref().map(str::to_string),
    ];
    if !body.is_empty() {
        let parsed: AudienceBody = serde_json::from_slice(&body)
            .map_err(|_| AppError::validation("Niepoprawny JSON".into()))?;
        values.extend([parsed.audience, parsed.role, parsed.app]);
    }
    let audience = resolve_audience(values.iter().map(|value| value.as_deref()))?;
    let result = dbq!(
        execute,
        pool & state.pool,
        r#"update notifications set deleted_at = now()
           where user_id = $1 and read_at is not null and deleted_at is null
             and ($2::text is null or audience = $2)"#,
        actor.id,
        audience
    )?;
    let deleted = result.rows_affected();
    crate::access::audit(
        &state,
        actor.id,
        "delete_read_notifications",
        "notification",
        None,
        json!({ "count": deleted }),
    )
    .await?;
    Ok(Json(json!({ "ok": true, "deleted": deleted })))
}

#[derive(Deserialize)]
pub(super) struct DeviceBody {
    pub(super) token: String,
    pub(super) platform: Option<String>,
    pub(super) app: Option<String>,
}

pub(super) async fn register_device(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<DeviceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let token = body.token.trim();
    if token.len() < 8 || token.len() > 4096 {
        return Err(AppError::validation("Niepoprawny token urządzenia".into()));
    }
    let platform = body
        .platform
        .map(|value| value.trim().to_lowercase())
        .filter(|value| !value.is_empty())
        .unwrap_or_else(|| "android".into());
    let app = body
        .app
        .map(|value| value.trim().to_lowercase())
        .filter(|value| !value.is_empty())
        .unwrap_or_else(|| "athlete".into());
    if app != "athlete" && app != "trainer" {
        return Err(AppError::validation("Nieznany rodzaj aplikacji".into()));
    }
    // Token jest unikalny: ponowna rejestracja na tym samym urządzeniu
    // przepina go na aktualnie zalogowane konto i aplikację, więc stare
    // konto przestaje dostawać pushy na to urządzenie.
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into device_tokens (user_id, token, platform, app) values ($1, $2, $3, $4)
           on conflict (token) do update set user_id = excluded.user_id,
             platform = excluded.platform, app = excluded.app"#,
        actor.id,
        token,
        platform,
        app
    )?;
    Ok(Json(json!({"ok": true, "app": app})))
}

/// Wylogowanie wyrejestrowuje token tego konta w tej aplikacji; cudzy
/// token (innego konta) nie da się usunąć.
pub(super) async fn unregister_device(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<DeviceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    let deleted = dbq!(
        execute,
        pool & state.pool,
        "delete from device_tokens where user_id = $1 and token = $2",
        actor.id,
        body.token.trim()
    )?;
    Ok(Json(
        json!({"ok": true, "removed": deleted.rows_affected()}),
    ))
}

#[derive(Deserialize)]
pub(super) struct WsQuery {
    pub(super) ticket: Option<String>,
}

/// Krótkotrwały, jednorazowy ticket do WebSocketu: web pobiera go
/// uwierzytelnionym POST-em i dokleja do URL zamiast access tokenu,
/// który mógłby trafić do logów proxy. Ticket żyje 30 s i działa raz.
pub(super) async fn ws_ticket(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let ticket = format!("{}{}", Uuid::new_v4().simple(), Uuid::new_v4().simple());
    let expires = std::time::Instant::now() + std::time::Duration::from_secs(30);
    // Sprzątanie wygasłych ticketów przy okazji wydawania nowego.
    state
        .ws_tickets
        .retain(|_, (_, exp)| *exp > std::time::Instant::now());
    state
        .ws_tickets
        .insert(auth::token_hash(&ticket), (actor.id, expires));
    Ok(Json(json!({ "ticket": ticket, "expires_in": 30 })))
}

pub(super) async fn ws_upgrade(
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(query): Query<WsQuery>,
    upgrade: WebSocketUpgrade,
) -> Result<impl IntoResponse, AppError> {
    // Nagłówek Authorization (klienci natywni) albo jednorazowy ticket
    // w query (web). Access token w URL nie jest już przyjmowany.
    let header_token = headers
        .get(axum::http::header::AUTHORIZATION)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.strip_prefix("Bearer "))
        .map(str::to_string);
    let user_id = if let Some(token) = header_token {
        let actor = auth::authenticate(&state, &token).await?;
        if actor.must_change_password {
            return Err(AppError::PasswordChangeRequired);
        }
        actor.id
    } else if let Some(ticket) = query.ticket {
        let Some((_, (user_id, expires))) = state.ws_tickets.remove(&auth::token_hash(&ticket))
        else {
            return Err(AppError::Unauthorized);
        };
        if expires <= std::time::Instant::now() {
            return Err(AppError::Unauthorized);
        }
        user_id
    } else {
        return Err(AppError::Unauthorized);
    };
    Ok(upgrade.on_upgrade(move |socket| pump(socket, state, user_id)))
}

pub(super) async fn pump(mut socket: WebSocket, state: AppState, user_id: Uuid) {
    let mut rx = state.ws.subscribe();
    loop {
        tokio::select! {
            incoming = rx.recv() => {
                match incoming {
                    Ok(event) if event.user_id == user_id => {
                        if socket.send(Message::Text(event.payload.into())).await.is_err() {
                            break;
                        }
                    }
                    Ok(_) => {}
                    Err(tokio::sync::broadcast::error::RecvError::Lagged(_)) => {}
                    Err(tokio::sync::broadcast::error::RecvError::Closed) => break,
                }
            }
            incoming = socket.recv() => {
                match incoming {
                    Some(Ok(Message::Ping(payload))) => {
                        if socket.send(Message::Pong(payload)).await.is_err() { break; }
                    }
                    Some(Ok(Message::Close(_))) | None => break,
                    _ => {}
                }
            }
        }
    }
}
