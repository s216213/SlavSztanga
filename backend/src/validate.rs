use crate::error::AppError;
use chrono::{Datelike, NaiveDate};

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

/// Kategorie wagowe PZPC 2026 (od 1.01.2026; IWF/EWF od 1.08.2026).
/// Seniorzy, U23 i U20 mają te same kategorie; U17 i U15 osobne.
pub const WEIGHT_CATEGORIES_SENIOR_FEMALE: &[&str] =
    &["49", "53", "57", "61", "69", "77", "86", "+86"];
pub const WEIGHT_CATEGORIES_SENIOR_MALE: &[&str] =
    &["60", "65", "70", "75", "85", "95", "110", "+110"];
pub const WEIGHT_CATEGORIES_U17_FEMALE: &[&str] =
    &["45", "49", "53", "57", "61", "69", "77", "+77"];
pub const WEIGHT_CATEGORIES_U17_MALE: &[&str] = &["55", "60", "65", "70", "75", "85", "95", "+95"];
pub const WEIGHT_CATEGORIES_U15_FEMALE: &[&str] =
    &["41", "45", "49", "53", "57", "61", "69", "+69"];
pub const WEIGHT_CATEGORIES_U15_MALE: &[&str] = &["51", "55", "60", "65", "70", "75", "85", "+85"];

/// Suma kategorii jednej płci ze wszystkich grup wiekowych — używana,
/// gdy data urodzenia zawodnika nie jest znana.
pub const WEIGHT_CATEGORIES_FEMALE: &[&str] = &[
    "41", "45", "49", "53", "57", "61", "69", "77", "86", "+69", "+77", "+86",
];
pub const WEIGHT_CATEGORIES_MALE: &[&str] = &[
    "51", "55", "60", "65", "70", "75", "85", "95", "110", "+85", "+95", "+110",
];

/// Suma wszystkich kategorii PZPC 2026.
pub const WEIGHT_CATEGORIES: &[&str] = &[
    "41", "45", "49", "51", "53", "55", "57", "60", "61", "65", "69", "70", "75", "77", "85", "86",
    "95", "110", "+69", "+77", "+85", "+86", "+95", "+110",
];

/// Lista kategorii dla płci i grupy wiekowej w danym roku kalendarzowym
/// (grupa liczona rocznikowo: U15 do 15 lat, U17 do 17, wyżej senior/U23/U20).
/// Bez daty urodzenia zwraca sumę kategorii płci, bez płci sumę wszystkich.
pub fn weight_categories_for(
    sex: Option<&str>,
    birth_date: Option<NaiveDate>,
    year: i32,
) -> &'static [&'static str] {
    let female = match sex {
        Some("female") => true,
        Some("male") => false,
        _ => return WEIGHT_CATEGORIES,
    };
    let Some(birth_date) = birth_date else {
        return if female {
            WEIGHT_CATEGORIES_FEMALE
        } else {
            WEIGHT_CATEGORIES_MALE
        };
    };
    match year - birth_date.year() {
        i32::MIN..=15 => {
            if female {
                WEIGHT_CATEGORIES_U15_FEMALE
            } else {
                WEIGHT_CATEGORIES_U15_MALE
            }
        }
        16..=17 => {
            if female {
                WEIGHT_CATEGORIES_U17_FEMALE
            } else {
                WEIGHT_CATEGORIES_U17_MALE
            }
        }
        _ => {
            if female {
                WEIGHT_CATEGORIES_SENIOR_FEMALE
            } else {
                WEIGHT_CATEGORIES_SENIOR_MALE
            }
        }
    }
}

pub fn weight_category(value: &str) -> Result<String, AppError> {
    weight_category_for(value, None, None, 0)
}

/// Kategoria musi należeć do listy PZPC 2026 dla płci i grupy wiekowej
/// zawodnika w danym roku (profil: rok bieżący, zawody: rok startu).
pub fn weight_category_for(
    value: &str,
    sex: Option<&str>,
    birth_date: Option<NaiveDate>,
    year: i32,
) -> Result<String, AppError> {
    let value = value.trim();
    if weight_categories_for(sex, birth_date, year).contains(&value) {
        Ok(value.to_string())
    } else {
        Err(AppError::validation(
            "Wybierz kategorię wagową PZPC 2026 z listy dla płci i grupy wiekowej zawodnika".into(),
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

/// Rekord: ściśle dodatni (0 kg to nie rekord) i data nie z przyszłości.
pub fn record_kg(value: f64, label: &str) -> Result<f64, AppError> {
    let weight = kg(value, label)?;
    if weight <= 0.0 {
        return Err(AppError::validation(format!(
            "{label} musi być większy od zera"
        )));
    }
    Ok(weight)
}

pub fn past_date(value: &str, label: &str) -> Result<NaiveDate, AppError> {
    let parsed = date(value)?;
    if parsed > crate::rules::warsaw_now().date_naive() {
        return Err(AppError::validation(format!(
            "{label} nie może być z przyszłości"
        )));
    }
    Ok(parsed)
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
    fn weight_class_rejects_free_text_and_old_categories() {
        assert!(weight_category("65").is_ok());
        assert!(weight_category("+110").is_ok());
        assert!(weight_category("81").is_err());
        assert!(weight_category("+109").is_err());
        assert!(weight_category("+87").is_err());
        assert!(weight_category("abc").is_err());
        assert!(weight_category("-5").is_err());
    }

    #[test]
    fn weight_categories_follow_pzpc_2026_age_groups() {
        let born = |year| NaiveDate::from_ymd_opt(year, 6, 1);
        // Senior/U23/U20 w 2026: rocznik 2006 i starsi.
        assert!(weight_category_for("49", Some("female"), born(2006), 2026).is_ok());
        assert!(weight_category_for("45", Some("female"), born(2006), 2026).is_err());
        assert!(weight_category_for("+86", Some("female"), born(2000), 2026).is_ok());
        assert!(weight_category_for("60", Some("male"), born(2006), 2026).is_ok());
        assert!(weight_category_for("55", Some("male"), born(2006), 2026).is_err());
        // U17: roczniki 2009–2010 w 2026.
        assert!(weight_category_for("45", Some("female"), born(2010), 2026).is_ok());
        assert!(weight_category_for("+77", Some("female"), born(2009), 2026).is_ok());
        assert!(weight_category_for("86", Some("female"), born(2009), 2026).is_err());
        assert!(weight_category_for("55", Some("male"), born(2010), 2026).is_ok());
        assert!(weight_category_for("+95", Some("male"), born(2009), 2026).is_ok());
        assert!(weight_category_for("110", Some("male"), born(2009), 2026).is_err());
        // U15: rocznik 2011 i młodsze w 2026.
        assert!(weight_category_for("41", Some("female"), born(2011), 2026).is_ok());
        assert!(weight_category_for("+69", Some("female"), born(2012), 2026).is_ok());
        assert!(weight_category_for("77", Some("female"), born(2011), 2026).is_err());
        assert!(weight_category_for("51", Some("male"), born(2011), 2026).is_ok());
        assert!(weight_category_for("+85", Some("male"), born(2011), 2026).is_ok());
        assert!(weight_category_for("95", Some("male"), born(2011), 2026).is_err());
        // Bez daty urodzenia: suma kategorii płci, ale nie cudzej płci.
        assert!(weight_category_for("41", Some("female"), None, 2026).is_ok());
        assert!(weight_category_for("51", Some("female"), None, 2026).is_err());
        assert!(weight_category_for("51", Some("male"), None, 2026).is_ok());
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
