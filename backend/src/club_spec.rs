//! Specyfikacja klubu 2.0 — czyste reguły domenowe (bez bazy i HTTP).
//!
//! Moduł jest jednym miejscem prawdy dla zasad, które wcześniej były
//! rozproszone po trasach: obciążenia planu %/kg, normalizacja obecności,
//! katalog oficjalnych rekordów, sortowanie rankingu, okna przypomnień
//! wyjazdu/ważenia oraz bezpieczny zakres programowania 1–12 tygodni.
//! Trasy i ticki wołają te funkcje; dzięki temu reguły są testowane
//! jednostkowo i nie rozjeżdżają się między klientami.

use chrono::NaiveDate;
use serde::Serialize;

use crate::error::AppError;
use crate::rules::{self, Sex};

/// Cykl współczynników Sinclaira obsługiwany przez platformę.
pub const SINCLAIR_CYCLE: (i32, i32) = (2025, 2028);

/// Czy data mieści się w cyklu Sinclaira 2025–2028. Poza cyklem wynik
/// nadal liczymy bieżącymi współczynnikami (nie blokujemy rankingu),
/// ale klient/dokumentacja mogą oznaczyć wynik jako spoza cyklu.
pub fn sinclair_in_cycle(date: NaiveDate) -> bool {
    use chrono::Datelike;
    (SINCLAIR_CYCLE.0..=SINCLAIR_CYCLE.1).contains(&date.year())
}

/// Dziewięć oficjalnych bojów klubu. `total` jest pochodny (rwanie +
/// podrzut) i nie przyjmuje zgłoszeń; pozostałe osiem można zgłaszać
/// do akceptacji trenera i wpisywać ręcznie.
pub const OFFICIAL_LIFTS: [(&str, &str); 9] = [
    ("snatch", "Rwanie"),
    ("clean_and_jerk", "Podrzut"),
    ("total", "Dwubój"),
    ("back_squat", "Przysiad tylny"),
    ("front_squat", "Przysiad przedni"),
    ("deadlift", "Martwy ciąg"),
    ("clean", "Zarzut"),
    ("jerk", "Wybicie podrzutowe"),
    ("power_snatch", "Rwanie siłowe"),
];

pub fn official_lift_label(lift: &str) -> Option<&'static str> {
    OFFICIAL_LIFTS
        .iter()
        .find(|(key, _)| *key == lift)
        .map(|(_, label)| *label)
}

/// Bój przyjmujący zgłoszenie rekordu (oficjalny i niepochodny).
pub fn submittable_lift(lift: &str) -> bool {
    lift != "total" && official_lift_label(lift).is_some()
}

/// Rozwiązane obciążenie pozycji planu do pokazania zawodnikowi.
#[derive(Debug, Clone, Copy, PartialEq, Serialize)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum ResolvedLoad {
    /// Obciążenie w kg (bezpośrednie albo wyliczone z rekordu, w górę).
    Kg { kg: f64 },
    /// Procent bez rekordu bazowego: pokazujemy sam procent, nigdy 0 kg.
    PercentOnly { percent: f64 },
}

/// Plan %/kg: kg przechodzi bez zmian; procent z rekordem daje pełne kg
/// zaokrąglone w górę; procent bez rekordu zostaje procentem.
pub fn resolve_plan_load(
    load_type: &str,
    load_value: f64,
    basis_record_kg: Option<f64>,
) -> ResolvedLoad {
    if load_type != "percent" {
        return ResolvedLoad::Kg {
            kg: rules::round2(load_value),
        };
    }
    match basis_record_kg.filter(|kg| *kg > 0.0) {
        Some(record) => ResolvedLoad::Kg {
            kg: rules::ceil_kg(record * load_value / 100.0),
        },
        None => ResolvedLoad::PercentOnly {
            percent: rules::round2(load_value),
        },
    }
}

/// Znormalizowane oznaczenie obecności.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
pub struct AttendanceMark {
    pub present: bool,
    pub late: bool,
    pub excused: bool,
}

/// Obecność auto/edycja/wszyscy: spóźnienie istnieje tylko przy obecności,
/// usprawiedliwienie tylko przy nieobecności. Dzięki temu akcja
/// „wszyscy obecni” zawsze czyści spóźnienia i usprawiedliwienia,
/// a ręczna edycja nie zapisze sprzecznego stanu.
pub fn normalize_attendance(present: bool, late: bool, excused: bool) -> AttendanceMark {
    AttendanceMark {
        present,
        late: present && late,
        excused: !present && excused,
    }
}

/// Sortowanie rankingu klubu.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RankingSort {
    Sinclair,
    Total,
}

impl RankingSort {
    pub fn parse(value: Option<&str>) -> Result<Self, AppError> {
        match value.map(str::trim) {
            None | Some("") | Some("sinclair") => Ok(Self::Sinclair),
            Some("total") | Some("dwuboj") => Ok(Self::Total),
            Some(_) => Err(AppError::validation(
                "Sortowanie rankingu: sinclair albo total".into(),
            )),
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Sinclair => "sinclair",
            Self::Total => "total",
        }
    }

    /// Klucz sortowania malejącego; brak wyniku ląduje na końcu.
    pub fn key(self, total: Option<f64>, sinclair: Option<f64>) -> f64 {
        match self {
            Self::Sinclair => sinclair.unwrap_or(-1.0),
            Self::Total => total.unwrap_or(-1.0),
        }
    }
}

/// Sinclair dwuboju albo `None`, gdy brakuje dwuboju, masy albo płci.
pub fn sinclair_for(total: Option<f64>, body_kg: Option<f64>, sex: Option<&str>) -> Option<f64> {
    match (total, body_kg, sex.and_then(Sex::parse)) {
        (Some(total), Some(body), Some(sex)) if total > 0.0 && body > 0.0 => {
            Some(rules::sinclair_total(total, body, sex))
        }
        _ => None,
    }
}

/// Dni przypomnień o wyjeździe: codziennie od T-7 do T-1 względem
/// dnia zawodów (dzień zawodów i wcześniejsze niż T-7 bez przypomnienia).
pub const DEPARTURE_REMINDER_DAYS: [i64; 7] = [7, 6, 5, 4, 3, 2, 1];

/// Ile dni przed zawodami przypada `today`, jeśli dziś jest dniem
/// przypomnienia o wyjeździe.
pub fn departure_reminder_due(event_date: NaiveDate, today: NaiveDate) -> Option<i64> {
    let days = (event_date - today).num_days();
    DEPARTURE_REMINDER_DAYS.contains(&days).then_some(days)
}

/// Punkty kontrolne ważenia (dni przed zawodami).
pub const WEIGH_IN_CHECKPOINT_DAYS: [i64; 3] = [14, 7, 1];

pub fn weigh_in_checkpoint_due(event_date: NaiveDate, today: NaiveDate) -> Option<i64> {
    let days = (event_date - today).num_days();
    WEIGH_IN_CHECKPOINT_DAYS.contains(&days).then_some(days)
}

/// Bezpieczny zakres programowania 2.0: program 1–12 tygodni.
/// Starsze programy do 52 tygodni pozostają czytelne i edytowalne
/// w dotychczasowym zakresie (brak breaking change); zakres 1–12
/// obowiązuje nowe szablony/generator i jest raportowany klientom.
pub const PROGRAM_WEEKS_SAFE: std::ops::RangeInclusive<i32> = 1..=12;
pub const PROGRAM_WEEKS_LEGACY_MAX: i32 = 52;

pub fn program_weeks_in_safe_range(weeks: i32) -> bool {
    PROGRAM_WEEKS_SAFE.contains(&weeks)
}

pub fn validate_program_weeks(weeks: i32, allow_legacy: bool) -> Result<(), AppError> {
    let max = if allow_legacy {
        PROGRAM_WEEKS_LEGACY_MAX
    } else {
        *PROGRAM_WEEKS_SAFE.end()
    };
    if (1..=max).contains(&weeks) {
        Ok(())
    } else {
        Err(AppError::validation(format!(
            "Program ma mieć od 1 do {max} tygodni"
        )))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn date(value: &str) -> NaiveDate {
        NaiveDate::parse_from_str(value, "%Y-%m-%d").expect("data")
    }

    #[test]
    fn percent_without_record_stays_percent() {
        assert_eq!(
            resolve_plan_load("percent", 80.0, None),
            ResolvedLoad::PercentOnly { percent: 80.0 }
        );
        assert_eq!(
            resolve_plan_load("percent", 80.0, Some(84.0)),
            ResolvedLoad::Kg { kg: 68.0 } // 67,2 w górę
        );
        assert_eq!(
            resolve_plan_load("kg", 62.5, None),
            ResolvedLoad::Kg { kg: 62.5 }
        );
    }

    #[test]
    fn all_present_clears_late_and_excused() {
        assert_eq!(
            normalize_attendance(true, true, true),
            AttendanceMark {
                present: true,
                late: true,
                excused: false
            }
        );
        // „Wszyscy obecni” woła z late=false — wynik bez spóźnień.
        assert_eq!(
            normalize_attendance(true, false, true),
            AttendanceMark {
                present: true,
                late: false,
                excused: false
            }
        );
        assert_eq!(
            normalize_attendance(false, true, true),
            AttendanceMark {
                present: false,
                late: false,
                excused: true
            }
        );
    }

    #[test]
    fn nine_official_lifts_total_is_derived() {
        assert_eq!(OFFICIAL_LIFTS.len(), 9);
        assert!(submittable_lift("snatch"));
        assert!(submittable_lift("power_snatch"));
        assert!(!submittable_lift("total"));
        assert!(!submittable_lift("bench_press"));
    }

    #[test]
    fn ranking_sort_keys_and_parse() {
        assert_eq!(RankingSort::parse(None).unwrap(), RankingSort::Sinclair);
        assert_eq!(
            RankingSort::parse(Some("total")).unwrap(),
            RankingSort::Total
        );
        assert!(RankingSort::parse(Some("nazwisko")).is_err());
        assert_eq!(RankingSort::Total.key(Some(182.0), Some(277.0)), 182.0);
        assert_eq!(RankingSort::Sinclair.key(Some(182.0), None), -1.0);
    }

    #[test]
    fn sinclair_cycle_and_missing_inputs() {
        assert!(sinclair_in_cycle(date("2025-01-01")));
        assert!(sinclair_in_cycle(date("2028-12-31")));
        assert!(!sinclair_in_cycle(date("2029-01-01")));
        assert!(sinclair_for(Some(182.0), Some(65.0), Some("male")).is_some());
        assert!(sinclair_for(Some(182.0), None, Some("male")).is_none());
        assert!(sinclair_for(None, Some(65.0), Some("male")).is_none());
    }

    #[test]
    fn departure_and_weigh_windows() {
        let event = date("2027-01-20");
        for days in 1..=7 {
            assert_eq!(
                departure_reminder_due(event, event - chrono::Duration::days(days)),
                Some(days)
            );
        }
        assert_eq!(departure_reminder_due(event, event), None);
        assert_eq!(
            departure_reminder_due(event, event - chrono::Duration::days(8)),
            None
        );
        assert_eq!(
            weigh_in_checkpoint_due(event, event - chrono::Duration::days(14)),
            Some(14)
        );
        assert_eq!(
            weigh_in_checkpoint_due(event, event - chrono::Duration::days(7)),
            Some(7)
        );
        assert_eq!(
            weigh_in_checkpoint_due(event, event - chrono::Duration::days(1)),
            Some(1)
        );
        assert_eq!(
            weigh_in_checkpoint_due(event, event - chrono::Duration::days(2)),
            None
        );
    }

    #[test]
    fn program_weeks_safe_range() {
        assert!(program_weeks_in_safe_range(1));
        assert!(program_weeks_in_safe_range(12));
        assert!(!program_weeks_in_safe_range(13));
        assert!(validate_program_weeks(12, false).is_ok());
        assert!(validate_program_weeks(13, false).is_err());
        assert!(validate_program_weeks(52, true).is_ok());
        assert!(validate_program_weeks(53, true).is_err());
        assert!(validate_program_weeks(0, true).is_err());
    }
}
