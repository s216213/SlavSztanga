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
#[serde(deny_unknown_fields)]
struct LoginBody {
    login: String,
    password: String,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct RefreshBody {
    refresh_token: Option<String>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct PasswordBody {
    /// Wymagane tylko przy zwykłej zmianie hasła. Przy wymuszonej zmianie
    /// hasła tymczasowego (must_change_password) nie jest potrzebne —
    /// użytkownik właśnie tym hasłem się zalogował.
    #[serde(default)]
    current_password: Option<String>,
    new_password: String,
    #[serde(default)]
    new_password_confirm: Option<String>,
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
    /// Ustawione w podglądzie jako zawodnik (x-view-as): `user` to wtedy
    /// oglądany zawodnik, a `actor_id` to zalogowany personel.
    preview_as: Option<Uuid>,
    actor_id: Uuid,
    /// Kluby aktora z rolami klubowymi (panel klubu, przełączanie kontekstu).
    clubs: Vec<auth::ClubMembership>,
}

async fn login(
    State(state): State<AppState>,
    ClientIp(ip): ClientIp,
    ValidatedJson(body): ValidatedJson<LoginBody>,
) -> Result<impl IntoResponse, AppError> {
    let login = body.login.trim().to_lowercase();
    state::allow_login(&state, &ip, &login).await?;
    let Some(user) = auth::load_user_by_login(&state, &login).await? else {
        // Brak konta też płaci koszt Argon2 (atrapa), żeby czas odpowiedzi
        // nie zdradzał istnienia loginu.
        auth::verify_password_dummy(body.password.trim());
        return Err(AppError::InvalidCredentials);
    };
    // Weryfikacja hasła zawsze przed sprawdzeniem blokady/archiwum — inaczej
    // zablokowane konto odpowiadałoby szybciej niż złe hasło.
    let password_ok = auth::verify_password(body.password.trim(), &user.password_hash);
    if !password_ok || user.blocked || auth::user_archived(&state, user.id).await? {
        return Err(AppError::InvalidCredentials);
    }
    if user.must_change_password && auth::temp_password_expired(&state, user.id).await? {
        return Err(AppError::InvalidCredentials);
    }
    // Tryb konserwacji: loguje się tylko superadmin (middleware puszcza
    // /auth/login, bo roli nie zna przed weryfikacją hasła).
    if !user.role_set().iter().any(|role| role == "superadmin") {
        maintenance_gate(&state).await?;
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
    // Odświeżanie celowo bez bramki konserwacji: rotacja tokenu przed
    // odrzuceniem niszczyłaby sesję, a sam nowy access token i tak nie
    // przejdzie middleware'u konserwacji na pozostałych endpointach.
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
    // Wklejone hasło potrafi mieć spacje/nowe linie na brzegach (kopiowanie
    // z weba/wiadomości) — przycinamy spójnie przy logowaniu i zmianie,
    // inaczej hasło tymczasowe „nie przechodzi" w aplikacji mobilnej.
    let new_password = body.new_password.trim();
    if let Some(confirm) = &body.new_password_confirm {
        if confirm.trim() != new_password {
            return Err(AppError::validation("Nowe hasła się różnią".into()));
        }
    }
    if !user.must_change_password {
        let current = body.current_password.as_deref().unwrap_or_default().trim();
        if current.is_empty() || !auth::verify_password(current, &user.password_hash) {
            return Err(AppError::validation("Obecne hasło jest niepoprawne".into()));
        }
    }
    let forced = user.must_change_password;
    if forced && auth::temp_password_expired(&state, user.id).await? {
        return Err(AppError::InvalidCredentials);
    }
    crate::accounts::set_password_audited(
        &state,
        user.id,
        new_password,
        false,
        actor.id,
        "change_password",
    )
    .await?;
    let user = auth::load_user_by_id(&state, actor.id).await?;
    let access = auth::issue_access(&state, &user)?;
    let refresh = auth::issue_refresh(&state, user.id, Uuid::new_v4()).await?;
    let _ = forced;
    Ok(session_response(&state, &user, access, refresh))
}

async fn me(
    State(state): State<AppState>,
    headers: HeaderMap,
    Auth(actor): Auth,
) -> Result<Json<MeDto>, AppError> {
    // /me celowo nie używa Ready (musi działać przy wymuszonej zmianie
    // hasła), więc nagłówek podglądu obsługujemy tu ręcznie.
    let preview = match headers
        .get("x-view-as")
        .and_then(|value| value.to_str().ok())
        .map(str::trim)
        .filter(|value| !value.is_empty())
    {
        Some(raw) => {
            if !actor.is_staff() || actor.must_change_password {
                return Err(AppError::Forbidden);
            }
            let athlete_id = Uuid::parse_str(raw)
                .map_err(|_| AppError::validation("Niepoprawny podgląd zawodnika".into()))?;
            crate::access::require_athlete(&state, &actor, athlete_id).await?;
            Some(athlete_id)
        }
        None => None,
    };
    let user = auth::load_user_by_id(&state, preview.unwrap_or(actor.id)).await?;
    let athlete = if user.has_athlete_profile {
        crate::access::load_athlete(&state, user.id).await?
    } else {
        None
    };
    let clubs = if preview.is_some() {
        Vec::new()
    } else {
        actor.clubs.clone()
    };
    Ok(Json(MeDto {
        modes: state::modes_for_roles(&user.role_set()),
        user: UserDto::from(&user),
        athlete,
        preview_as: preview,
        actor_id: actor.id,
        clubs,
    }))
}

async fn maintenance_gate(state: &AppState) -> Result<(), AppError> {
    if crate::flags::flag_bool(state, "maintenance_mode").await {
        let message = crate::flags::flag_string(state, "maintenance_message").await;
        return Err(AppError::Maintenance(if message.trim().is_empty() {
            "Trwa przerwa techniczna. Spróbuj ponownie za chwilę.".into()
        } else {
            message
        }));
    }
    Ok(())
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
