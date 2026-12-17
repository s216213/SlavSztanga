//! Etap A: miejsce treningu i typ sesji — wspólna walidacja i etykiety PL.
//! Używane przez przypisania planów, szablony tygodnia, własne treningi
//! zawodnika, wpisy dziennika, obecność i statystyki wg miejsca.

use crate::error::AppError;
use serde::Deserialize;

pub const LOCATION_TYPES: [&str; 4] = ["club", "public_gym", "home", "other"];
pub const SESSION_TYPES: [&str; 4] = ["club", "additional", "own", "recovery"];

pub fn location_label(location_type: &str) -> &'static str {
    match location_type {
        "public_gym" => "Siłownia publiczna",
        "home" => "Dom",
        "other" => "Inne miejsce",
        _ => "Klub",
    }
}

pub fn session_type_label(session_type: &str) -> &'static str {
    match session_type {
        "additional" => "Sesja dodatkowa",
        "own" => "Trening własny",
        "recovery" => "Regeneracja",
        _ => "Sesja klubowa",
    }
}

/// Pola miejsca/typu/godziny sesji przyjmowane przez API (wszystkie opcjonalne,
/// brak = klub / sesja klubowa / bez godziny — wsteczna zgodność klientów).
#[derive(Debug, Clone, Default, Deserialize)]
pub struct SessionFields {
    #[serde(default)]
    pub location_type: Option<String>,
    #[serde(default)]
    pub location_name: Option<String>,
    #[serde(default)]
    pub session_type: Option<String>,
    #[serde(default)]
    pub starts_at_time: Option<String>,
}

/// Zwalidowane pola sesji gotowe do zapisu w bazie.
#[derive(Debug, Clone, PartialEq)]
pub struct SessionMeta {
    pub location_type: String,
    pub location_name: String,
    pub session_type: String,
    pub starts_at_time: Option<String>,
}

impl Default for SessionMeta {
    fn default() -> Self {
        Self {
            location_type: "club".into(),
            location_name: String::new(),
            session_type: "club".into(),
            starts_at_time: None,
        }
    }
}

impl SessionMeta {
    pub fn is_off_club(&self) -> bool {
        self.location_type != "club"
    }

    /// Etykieta do powiadomień i list, np. „Siłownia publiczna · FitPark · 17:30".
    pub fn label(&self) -> String {
        let mut parts = vec![location_label(&self.location_type).to_string()];
        if !self.location_name.is_empty() {
            parts.push(self.location_name.clone());
        }
        if let Some(time) = &self.starts_at_time {
            parts.push(time.clone());
        }
        parts.join(" · ")
    }
}

pub fn validate(fields: &SessionFields) -> Result<SessionMeta, AppError> {
    let location_type = match fields.location_type.as_deref() {
        None | Some("") => "club".to_string(),
        Some(value) if LOCATION_TYPES.contains(&value) => value.to_string(),
        Some(_) => {
            return Err(AppError::validation(
                "Miejsce treningu: klub, siłownia publiczna, dom albo inne".into(),
            ));
        }
    };
    let session_type = match fields.session_type.as_deref() {
        None | Some("") => {
            if location_type == "club" {
                "club".to_string()
            } else {
                "additional".to_string()
            }
        }
        Some(value) if SESSION_TYPES.contains(&value) => value.to_string(),
        Some(_) => {
            return Err(AppError::validation(
                "Typ sesji: klubowa, dodatkowa, własna albo regeneracja".into(),
            ));
        }
    };
    let location_name = fields
        .location_name
        .as_deref()
        .unwrap_or("")
        .trim()
        .to_string();
    if location_name.chars().count() > 80 {
        return Err(AppError::validation(
            "Nazwa miejsca może mieć co najwyżej 80 znaków".into(),
        ));
    }
    if location_type == "other" && location_name.is_empty() {
        return Err(AppError::validation(
            "Dla innego miejsca podaj jego nazwę".into(),
        ));
    }
    let starts_at_time = match fields.starts_at_time.as_deref() {
        None | Some("") => None,
        Some(value) => Some(validate_time(value)?),
    };
    Ok(SessionMeta {
        location_type,
        location_name,
        session_type,
        starts_at_time,
    })
}

/// Godzina rozpoczęcia sesji w formacie HH:MM (24 h).
pub fn validate_time(value: &str) -> Result<String, AppError> {
    let value = value.trim();
    let mut parts = value.split(':');
    let (Some(hour), Some(minute), None) = (parts.next(), parts.next(), parts.next()) else {
        return Err(AppError::validation(
            "Godzina sesji w formacie HH:MM, np. 17:30".into(),
        ));
    };
    let hour: u32 = hour
        .parse()
        .map_err(|_| AppError::validation("Godzina sesji w formacie HH:MM, np. 17:30".into()))?;
    let minute: u32 = minute
        .parse()
        .map_err(|_| AppError::validation("Godzina sesji w formacie HH:MM, np. 17:30".into()))?;
    if hour > 23 || minute > 59 || hour.to_string().len() > 2 || minute.to_string().len() > 2 {
        return Err(AppError::validation(
            "Godzina sesji w formacie HH:MM, np. 17:30".into(),
        ));
    }
    Ok(format!("{hour:02}:{minute:02}"))
}

#[cfg(test)]
mod tests {
    use super::{SessionFields, validate, validate_time};

    fn fields(
        location_type: Option<&str>,
        location_name: Option<&str>,
        session_type: Option<&str>,
        starts_at_time: Option<&str>,
    ) -> SessionFields {
        SessionFields {
            location_type: location_type.map(str::to_string),
            location_name: location_name.map(str::to_string),
            session_type: session_type.map(str::to_string),
            starts_at_time: starts_at_time.map(str::to_string),
        }
    }

    #[test]
    fn defaults_are_club_session() {
        let meta = validate(&fields(None, None, None, None)).expect("domyślne");
        assert_eq!(meta.location_type, "club");
        assert_eq!(meta.session_type, "club");
        assert!(!meta.is_off_club());
    }

    #[test]
    fn off_club_defaults_to_additional() {
        let meta = validate(&fields(
            Some("public_gym"),
            Some("FitPark"),
            None,
            Some("7:05"),
        ))
        .expect("siłownia");
        assert_eq!(meta.session_type, "additional");
        assert_eq!(meta.starts_at_time.as_deref(), Some("07:05"));
        assert_eq!(meta.label(), "Siłownia publiczna · FitPark · 07:05");
    }

    #[test]
    fn other_location_requires_name() {
        assert!(validate(&fields(Some("other"), None, None, None)).is_err());
        assert!(validate(&fields(Some("other"), Some("Hala MOSiR"), None, None)).is_ok());
    }

    #[test]
    fn rejects_unknown_values_and_bad_time() {
        assert!(validate(&fields(Some("moon"), None, None, None)).is_err());
        assert!(validate(&fields(None, None, Some("party"), None)).is_err());
        assert!(validate_time("24:00").is_err());
        assert!(validate_time("17:60").is_err());
        assert!(validate_time("17").is_err());
        assert_eq!(validate_time("15:00").expect("ok"), "15:00");
    }
}
