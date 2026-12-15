use crate::error::AppError;
use chrono::NaiveDate;

pub const CATEGORIES: &[&str] = &[
    "rwanie",
    "podrzut",
    "przysiad",
    "ciag",
    "wyciskanie",
    "akcesoria",
];

pub const RECORD_LIFTS: &[&str] = &[
    "snatch",
    "clean_and_jerk",
    "back_squat",
    "front_squat",
    "deadlift",
];

pub const ALL_LIFTS: &[&str] = &[
    "snatch",
    "clean_and_jerk",
    "total",
    "back_squat",
    "front_squat",
    "deadlift",
];

pub fn trimmed(value: &str, min: usize, max: usize, label: &str) -> Result<String, AppError> {
    let value = value.trim();
    let len = value.chars().count();
    if len < min || len > max {
        return Err(AppError::validation(format!(
            "{label} ma mieć od {min} do {max} znaków"
        )));
    }
    Ok(value.to_string())
}

pub fn category(value: &str) -> Result<String, AppError> {
    if CATEGORIES.contains(&value) {
        Ok(value.to_string())
    } else {
        Err(AppError::validation("Nieznana kategoria ćwiczenia".into()))
    }
}

pub fn record_lift(value: &str) -> Result<String, AppError> {
    if RECORD_LIFTS.contains(&value) {
        Ok(value.to_string())
    } else {
        Err(AppError::validation(
            "Nieznana baza procentu rekordu".into(),
        ))
    }
}

pub fn lift_name(value: &str) -> Result<String, AppError> {
    if ALL_LIFTS.contains(&value) {
        Ok(value.to_string())
    } else {
        Err(AppError::validation("Nieznany bój".into()))
    }
}

pub fn https_url(value: &str) -> Result<String, AppError> {
    let value = value.trim();
    if value.is_empty() {
        return Err(AppError::validation("Pusty adres wideo".into()));
    }
    if value.len() > 500 || !value.starts_with("https://") {
        return Err(AppError::validation(
            "Link do wideo musi zaczynać się od https://".into(),
        ));
    }
    Ok(value.to_string())
}

pub fn date(value: &str) -> Result<NaiveDate, AppError> {
    NaiveDate::parse_from_str(value, "%Y-%m-%d")
        .map_err(|_| AppError::validation("Data ma mieć format RRRR-MM-DD".into()))
}

pub fn kg(value: f64, label: &str) -> Result<f64, AppError> {
    if !value.is_finite() || value < 0.0 || value > 500.0 {
        return Err(AppError::validation(format!(
            "{label} musi być liczbą od 0 do 500"
        )));
    }
    Ok(crate::rules::round2(value))
}

pub fn body_kg(value: f64) -> Result<f64, AppError> {
    if !value.is_finite() || value <= 20.0 || value >= 300.0 {
        return Err(AppError::validation(
            "Masa ciała musi być między 20 a 300 kg".into(),
        ));
    }
    Ok(crate::rules::round2(value))
}

pub fn notes(value: &str) -> Result<String, AppError> {
    if value.chars().count() > 2000 {
        return Err(AppError::validation(
            "Notatka może mieć do 2000 znaków".into(),
        ));
    }
    Ok(value.trim().to_string())
}

pub fn like_contains(raw: &str) -> String {
    let mut escaped = String::new();
    for ch in raw.trim().chars() {
        if matches!(ch, '\\' | '%' | '_') {
            escaped.push('\\');
        }
        escaped.push(ch);
    }
    format!("%{escaped}%")
}
