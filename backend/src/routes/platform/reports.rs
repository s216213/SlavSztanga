use super::*;

// ---------------------------------------------------------------------------
// Raporty zewnętrzne (token w nagłówku x-report-token)
// ---------------------------------------------------------------------------

fn check_report_token(headers: &HeaderMap, expected: Option<&str>) -> Result<(), AppError> {
    let Some(expected) = expected.filter(|value| !value.trim().is_empty()) else {
        return Err(AppError::NotFound);
    };
    let provided = headers
        .get("x-report-token")
        .and_then(|value| value.to_str().ok())
        .unwrap_or_default();
    // Porównanie w stałym czasie dla równych długości.
    let ok = provided.len() == expected.len()
        && provided
            .bytes()
            .zip(expected.bytes())
            .fold(0u8, |acc, (a, b)| acc | (a ^ b))
            == 0;
    if ok {
        Ok(())
    } else {
        Err(AppError::Unauthorized)
    }
}

#[derive(Deserialize)]
pub(super) struct BackupReportBody {
    status: String,
    destination: Option<String>,
    object_key: Option<String>,
    size_bytes: Option<i64>,
    detail: Option<String>,
}

pub(super) async fn backup_report(
    State(state): State<AppState>,
    headers: HeaderMap,
    ValidatedJson(body): ValidatedJson<BackupReportBody>,
) -> Result<Json<Value>, AppError> {
    check_report_token(&headers, state.config.backup_report_token.as_deref())?;
    let status = body.status.trim();
    if !matches!(status, "ok" | "error") {
        return Err(AppError::validation(
            "Status backupu: ok albo error.".into(),
        ));
    }
    let destination: String = body
        .destination
        .unwrap_or_default()
        .chars()
        .take(300)
        .collect();
    let object_key: String = body
        .object_key
        .unwrap_or_default()
        .chars()
        .take(500)
        .collect();
    let detail: String = body.detail.unwrap_or_default().chars().take(1000).collect();
    let size_bytes = body.size_bytes.unwrap_or(0).max(0);
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into backup_runs (status, destination, object_key, size_bytes, detail)
           values ($1, $2, $3, $4, $5)"#,
        status,
        destination,
        object_key,
        size_bytes,
        detail
    )?;
    if status == "error" {
        crate::platform::app_log(
            &state,
            "error",
            "backup",
            &format!("Backup nieudany: {detail}"),
            json!({ "destination": destination, "object_key": object_key }),
        )
        .await;
        crate::platform::notify_superadmins(
            &state,
            "system_backup",
            "Backup nieudany",
            &format!("Skrypt backupu zgłosił błąd. {detail}"),
        )
        .await;
    } else {
        crate::platform::app_log(
            &state,
            "info",
            "backup",
            &format!("Backup zapisany: {object_key} ({size_bytes} B)"),
            json!({ "destination": destination }),
        )
        .await;
    }
    Ok(Json(json!({ "recorded": true })))
}

#[derive(Deserialize)]
pub(super) struct UptimeAlertBody {
    status: String,
    detail: Option<String>,
}

/// Zewnętrzny monitoring (inny host / usługa) zgłasza niedostępność albo
/// powrót usługi; alert trafia do superadmina w platformie. Uwaga: gdy
/// backend leży, endpoint też jest niedostępny — dlatego równolegle działa
/// heartbeat, który po powrocie zgłasza długość przerwy.
pub(super) async fn uptime_alert(
    State(state): State<AppState>,
    headers: HeaderMap,
    ValidatedJson(body): ValidatedJson<UptimeAlertBody>,
) -> Result<Json<Value>, AppError> {
    check_report_token(&headers, state.config.monitor_token.as_deref())?;
    let status = body.status.trim();
    if !matches!(status, "down" | "up" | "degraded") {
        return Err(AppError::validation(
            "Status monitoringu: down, up albo degraded.".into(),
        ));
    }
    let detail: String = body.detail.unwrap_or_default().chars().take(500).collect();
    let (level, title) = match status {
        "down" => ("error", "Monitoring: usługa niedostępna"),
        "degraded" => ("warn", "Monitoring: usługa działa gorzej"),
        _ => ("info", "Monitoring: usługa działa"),
    };
    crate::platform::app_log(
        &state,
        level,
        "uptime",
        &format!("{title}. {detail}"),
        json!({ "status": status }),
    )
    .await;
    crate::platform::notify_superadmins(
        &state,
        "system_uptime",
        title,
        if detail.is_empty() {
            "Zewnętrzny monitoring zmienił status usługi."
        } else {
            &detail
        },
    )
    .await;
    Ok(Json(json!({ "recorded": true })))
}
