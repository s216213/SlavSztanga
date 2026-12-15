use crate::access::AthleteRow;
use crate::auth;
use crate::error::AppError;
use crate::extract::{Auth, ClientIp, ValidatedJson};
use crate::state::{self, AppState, UserDto, UserRow};
use axum::{
    Json, Router,
    body::Bytes,
    extract::State,
    http::{HeaderMap, HeaderValue, header},
    response::IntoResponse,
    routing::{get, post},
};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/auth/login", post(login))
        .route("/auth/refresh", post(refresh))
        .route("/auth/logout", post(logout))
        .route("/auth/change-password", post(change_password))
        .route("/me", get(me))
}

#[derive(Deserialize)]
struct LoginBody {
    login: String,
    password: String,
}

#[derive(Deserialize)]
struct RefreshBody {
    refresh_token: Option<String>,
}

#[derive(Deserialize)]
struct PasswordBody {
    current_password: String,
    new_password: String,
}

#[derive(Serialize)]
struct SessionDto {
    access_token: String,
    refresh_token: String,
    expires_in: i64,
    must_change_password: bool,
    user: UserDto,
}

#[derive(Serialize)]
struct MeDto {
    user: UserDto,
    athlete: Option<AthleteRow>,
    modes: Vec<&'static str>,
}

async fn login(
    State(state): State<AppState>,
    ClientIp(ip): ClientIp,
    ValidatedJson(body): ValidatedJson<LoginBody>,
) -> Result<impl IntoResponse, AppError> {
    let login = body.login.trim().to_lowercase();
    state::allow_login(&state, &ip, &login).await?;
    let Some(user) = auth::load_user_by_login(&state, &login).await? else {
        return Err(AppError::InvalidCredentials);
    };
    if user.blocked
        || auth::user_archived(&state, user.id).await?
        || !auth::verify_password(&body.password, &user.password_hash)
    {
        return Err(AppError::InvalidCredentials);
    }
    let access = auth::issue_access(&state, &user)?;
    let refresh = auth::issue_refresh(&state, user.id, Uuid::new_v4()).await?;
    Ok(session_response(&state, &user, access, refresh))
}

async fn refresh(
    State(state): State<AppState>,
    headers: HeaderMap,
    body: Bytes,
) -> Result<impl IntoResponse, AppError> {
    let from_body = token_from_body(&body)?;
    let from_cookie = headers
        .get(header::COOKIE)
        .and_then(|value| value.to_str().ok())
        .and_then(|raw| auth::read_cookie(raw, "refresh_token"))
        .map(str::to_string);
    let token = from_body.or(from_cookie).ok_or(AppError::Unauthorized)?;
    let (user, access, refresh_token) = auth::rotate_refresh(&state, &token).await?;
    Ok(session_response(&state, &user, access, refresh_token))
}

async fn logout(
    State(state): State<AppState>,
    headers: HeaderMap,
    body: Bytes,
) -> Result<impl IntoResponse, AppError> {
    let token = token_from_body(&body)?.or_else(|| {
        headers
            .get(header::COOKIE)
            .and_then(|value| value.to_str().ok())
            .and_then(|raw| auth::read_cookie(raw, "refresh_token"))
            .map(str::to_string)
    });
    if let Some(token) = token {
        auth::revoke_refresh(&state, &token).await?;
    }
    let mut headers = HeaderMap::new();
    headers.insert(
        header::SET_COOKIE,
        HeaderValue::from_str(&auth::clear_refresh_cookie(state.config.cookie_secure))
            .map_err(AppError::internal)?,
    );
    Ok((headers, Json(serde_json::json!({"ok": true}))))
}

async fn change_password(
    State(state): State<AppState>,
    Auth(actor): Auth,
    ValidatedJson(body): ValidatedJson<PasswordBody>,
) -> Result<impl IntoResponse, AppError> {
    let user = auth::load_user_by_id(&state, actor.id).await?;
    if !auth::verify_password(&body.current_password, &user.password_hash) {
        return Err(AppError::validation("Obecne hasło jest niepoprawne".into()));
    }
    crate::accounts::set_password(&state, user.id, &body.new_password, false).await?;
    let user = auth::load_user_by_id(&state, actor.id).await?;
    let access = auth::issue_access(&state, &user)?;
    let refresh = auth::issue_refresh(&state, user.id, Uuid::new_v4()).await?;
    if actor.is_superadmin() {
        crate::access::audit(
            &state,
            actor.id,
            "change_password",
            "user",
            Some(actor.id),
            serde_json::json!({}),
        )
        .await?;
    }
    Ok(session_response(&state, &user, access, refresh))
}

async fn me(State(state): State<AppState>, Auth(actor): Auth) -> Result<Json<MeDto>, AppError> {
    let user = auth::load_user_by_id(&state, actor.id).await?;
    let athlete = if user.has_athlete_profile {
        crate::access::load_athlete(&state, user.id).await?
    } else {
        None
    };
    Ok(Json(MeDto {
        modes: state::modes_for(&user.role, user.has_athlete_profile),
        user: UserDto::from(&user),
        athlete,
    }))
}

fn token_from_body(body: &[u8]) -> Result<Option<String>, AppError> {
    if body.is_empty() {
        return Ok(None);
    }
    let parsed: RefreshBody = serde_json::from_slice(body)
        .map_err(|_| AppError::validation("Niepoprawne ciało żądania".into()))?;
    Ok(parsed.refresh_token.filter(|token| !token.is_empty()))
}

fn session_response(
    state: &AppState,
    user: &UserRow,
    access: String,
    refresh: String,
) -> axum::response::Response {
    let mut headers = HeaderMap::new();
    if let Ok(cookie) = HeaderValue::from_str(&auth::refresh_cookie(
        &refresh,
        state.config.refresh_ttl_secs,
        state.config.cookie_secure,
    )) {
        headers.insert(header::SET_COOKIE, cookie);
    }
    let body = SessionDto {
        access_token: access,
        refresh_token: refresh,
        expires_in: state.config.access_ttl_secs,
        must_change_password: user.must_change_password,
        user: UserDto::from(user),
    };
    (headers, Json(body)).into_response()
}
