mod admin;
mod auth;
mod catalog;
pub mod events;
mod messages;
mod plans;
mod report;
mod stage2;
mod training;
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
        .layer(axum::middleware::from_fn(log_api_errors))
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
        .merge(plans::router())
        .merge(training::router())
        .merge(messages::router())
        .merge(events::router())
        .merge(admin::router())
        .merge(transfer::router())
        .merge(stage2::router())
        .merge(report::router())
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
        .allow_headers([header::AUTHORIZATION, header::CONTENT_TYPE, header::ACCEPT])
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

async fn log_api_errors(request: Request<axum::body::Body>, next: Next) -> Response {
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
    }))
}
