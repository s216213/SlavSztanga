use axum::{
    Json,
    http::StatusCode,
    response::{IntoResponse, Response},
};
use serde::Serialize;

#[derive(Debug, thiserror::Error)]
pub enum AppError {
    #[error("Nieprawidłowe dane logowania")]
    InvalidCredentials,
    #[error("Konto zablokowane")]
    Blocked,
    #[error("Wymagana zmiana hasła")]
    PasswordChangeRequired,
    #[error("Brak autoryzacji")]
    Unauthorized,
    #[error("Brak uprawnień")]
    Forbidden,
    #[error("Nie znaleziono")]
    NotFound,
    #[error("{0}")]
    Validation(String),
    #[error("Zbyt wiele prób logowania")]
    RateLimited,
    #[error("{0}")]
    TooManyRequests(String),
    #[error("{0}")]
    Conflict(String),
    /// Przypisanie planu zniknęło (trener usunął/zmienił plan), gdy wpis
    /// zawodnika czekał offline. Klient dosyła wpis jako trening wolny.
    #[error("Przypisanie planu już nie istnieje")]
    AssignmentGone,
    /// Tryb konserwacji (flaga maintenance_mode): 503 z komunikatem
    /// superadmina dla zwykłych użytkowników.
    #[error("{0}")]
    Maintenance(String),
    /// Funkcja wyłączona flagą (np. stats, start_history): 403.
    #[error("{0}")]
    FeatureDisabled(String),
    #[error(transparent)]
    Sql(sqlx::Error),
    #[error(transparent)]
    Internal(anyhow::Error),
}

impl AppError {
    pub fn validation(msg: String) -> Self {
        Self::Validation(msg)
    }

    pub fn too_many_requests(msg: String) -> Self {
        Self::TooManyRequests(msg)
    }

    pub fn conflict(msg: String) -> Self {
        Self::Conflict(msg)
    }

    pub fn internal(err: impl Into<anyhow::Error>) -> Self {
        Self::Internal(err.into())
    }

    /// Stabilny kod maszynowy błędu (kolejka offline rozstrzyga po kodzie,
    /// nie po treści komunikatu).
    pub fn code(&self) -> Option<&'static str> {
        match self {
            Self::Blocked => Some("blocked"),
            Self::PasswordChangeRequired => Some("password_change_required"),
            Self::TooManyRequests(_) => Some("rate_limited"),
            Self::AssignmentGone => Some("assignment_gone"),
            Self::Conflict(_) => Some("conflict"),
            Self::NotFound => Some("not_found"),
            Self::Validation(_) => Some("validation"),
            Self::Maintenance(_) => Some("maintenance_mode"),
            Self::FeatureDisabled(_) => Some("feature_disabled"),
            _ => None,
        }
    }

    pub fn public_message(&self) -> String {
        match self {
            Self::Sql(_) | Self::Internal(_) => "Błąd serwera".into(),
            other => other.to_string(),
        }
    }
}

impl From<sqlx::Error> for AppError {
    fn from(err: sqlx::Error) -> Self {
        if let sqlx::Error::Database(db) = &err {
            match db.kind() {
                sqlx::error::ErrorKind::UniqueViolation => {
                    let constraint = db.constraint().unwrap_or("");
                    if constraint.contains("login") {
                        return Self::Conflict("Login jest już zajęty".into());
                    }
                    return Self::Conflict("Taki zapis już istnieje".into());
                }
                sqlx::error::ErrorKind::CheckViolation => {
                    return Self::Validation(
                        "Wartość jest poza dozwolonym zakresem. Sprawdź liczbę i popraw pole."
                            .into(),
                    );
                }
                sqlx::error::ErrorKind::ForeignKeyViolation => {
                    return Self::Conflict(
                        "Powiązany zapis nie istnieje albo jest używany przez inne dane".into(),
                    );
                }
                sqlx::error::ErrorKind::NotNullViolation => {
                    return Self::Validation("Brakuje wymaganej wartości".into());
                }
                _ => {}
            }
        }
        Self::Sql(err)
    }
}

/// Opis błędu do logu żądania. Nie trafia do klienta.
#[derive(Clone)]
pub struct ErrorLog {
    pub status: StatusCode,
    pub message: String,
    pub cause: Option<String>,
}

#[derive(Serialize)]
struct ErrorBody<'a> {
    error: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    code: Option<&'a str>,
}

impl IntoResponse for AppError {
    fn into_response(self) -> Response {
        let (status, code, message, cause) = match &self {
            Self::InvalidCredentials => (StatusCode::UNAUTHORIZED, None, self.to_string(), None),
            Self::Blocked => (
                StatusCode::FORBIDDEN,
                Some("blocked"),
                self.to_string(),
                None,
            ),
            Self::PasswordChangeRequired => (
                StatusCode::FORBIDDEN,
                Some("password_change_required"),
                self.to_string(),
                None,
            ),
            Self::Unauthorized => (StatusCode::UNAUTHORIZED, None, self.to_string(), None),
            Self::Forbidden => (StatusCode::FORBIDDEN, None, self.to_string(), None),
            Self::NotFound => (StatusCode::NOT_FOUND, None, self.to_string(), None),
            Self::Validation(msg) => (
                StatusCode::UNPROCESSABLE_ENTITY,
                Some("validation"),
                msg.clone(),
                None,
            ),
            Self::RateLimited => (
                StatusCode::TOO_MANY_REQUESTS,
                Some("rate_limited"),
                self.to_string(),
                None,
            ),
            Self::TooManyRequests(msg) => (
                StatusCode::TOO_MANY_REQUESTS,
                Some("rate_limited"),
                msg.clone(),
                None,
            ),
            Self::Conflict(msg) => (StatusCode::CONFLICT, Some("conflict"), msg.clone(), None),
            Self::AssignmentGone => (
                StatusCode::CONFLICT,
                Some("assignment_gone"),
                self.to_string(),
                None,
            ),
            Self::Maintenance(msg) => (
                StatusCode::SERVICE_UNAVAILABLE,
                Some("maintenance_mode"),
                msg.clone(),
                None,
            ),
            Self::FeatureDisabled(msg) => (
                StatusCode::FORBIDDEN,
                Some("feature_disabled"),
                msg.clone(),
                None,
            ),
            Self::Sql(err) => (
                StatusCode::INTERNAL_SERVER_ERROR,
                None,
                "Błąd serwera".to_string(),
                Some(err.to_string()),
            ),
            Self::Internal(err) => (
                StatusCode::INTERNAL_SERVER_ERROR,
                None,
                "Błąd serwera".to_string(),
                Some(err.to_string()),
            ),
        };
        let mut response = (
            status,
            Json(ErrorBody {
                error: message.clone(),
                code,
            }),
        )
            .into_response();
        response.extensions_mut().insert(ErrorLog {
            status,
            message,
            cause,
        });
        response
    }
}
