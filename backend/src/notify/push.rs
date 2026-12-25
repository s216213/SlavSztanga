use super::*;

pub(super) async fn push_user(
    state: &AppState,
    user_id: Uuid,
    title: &str,
    body: &str,
    kind: &str,
    entity: Option<&EntityRef>,
    app: Option<&str>,
) -> Result<PushStats, AppError> {
    // Push wyłącznie FCM na urządzenia Android odbiorcy
    // (opcjonalnie jednej aplikacji: "athlete" / "trainer").
    // Web dostaje powiadomienie skrzynką i WebSocketem z `deliver`.
    push_user_fcm(state, user_id, title, body, kind, entity, app).await
}

pub(super) async fn push_user_fcm(
    state: &AppState,
    user_id: Uuid,
    title: &str,
    body: &str,
    kind: &str,
    entity: Option<&EntityRef>,
    app: Option<&str>,
) -> Result<PushStats, AppError> {
    let devices: Vec<String> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select token from device_tokens
           where user_id = $1 and platform = 'android'
             and ($2::text is null or app = $2)"#,
        user_id,
        app
    )?;
    let device_count = i64::try_from(devices.len()).unwrap_or(i64::MAX);
    let base = PushStats {
        fcm: false,
        devices: device_count,
        accepted: 0,
        failed: false,
        error: None,
    };
    if !fcm_configured(state) {
        return Ok(PushStats {
            error: Some("FCM_NOT_CONFIGURED".into()),
            ..base
        });
    }
    let token = match fcm_access_token(state).await {
        Ok(Some(token)) => token,
        Ok(None) => {
            return Ok(PushStats {
                error: Some("FCM_NOT_CONFIGURED".into()),
                ..base
            });
        }
        Err(err) => {
            tracing::warn!(error = %err, "push FCM nie został wysłany");
            return Ok(PushStats {
                fcm: true,
                failed: true,
                error: Some("FCM_AUTH".into()),
                ..base
            });
        }
    };
    let project = clean_env_value(state.config.fcm_project_id.as_deref().unwrap_or_default());
    let mut accepted = 0i64;
    let mut failed = false;
    let mut last_error: Option<String> = None;
    for device in devices {
        let url = format!("https://fcm.googleapis.com/v1/projects/{project}/messages:send");
        let payload = fcm_message_payload(&device, title, body, kind, entity);
        let response = match state
            .http
            .post(url)
            .bearer_auth(&token)
            .json(&payload)
            .send()
            .await
        {
            Ok(response) => response,
            Err(err) => {
                tracing::warn!(error = %err, "push FCM nie został wysłany");
                failed = true;
                last_error = Some("FCM_NETWORK".into());
                continue;
            }
        };
        if response.status().is_success() {
            accepted += 1;
            continue;
        }
        failed = true;
        let text = response.text().await.unwrap_or_default();
        last_error = fcm_error_code(&text).or_else(|| Some("FCM_REJECTED".into()));
        if fcm_token_dead(&text) {
            dbq!(
                execute,
                pool & state.pool,
                "delete from device_tokens where token = $1",
                &device
            )?;
        } else {
            tracing::warn!(body = %text, "FCM odrzucił wiadomość");
        }
    }
    Ok(PushStats {
        fcm: true,
        accepted,
        failed,
        error: if accepted > 0 { None } else { last_error },
        ..base
    })
}

pub(super) async fn fcm_access_token(state: &AppState) -> Result<Option<String>, AppError> {
    let (Some(project), Some(email), Some(key)) = (
        state.config.fcm_project_id.as_deref(),
        state.config.fcm_client_email.as_deref(),
        state.config.fcm_private_key.as_deref(),
    ) else {
        return Ok(None);
    };
    let _ = project;
    let now = Utc::now().timestamp();
    {
        let guard = state.fcm_cache.lock().await;
        if let Some((token, exp)) = guard.as_ref() {
            if *exp > now + 60 {
                return Ok(Some(token.clone()));
            }
        }
    }
    let pem = normalize_private_key(key);
    let email = clean_env_value(email);
    let claims = GoogleClaims {
        iss: &email,
        scope: "https://www.googleapis.com/auth/firebase.messaging",
        aud: "https://oauth2.googleapis.com/token",
        iat: now,
        exp: now + 3600,
    };
    let jwt = encode(
        &Header::new(Algorithm::RS256),
        &claims,
        &EncodingKey::from_rsa_pem(pem.as_bytes())
            .map_err(|err| AppError::internal(anyhow::anyhow!("{err}")))?,
    )
    .map_err(AppError::internal)?;
    let response = state
        .http
        .post("https://oauth2.googleapis.com/token")
        .form(&[
            ("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer"),
            ("assertion", jwt.as_str()),
        ])
        .send()
        .await
        .map_err(AppError::internal)?;
    if !response.status().is_success() {
        let text = response.text().await.unwrap_or_default();
        return Err(AppError::internal(anyhow::anyhow!("FCM oauth: {text}")));
    }
    let parsed: GoogleToken = response.json().await.map_err(AppError::internal)?;
    let exp = now + parsed.expires_in;
    *state.fcm_cache.lock().await = Some((parsed.access_token.clone(), exp));
    Ok(Some(parsed.access_token))
}

/// Payload FCM v1 — wydzielony, żeby test bez Firebase złapał regresję deep linków.
pub fn fcm_message_payload(
    device: &str,
    title: &str,
    body: &str,
    kind: &str,
    entity: Option<&crate::notify::EntityRef>,
) -> serde_json::Value {
    json!({
        "message": {
            "token": device,
            "notification": { "title": title, "body": body },
            "data": {
                "kind": kind,
                "title": title,
                "body": body,
                "entity_type": entity.map(|e| e.entity_type).unwrap_or_default(),
                "entity_id": entity.and_then(|e| e.entity_id).map(|id| id.to_string()).unwrap_or_default(),
                "deep_link": entity.map(|e| e.deep_link.clone()).unwrap_or_default(),
            },
            "android": {
                "priority": "HIGH",
                "notification": { "channel_id": "alerts" }
            }
        }
    })
}

/// Wartości z panelu/env bywają wklejane z cudzysłowami i spacjami.
pub(super) fn clean_env_value(raw: &str) -> String {
    raw.trim()
        .trim_matches('"')
        .trim_matches('\'')
        .trim()
        .to_string()
}

/// Klucz konta usługi Firebase bywa w env jako PEM z literalnymi `\n`,
/// w cudzysłowach albo jako sam base64 treści klucza. Normalizujemy do
/// PEM, bo inaczej podpis JWT pada i push kończy się FCM_AUTH.
pub(super) fn normalize_private_key(raw: &str) -> String {
    let cleaned = clean_env_value(raw).replace("\\n", "\n");
    if cleaned.contains("BEGIN") {
        return cleaned;
    }
    let compact: String = cleaned.chars().filter(|c| !c.is_whitespace()).collect();
    let mut pem = String::from("-----BEGIN PRIVATE KEY-----\n");
    let mut rest = compact.as_str();
    while !rest.is_empty() {
        let take = rest.len().min(64);
        pem.push_str(&rest[..take]);
        pem.push('\n');
        rest = &rest[take..];
    }
    pem.push_str("-----END PRIVATE KEY-----\n");
    pem
}

#[derive(Serialize)]
pub(super) struct GoogleClaims<'a> {
    pub(super) iss: &'a str,
    pub(super) scope: &'a str,
    pub(super) aud: &'a str,
    pub(super) iat: i64,
    pub(super) exp: i64,
}

#[derive(Deserialize)]
pub(super) struct GoogleToken {
    pub(super) access_token: String,
    pub(super) expires_in: i64,
}

#[derive(sqlx::FromRow)]
pub(super) struct AchRow {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) description: String,
    pub(super) rule: sqlx::types::Json<Value>,
}

#[derive(sqlx::FromRow)]
pub(super) struct LiftMax {
    pub(super) lift: String,
    pub(super) weight_kg: Option<f64>,
}

#[derive(sqlx::FromRow)]
pub(super) struct MarkRow {
    pub(super) session_date: NaiveDate,
    pub(super) present: bool,
}
