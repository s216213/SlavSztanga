use crate::auth::{self, Actor};
use crate::error::AppError;
use crate::state::AppState;
use axum::{
    Json,
    body::Body,
    extract::{FromRequest, FromRequestParts, Request},
    http::{header, request::Parts},
};
use serde::Deserialize as _;
use std::net::SocketAddr;
use uuid::Uuid;

pub struct ValidatedJson<T>(pub T);

/// PATCH: rozróżnia brak pola (None) od jawnego null (Some(None) =
/// wyczyść). Zwykłe Option<Option<T>> gubi tę różnicę w serde.
pub fn double_option<'de, T, D>(deserializer: D) -> Result<Option<Option<T>>, D::Error>
where
    T: serde::Deserialize<'de>,
    D: serde::Deserializer<'de>,
{
    Ok(Some(Option::<T>::deserialize(deserializer)?))
}

impl<S, T> FromRequest<S> for ValidatedJson<T>
where
    Json<T>: FromRequest<S, Rejection = axum::extract::rejection::JsonRejection>,
    S: Send + Sync,
{
    type Rejection = AppError;

    async fn from_request(req: Request<Body>, state: &S) -> Result<Self, Self::Rejection> {
        match Json::<T>::from_request(req, state).await {
            Ok(Json(value)) => Ok(Self(value)),
            Err(err) => {
                let raw = err.to_string().to_lowercase();
                let message = if raw.contains("content-type") || raw.contains("content type") {
                    "Brak nagłówka Content-Type: application/json."
                } else if raw.contains("syntax") || raw.contains("eof") || raw.contains("trailing")
                {
                    "Niepoprawny JSON. Sprawdź format danych."
                } else {
                    "Nieprawidłowe dane. Sprawdź liczby, daty i wymagane pola — tekst w polu liczbowym nie przejdzie."
                };
                Err(AppError::validation(message.into()))
            }
        }
    }
}

pub struct Auth(pub Actor);
pub struct Ready(pub Actor);

pub struct ClientIp(pub String);

impl FromRequestParts<AppState> for ClientIp {
    type Rejection = AppError;

    async fn from_request_parts(
        parts: &mut Parts,
        state: &AppState,
    ) -> Result<Self, Self::Rejection> {
        if state.config.trust_proxy {
            if let Some(ip) = forwarded_ip(parts) {
                return Ok(Self(ip));
            }
        }
        if let Some(info) = parts
            .extensions
            .get::<axum::extract::ConnectInfo<SocketAddr>>()
        {
            return Ok(Self(info.0.ip().to_string()));
        }
        Ok(Self("local".into()))
    }
}

fn forwarded_ip(parts: &Parts) -> Option<String> {
    let raw = parts.headers.get("x-forwarded-for")?.to_str().ok()?;
    // Ostatni wpis dopisał nasz proxy; pierwszy może podrobić klient
    // (omijanie limitera logowania rotacją nagłówka).
    let ip = raw.rsplit(',').next()?.trim();
    ip.parse::<std::net::IpAddr>().ok().map(|_| ip.to_string())
}

impl FromRequestParts<AppState> for Auth {
    type Rejection = AppError;

    async fn from_request_parts(
        parts: &mut Parts,
        state: &AppState,
    ) -> Result<Self, Self::Rejection> {
        let token = bearer(parts).ok_or(AppError::Unauthorized)?;
        let actor = auth::authenticate(state, token).await?;
        Ok(Self(actor))
    }
}

impl FromRequestParts<AppState> for Ready {
    type Rejection = AppError;

    async fn from_request_parts(
        parts: &mut Parts,
        state: &AppState,
    ) -> Result<Self, Self::Rejection> {
        let Auth(mut actor) = Auth::from_request_parts(parts, state).await?;
        if actor.must_change_password {
            return Err(AppError::PasswordChangeRequired);
        }
        if let Some(raw) = parts
            .headers
            .get("x-view-as")
            .and_then(|value| value.to_str().ok())
            .map(str::trim)
            .filter(|value| !value.is_empty())
        {
            if !actor.is_staff() {
                return Err(AppError::Forbidden);
            }
            let athlete_id = Uuid::parse_str(raw)
                .map_err(|_| AppError::validation("Niepoprawny podgląd zawodnika".into()))?;
            crate::access::require_athlete(state, &actor, athlete_id).await?;
            // Podgląd jest tylko do odczytu: mutacje w imieniu
            // oglądanego zawodnika są zabronione na poziomie extractora.
            if !matches!(
                parts.method,
                axum::http::Method::GET | axum::http::Method::HEAD
            ) {
                return Err(AppError::Forbidden);
            }
            actor.preview_as = Some(athlete_id);
        }
        Ok(Self(actor))
    }
}

pub fn bearer(parts: &Parts) -> Option<&str> {
    parts
        .headers
        .get(header::AUTHORIZATION)?
        .to_str()
        .ok()?
        .strip_prefix("Bearer ")
}
