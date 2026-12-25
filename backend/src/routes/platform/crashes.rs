use super::*;

// ---------------------------------------------------------------------------
// Crash reporting
// ---------------------------------------------------------------------------

#[derive(Deserialize)]
pub(super) struct CrashBody {
    app: String,
    app_version: Option<String>,
    version_code: Option<i64>,
    platform: Option<String>,
    message: String,
    stack: Option<String>,
}

/// Raport błędu z aplikacji (Android/web). Bez logowania — crash potrafi
/// wystąpić przed zalogowaniem; chronią go limity rozmiaru i częstości
/// oraz deduplikacja po odcisku (aplikacja + komunikat + początek stacka).
pub(super) async fn create_crash_report(
    State(state): State<AppState>,
    ClientIp(ip): ClientIp,
    ValidatedJson(body): ValidatedJson<CrashBody>,
) -> Result<Json<Value>, AppError> {
    if !state
        .limiter
        .allow(&format!("crash:{ip}"), 30, Duration::from_secs(3600))
    {
        return Err(AppError::too_many_requests(
            "Za dużo raportów błędów z tego adresu.".into(),
        ));
    }
    let app = body.app.trim();
    if !matches!(app, "athlete" | "trainer" | "web") {
        return Err(AppError::validation("Nieznana aplikacja.".into()));
    }
    let message: String = body.message.trim().chars().take(500).collect();
    if message.is_empty() {
        return Err(AppError::validation("Pusty komunikat błędu.".into()));
    }
    let stack: String = body
        .stack
        .unwrap_or_default()
        .chars()
        .take(20_000)
        .collect();
    let app_version: String = body
        .app_version
        .unwrap_or_default()
        .chars()
        .take(40)
        .collect();
    let platform: String = body
        .platform
        .unwrap_or_default()
        .chars()
        .take(120)
        .collect();
    let version_code = body.version_code.unwrap_or(0).clamp(0, 1_000_000);
    let fingerprint = {
        let mut hasher = Sha256::new();
        hasher.update(app.as_bytes());
        hasher.update(message.as_bytes());
        hasher.update(stack.chars().take(1000).collect::<String>().as_bytes());
        hex::encode(hasher.finalize())
    };
    let id: Uuid = dbq!(
        scalar_one,
        pool & state.pool,
        r#"insert into crash_reports
               (app, app_version, version_code, platform, message, stack, fingerprint)
           values ($1, $2, $3, $4, $5, $6, $7)
           on conflict (app, fingerprint) do update set
               occurrences = crash_reports.occurrences + 1,
               app_version = excluded.app_version,
               version_code = excluded.version_code,
               platform = excluded.platform,
               stack = excluded.stack,
               resolved = false,
               last_seen_at = now()
           returning id"#,
        app,
        app_version,
        version_code,
        platform,
        message,
        stack,
        fingerprint
    )?;
    crate::platform::app_log(
        &state,
        "error",
        "crash",
        &format!("Crash {app} {app_version}: {message}"),
        json!({ "crash_id": id, "app": app, "version_code": version_code }),
    )
    .await;
    Ok(Json(json!({ "id": id, "recorded": true })))
}

#[derive(Deserialize)]
pub(super) struct CrashQuery {
    limit: Option<i64>,
    resolved: Option<bool>,
    app: Option<String>,
    q: Option<String>,
    from: Option<String>,
    to: Option<String>,
}

pub(super) async fn list_crashes(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<CrashQuery>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    #[derive(sqlx::FromRow)]
    struct Row {
        id: Uuid,
        app: String,
        app_version: String,
        version_code: i32,
        platform: String,
        message: String,
        stack: String,
        occurrences: i32,
        resolved: bool,
        first_seen_at: chrono::DateTime<chrono::Utc>,
        last_seen_at: chrono::DateTime<chrono::Utc>,
    }
    let app = match query.app.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(value @ ("athlete" | "trainer" | "web")) => Some(value),
        Some(_) => {
            return Err(AppError::validation(
                "Aplikacja: athlete, trainer albo web".into(),
            ));
        }
    };
    let text = query
        .q
        .as_deref()
        .map(str::trim)
        .filter(|value| !value.is_empty())
        .map(crate::validate::like_contains);
    let from = parse_date_bound(query.from.as_deref(), "Data od", false)?;
    let to = parse_date_bound(query.to.as_deref(), "Data do", true)?;
    let limit = query.limit.unwrap_or(100).clamp(1, 500);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        r#"select id, app, app_version, version_code, platform, message, stack,
                  occurrences, resolved, first_seen_at, last_seen_at
           from crash_reports
           where ($1::bool is null or resolved = $1)
             and ($2::text is null or app = $2)
             and ($3::text is null or message ilike $3 escape '\')
             and ($4::timestamptz is null or last_seen_at >= $4)
             and ($5::timestamptz is null or last_seen_at <= $5)
           order by last_seen_at desc limit $6"#,
        query.resolved,
        app,
        text,
        from,
        to,
        limit
    )?;
    Ok(Json(json!({
        "crashes": rows.into_iter().map(|row| json!({
            "id": row.id,
            "app": row.app,
            "app_version": row.app_version,
            "version_code": row.version_code,
            "platform": row.platform,
            "message": row.message,
            "stack": row.stack,
            "occurrences": row.occurrences,
            "resolved": row.resolved,
            "first_seen_at": row.first_seen_at,
            "last_seen_at": row.last_seen_at,
        })).collect::<Vec<_>>()
    })))
}

#[derive(Deserialize)]
pub(super) struct PatchCrashBody {
    resolved: bool,
}

pub(super) async fn patch_crash(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchCrashBody>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let updated = dbq!(
        execute,
        pool & state.pool,
        "update crash_reports set resolved = $1 where id = $2",
        body.resolved,
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    Ok(Json(json!({ "id": id, "resolved": body.resolved })))
}
