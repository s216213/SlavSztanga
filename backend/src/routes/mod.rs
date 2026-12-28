#[path = "admin/mod.rs"]
pub mod admin;
mod athlete_history;
mod auth;
#[path = "catalog/mod.rs"]
mod catalog;
#[path = "clubs/mod.rs"]
mod clubs;
mod dev;
#[path = "events/mod.rs"]
pub mod events;
mod flags;
#[path = "messages/mod.rs"]
mod messages;
#[path = "plans/mod.rs"]
mod plans;
#[path = "platform/mod.rs"]
mod platform;
#[path = "programs/mod.rs"]
mod programs;
mod record_submissions;
mod report;
pub mod schedule;
#[path = "sessions/mod.rs"]
mod sessions;
#[path = "stage2/mod.rs"]
mod stage2;
#[path = "training/mod.rs"]
mod training;
#[path = "transfer/mod.rs"]
mod transfer;

use crate::config::Config;
use crate::error::AppError;
use crate::state::AppState;
use axum::{
    Json,
    extract::State,
    http::{HeaderValue, Method, Request, header},
    middleware::Next,
    response::{IntoResponse, Response},
    routing::get,
};
use serde::Serialize;
use tower_http::{
    cors::{AllowOrigin, CorsLayer},
    limit::RequestBodyLimitLayer,
    trace::TraceLayer,
};

pub fn router(state: AppState) -> axum::Router {
    let cors = cors_layer(&state.config);
    axum::Router::new()
        .route("/health", get(health))
        .nest("/api/v1", v1())
        .layer(axum::middleware::from_fn(read_only_preview))
        .layer(axum::middleware::from_fn_with_state(
            state.clone(),
            maintenance_mode,
        ))
        .layer(axum::middleware::from_fn_with_state(
            state.clone(),
            log_api_errors,
        ))
        .layer(axum::middleware::from_fn(security_headers))
        .layer(cors)
        .layer(TraceLayer::new_for_http())
        .layer(RequestBodyLimitLayer::new(1_048_576))
        .with_state(state)
}

fn v1() -> axum::Router<AppState> {
    axum::Router::new()
        .merge(auth::router())
        .merge(catalog::router())
        .merge(clubs::router())
        .merge(plans::router())
        .merge(training::router())
        .merge(messages::router())
        .merge(events::router())
        .merge(admin::router())
        .merge(transfer::router())
        .merge(stage2::router())
        .merge(report::router())
        .merge(record_submissions::router())
        .merge(schedule::router())
        .merge(sessions::router())
        .merge(platform::router())
        .merge(programs::router())
        .merge(flags::router())
        .merge(dev::router())
        .merge(athlete_history::router())
}

fn cors_layer(config: &Config) -> CorsLayer {
    let origins = config
        .cors_origins
        .iter()
        .filter_map(|origin| HeaderValue::from_str(origin).ok())
        .collect::<Vec<_>>();
    CorsLayer::new()
        .allow_origin(AllowOrigin::list(origins))
        .allow_methods([
            Method::GET,
            Method::POST,
            Method::PUT,
            Method::PATCH,
            Method::DELETE,
            Method::OPTIONS,
        ])
        .allow_headers([
            header::AUTHORIZATION,
            header::CONTENT_TYPE,
            header::ACCEPT,
            // Podgląd jako zawodnik (x-view-as) z klienta cross-origin
            // (lokalny dev) musi przejść preflight; reszta CORS bez zmian.
            axum::http::HeaderName::from_static("x-view-as"),
        ])
        .allow_credentials(true)
}

async fn read_only_preview(request: Request<axum::body::Body>, next: Next) -> Response {
    let preview = request.headers().get("x-view-as").is_some();
    let write = !matches!(
        *request.method(),
        Method::GET | Method::HEAD | Method::OPTIONS
    );
    if preview && write {
        return AppError::validation("Podgląd jako zawodnik jest tylko do odczytu".into())
            .into_response();
    }
    next.run(request).await
}

/// Tryb konserwacji (flaga maintenance_mode): zwykli użytkownicy dostają
/// 503 z komunikatem superadmina. Zawsze działają: /health, GET /flags,
/// logowanie/odświeżanie/wylogowanie (samo logowanie zwykłego konta
/// odrzuca handler po weryfikacji hasła), API admina (/admin/*),
/// raporty zewnętrzne (/system/*), crash-reporty oraz każde żądanie
/// zalogowanego superadmina.
async fn maintenance_mode(
    axum::extract::State(state): axum::extract::State<AppState>,
    request: Request<axum::body::Body>,
    next: Next,
) -> Response {
    if !crate::flags::flag_bool(&state, "maintenance_mode").await {
        return next.run(request).await;
    }
    let path = request.uri().path();
    let exempt = matches!(
        path,
        "/health"
            | "/api/v1/flags"
            | "/api/v1/auth/login"
            | "/api/v1/auth/refresh"
            | "/api/v1/auth/logout"
            | "/api/v1/crash-reports"
    ) || path.starts_with("/api/v1/admin/")
        || path.starts_with("/api/v1/system/");
    if exempt || *request.method() == Method::OPTIONS {
        return next.run(request).await;
    }
    let superadmin = match request
        .headers()
        .get(header::AUTHORIZATION)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.strip_prefix("Bearer "))
    {
        Some(token) => crate::auth::authenticate(&state, token)
            .await
            .is_ok_and(|actor| actor.is_superadmin()),
        None => false,
    };
    if superadmin {
        return next.run(request).await;
    }
    let message = crate::flags::flag_string(&state, "maintenance_message").await;
    let message = if message.trim().is_empty() {
        "Trwa przerwa techniczna. Spróbuj ponownie za chwilę.".to_string()
    } else {
        message
    };
    AppError::Maintenance(message).into_response()
}

async fn log_api_errors(
    axum::extract::State(state): axum::extract::State<AppState>,
    request: Request<axum::body::Body>,
    next: Next,
) -> Response {
    let method = request.method().clone();
    let path = request
        .uri()
        .path_and_query()
        .map(|value| value.as_str().to_owned())
        .unwrap_or_else(|| request.uri().path().to_owned());
    let response = next.run(request).await;
    if let Some(log) = response.extensions().get::<crate::error::ErrorLog>() {
        let status = log.status.as_u16();
        if log.status.is_server_error() {
            tracing::error!(
                %method,
                %path,
                status,
                message = %log.message,
                cause = log.cause.as_deref().unwrap_or(""),
                "błąd żądania"
            );
            let state = state.clone();
            let (method, path, message, cause) = (
                method.to_string(),
                path.clone(),
                log.message.clone(),
                log.cause.clone().unwrap_or_default(),
            );
            tokio::spawn(async move {
                // Przyczyna (np. komunikat SQL) tylko w logu admina —
                // klient nadal widzi samo „Błąd serwera”.
                let detail = if cause.is_empty() {
                    format!("{method} {path} -> {status}: {message}")
                } else {
                    format!("{method} {path} -> {status}: {message} | {cause}")
                };
                crate::platform::app_log(
                    &state,
                    "error",
                    "api",
                    &detail,
                    serde_json::json!({ "status": status, "cause": cause }),
                )
                .await;
            });
        } else if matches!(status, 422 | 409 | 429) {
            tracing::warn!(%method, %path, status, message = %log.message, "błąd żądania");
        } else {
            tracing::info!(%method, %path, status, message = %log.message, "błąd żądania");
        }
    }
    response
}

async fn security_headers(request: Request<axum::body::Body>, next: Next) -> Response {
    let mut response = next.run(request).await;
    let headers = response.headers_mut();
    headers.insert(
        header::X_CONTENT_TYPE_OPTIONS,
        HeaderValue::from_static("nosniff"),
    );
    headers.insert(header::X_FRAME_OPTIONS, HeaderValue::from_static("DENY"));
    // Dane API (w tym hasła tymczasowe i tokeny) nigdy do cache.
    headers.insert(header::CACHE_CONTROL, HeaderValue::from_static("no-store"));
    headers.insert(
        header::REFERRER_POLICY,
        HeaderValue::from_static("strict-origin-when-cross-origin"),
    );
    response
}

#[derive(Serialize)]
struct Health {
    status: &'static str,
    version: &'static str,
    db: &'static str,
    redis: &'static str,
    /// Czy serwer ma komplet zmiennych FCM (bez ujawniania wartości) —
    /// pozwala odróżnić brak konfiguracji od błędu aplikacji.
    fcm_configured: bool,
    environment: String,
    uptime_seconds: i64,
    /// Kompatybilność API: najniższe obsługiwane versionCode aplikacji.
    /// Starsza aplikacja pokazuje komunikat wymaganej aktualizacji.
    min_client: MinClient,
    latest_client: MinClient,
}

#[derive(Serialize)]
struct MinClient {
    athlete_android_version_code: u32,
    trainer_android_version_code: u32,
}

fn env_code(raw: &str) -> u32 {
    raw.parse().unwrap_or(0)
}

async fn health(State(state): State<AppState>) -> Result<Json<Health>, AppError> {
    dbq!(execute, pool & state.pool, "select 1")?;
    let redis = match &state.redis {
        None => "disabled",
        Some(client) => {
            let mut conn = client.clone();
            let pong: Result<String, _> = redis::cmd("PING").query_async(&mut conn).await;
            if pong.ok().as_deref() == Some("PONG") {
                "ok"
            } else {
                "error"
            }
        }
    };
    Ok(Json(Health {
        status: "ok",
        version: env!("SLAVSZTANGA_VERSION"),
        db: "ok",
        redis,
        fcm_configured: crate::notify::fcm_configured(&state),
        environment: state.config.environment.clone(),
        uptime_seconds: crate::platform::uptime_seconds(),
        min_client: MinClient {
            athlete_android_version_code: env_code(env!("SLAVSZTANGA_MIN_ATHLETE_CODE")),
            trainer_android_version_code: env_code(env!("SLAVSZTANGA_MIN_TRAINER_CODE")),
        },
        latest_client: MinClient {
            athlete_android_version_code: env_code(env!("SLAVSZTANGA_ATHLETE_CODE")),
            trainer_android_version_code: env_code(env!("SLAVSZTANGA_TRAINER_CODE")),
        },
    }))
}
