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

pub const WEIGHT_CATEGORIES: &[&str] = &[
    "45", "48", "49", "53", "55", "58", "59", "60", "61", "63", "64", "65", "67", "69", "71", "73",
    "76", "77", "79", "81", "86", "87", "88", "89", "94", "96", "102", "109", "110", "+86", "+87",
    "+109", "+110",
];

pub fn weight_category(value: &str) -> Result<String, AppError> {
    let value = value.trim();
    if WEIGHT_CATEGORIES.contains(&value) {
        Ok(value.to_string())
    } else {
        Err(AppError::validation(
            "Wybierz kategorię wagową IWF z listy".into(),
        ))
    }
}

pub fn positive_int(value: i32, min: i32, max: i32, label: &str) -> Result<i32, AppError> {
    if !(min..=max).contains(&value) {
        return Err(AppError::validation(format!(
            "{label}: podaj liczbę całkowitą od {min} do {max}"
        )));
    }
    Ok(value)
}

/// Procent rekordu. To samo ćwiczenie: 30–110. Inne ćwiczenie źródłowe (np. ciągi od rwania): 30–200.
pub fn percent_load(value: f64, same_exercise: bool) -> Result<f64, AppError> {
    if !value.is_finite() {
        return Err(AppError::validation(
            "Procent musi być liczbą, nie tekstem".into(),
        ));
    }
    let rounded = crate::rules::round2(value);
    let max = if same_exercise { 110.0 } else { 200.0 };
    if rounded < 30.0 || rounded > max {
        return Err(AppError::validation(if same_exercise {
            "Procent tego samego ćwiczenia ma być od 30 do 110. Powyżej 110% ustaw inne ćwiczenie źródłowe (np. ciągi jako procent rwania).".into()
        } else {
            "Procent innego ćwiczenia ma być od 30 do 200".into()
        }));
    }
    Ok(rounded)
}

pub fn training_days(value: &str) -> Result<String, AppError> {
    let mut days = Vec::new();
    for part in value.split([',', ' ']) {
        let part = part.trim();
        if part.is_empty() {
            continue;
        }
        let day: i32 = part.parse().map_err(|_| {
            AppError::validation("Dni treningowe: liczby 1 (poniedziałek) – 7 (niedziela)".into())
        })?;
        if !(1..=7).contains(&day) {
            return Err(AppError::validation(
                "Dni treningowe: liczby 1 (poniedziałek) – 7 (niedziela)".into(),
            ));
        }
        if !days.contains(&day) {
            days.push(day);
        }
    }
    if days.is_empty() {
        return Err(AppError::validation(
            "Wybierz przynajmniej jeden dzień treningowy".into(),
        ));
    }
    days.sort_unstable();
    Ok(days
        .into_iter()
        .map(|day| day.to_string())
        .collect::<Vec<_>>()
        .join(","))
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn percent_depends_on_source_exercise() {
        assert!(percent_load(70.0, true).is_ok());
        assert!(percent_load(110.0, true).is_ok());
        assert!(percent_load(150.0, true).is_err());
        assert!(percent_load(150.0, false).is_ok());
        assert!(percent_load(201.0, false).is_err());
        assert!(percent_load(29.0, false).is_err());
        assert!(percent_load(f64::NAN, true).is_err());
    }

    #[test]
    fn weight_class_rejects_free_text() {
        assert!(weight_category("81").is_ok());
        assert!(weight_category("+109").is_ok());
        assert!(weight_category("abc").is_err());
        assert!(weight_category("-5").is_err());
    }

    #[test]
    fn like_contains_escapes_wildcards() {
        assert_eq!(like_contains(" 50%_\\ "), "%50\\%\\_\\\\%");
    }

    #[test]
    fn sets_must_be_positive_integers() {
        assert!(positive_int(0, 1, 50, "Serie").is_err());
        assert!(positive_int(3, 1, 50, "Serie").is_ok());
    }
}
