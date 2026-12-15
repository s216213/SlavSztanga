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
    Conflict(String),
    #[error(transparent)]
    Sql(sqlx::Error),
    #[error(transparent)]
    Internal(anyhow::Error),
}

impl AppError {
    pub fn validation(msg: String) -> Self {
        Self::Validation(msg)
    }

    pub fn conflict(msg: String) -> Self {
        Self::Conflict(msg)
    }

    pub fn internal(err: impl Into<anyhow::Error>) -> Self {
        Self::Internal(err.into())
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
            if db.kind() == sqlx::error::ErrorKind::UniqueViolation {
                return Self::Conflict("Taki zapis już istnieje".into());
            }
        }
        tracing::error!(error = %err, "błąd bazy");
        Self::Sql(err)
    }
}

#[derive(Serialize)]
struct ErrorBody<'a> {
    error: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    code: Option<&'a str>,
}

impl IntoResponse for AppError {
    fn into_response(self) -> Response {
        let (status, code, message) = match &self {
            Self::InvalidCredentials => (StatusCode::UNAUTHORIZED, None, self.to_string()),
            Self::Blocked => (StatusCode::FORBIDDEN, Some("blocked"), self.to_string()),
            Self::PasswordChangeRequired => (
                StatusCode::FORBIDDEN,
                Some("password_change_required"),
                self.to_string(),
            ),
            Self::Unauthorized => (StatusCode::UNAUTHORIZED, None, self.to_string()),
            Self::Forbidden => (StatusCode::FORBIDDEN, None, self.to_string()),
            Self::NotFound => (StatusCode::NOT_FOUND, None, self.to_string()),
            Self::Validation(msg) => (StatusCode::UNPROCESSABLE_ENTITY, None, msg.clone()),
            Self::RateLimited => (StatusCode::TOO_MANY_REQUESTS, None, self.to_string()),
            Self::Conflict(msg) => (StatusCode::CONFLICT, None, msg.clone()),
            Self::Sql(_) | Self::Internal(_) => {
                if matches!(self, Self::Internal(_)) {
                    tracing::error!(error = %self, "błąd wewnętrzny");
                }
                (
                    StatusCode::INTERNAL_SERVER_ERROR,
                    None,
                    "Błąd serwera".to_string(),
                )
            }
        };
        (
            status,
            Json(ErrorBody {
                error: message,
                code,
            }),
        )
            .into_response()
    }
}
