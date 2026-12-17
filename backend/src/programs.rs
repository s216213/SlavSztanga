//! Etap B: program miesięczny/wielomiesięczny — czysta logika progresji
//! tygodnia i widoczności zawodnika (testowana jednostkowo).

use crate::error::AppError;
use chrono::NaiveDate;

pub const BLOCK_KINDS: [&str; 4] = ["accumulation", "intensification", "deload", "competition"];

pub fn block_label(kind: &str) -> &'static str {
    match kind {
        "intensification" => "Intensyfikacja",
        "deload" => "Deload",
        "competition" => "Start / zawody",
        _ => "Akumulacja",
    }
}

/// Progresja tygodnia programu względem planu bazowego z szablonu.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct WeekProgression {
    /// Punkty procentowe dodawane do obciążeń procentowych.
    pub percent_delta: f64,
    /// Kilogramy dodawane do obciążeń w kg.
    pub kg_delta: f64,
    pub sets_delta: i32,
    pub reps_delta: i32,
    /// Mnożnik deloadu (np. 0.7 = 70% obciążenia), None = brak.
    pub deload_factor: Option<f64>,
    pub is_test: bool,
}

impl WeekProgression {
    pub fn validate(&self) -> Result<(), AppError> {
        if !(-30.0..=30.0).contains(&self.percent_delta) {
            return Err(AppError::validation(
                "Progresja procentowa tygodnia: od −30 do +30 pkt proc.".into(),
            ));
        }
        if !(-50.0..=50.0).contains(&self.kg_delta) {
            return Err(AppError::validation(
                "Progresja kilogramowa tygodnia: od −50 do +50 kg".into(),
            ));
        }
        if !(-5..=5).contains(&self.sets_delta) || !(-10..=10).contains(&self.reps_delta) {
            return Err(AppError::validation(
                "Zmiana serii ±5, powtórzeń ±10 w tygodniu programu".into(),
            ));
        }
        if let Some(factor) = self.deload_factor {
            if !(0.3..=1.0).contains(&factor) {
                return Err(AppError::validation(
                    "Deload: mnożnik obciążenia od 0,3 do 1,0".into(),
                ));
            }
        }
        Ok(())
    }

    /// Obciążenie pozycji planu po progresji tygodnia.
    /// Procent: +punkty proc., kg: +kg; deload mnoży wynik.
    /// Wynik zaokrąglany do 0,5 (procent) / 0,5 kg i ograniczony do
    /// dopuszczalnych zakresów planu (procent 10–200, kg 0–500).
    pub fn apply_load(&self, load_type: &str, load_value: f64) -> f64 {
        let mut value = if load_type == "percent" {
            load_value + self.percent_delta
        } else {
            load_value + self.kg_delta
        };
        if let Some(factor) = self.deload_factor {
            value *= factor;
        }
        let rounded = (value * 2.0).round() / 2.0;
        if load_type == "percent" {
            rounded.clamp(10.0, 200.0)
        } else {
            rounded.clamp(0.0, 500.0)
        }
    }

    pub fn apply_sets(&self, sets: i32) -> i32 {
        (sets + self.sets_delta).clamp(1, 50)
    }

    pub fn apply_reps(&self, reps: i32) -> i32 {
        (reps + self.reps_delta).clamp(1, 100)
    }
}

/// Czy sesja programu jest widoczna dla zawodnika.
/// - program nieopublikowany albo blok nieopublikowany/anulowany: nie,
/// - widoczność `14_days`: data sesji najpóźniej 14 dni od dziś,
/// - widoczność `block`: cały opublikowany blok (bez limitu daty).
///   Sesje przeszłe i dzisiejsze opublikowanego bloku są zawsze widoczne.
pub fn session_visible(
    program_status: &str,
    block_status: Option<&str>,
    visibility: &str,
    session_date: NaiveDate,
    today: NaiveDate,
) -> bool {
    if program_status != "published" {
        return false;
    }
    match block_status {
        Some("published") | None => {}
        Some(_) => return false,
    }
    if session_date <= today {
        return true;
    }
    match visibility {
        "block" => true,
        _ => session_date <= today + chrono::Duration::days(14),
    }
}

/// Numer tygodnia programu dla daty (1 = tydzień startu, poniedziałek).
pub fn week_no_for(start_monday: NaiveDate, date: NaiveDate) -> Option<i32> {
    let days = (date - start_monday).num_days();
    if days < 0 {
        None
    } else {
        i32::try_from(days / 7 + 1).ok()
    }
}

#[cfg(test)]
mod tests {
    use super::{WeekProgression, session_visible, week_no_for};
    use chrono::NaiveDate;

    fn date(value: &str) -> NaiveDate {
        NaiveDate::parse_from_str(value, "%Y-%m-%d").expect("data")
    }

    #[test]
    fn progression_percent_kg_and_deload() {
        let week = WeekProgression {
            percent_delta: 2.5,
            kg_delta: 5.0,
            sets_delta: 1,
            reps_delta: -1,
            deload_factor: None,
            is_test: false,
        };
        assert_eq!(week.apply_load("percent", 70.0), 72.5);
        assert_eq!(week.apply_load("kg", 60.0), 65.0);
        assert_eq!(week.apply_sets(3), 4);
        assert_eq!(week.apply_reps(5), 4);

        let deload = WeekProgression {
            deload_factor: Some(0.7),
            ..Default::default()
        };
        assert_eq!(deload.apply_load("percent", 80.0), 56.0);
        assert_eq!(deload.apply_load("kg", 100.0), 70.0);
    }

    #[test]
    fn progression_clamps_to_plan_ranges() {
        let week = WeekProgression {
            percent_delta: 30.0,
            kg_delta: 50.0,
            sets_delta: 5,
            reps_delta: -10,
            ..Default::default()
        };
        assert_eq!(week.apply_load("percent", 190.0), 200.0);
        assert_eq!(week.apply_load("kg", 490.0), 500.0);
        assert_eq!(week.apply_reps(3), 1);
        assert!(week.validate().is_ok());
        let bad = WeekProgression {
            deload_factor: Some(0.1),
            ..Default::default()
        };
        assert!(bad.validate().is_err());
    }

    #[test]
    fn visibility_14_days_and_block() {
        let today = date("2026-12-17");
        assert!(session_visible(
            "published",
            Some("published"),
            "14_days",
            date("2026-12-31"),
            today
        ));
        assert!(!session_visible(
            "published",
            Some("published"),
            "14_days",
            date("2027-01-15"),
            today
        ));
        assert!(session_visible(
            "published",
            Some("published"),
            "block",
            date("2027-03-01"),
            today
        ));
        assert!(!session_visible(
            "published",
            Some("draft"),
            "block",
            date("2026-12-18"),
            today
        ));
        assert!(!session_visible(
            "draft",
            Some("published"),
            "block",
            date("2026-12-18"),
            today
        ));
        // Przeszłe sesje opublikowanego bloku zostają w historii.
        assert!(session_visible(
            "published",
            Some("published"),
            "14_days",
            date("2026-11-01"),
            today
        ));
    }

    #[test]
    fn week_number_from_monday() {
        let start = date("2026-12-14");
        assert_eq!(week_no_for(start, date("2026-12-14")), Some(1));
        assert_eq!(week_no_for(start, date("2026-12-20")), Some(1));
        assert_eq!(week_no_for(start, date("2026-12-21")), Some(2));
        assert_eq!(week_no_for(start, date("2026-12-13")), None);
    }
}
