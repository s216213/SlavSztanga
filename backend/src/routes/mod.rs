mod admin;
mod auth;
mod catalog;
mod plans;
mod training;

use crate::config::Config;
use crate::error::AppError;
use crate::state::AppState;
use axum::{
    Json,
    extract::State,
    http::{HeaderValue, Method, Request, header},
    middleware::Next,
    response::Response,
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
        .merge(admin::router())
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
    }))
}
