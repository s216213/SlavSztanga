//! Czysta logika etapu 2: kalkulator talerzy, podpowiedzi prób startowych,
//! algorytm propozycji progresji i wynik gotowości. Bez bazy — testowalna
//! jednostkowo, te same reguły odzwierciedlają web i Android.

use serde::Serialize;

pub const PLATE_SIZES: [f64; 10] = [25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 2.0, 1.5, 1.0, 0.5];

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct PlateLoad {
    pub target_kg: f64,
    pub bar_kg: f64,
    pub collar_kg: f64,
    /// Talerze na jedną stronę, od największego.
    pub plates_per_side: Vec<f64>,
    pub loaded_kg: f64,
    /// Ile kg brakuje do celu przy dostępnych talerzach (0 = dokładnie).
    pub remainder_kg: f64,
    pub exact: bool,
}

/// Rozkłada ciężar na talerze olimpijskie na stronę. `collar_kg` to masa
/// jednego zacisku (zawodniczo 2,5 kg); 0 = bez zacisków.
pub fn plates_per_side(target_kg: f64, bar_kg: f64, collar_kg: f64) -> PlateLoad {
    let target = crate::rules::round2(target_kg.max(0.0));
    let bar = if bar_kg == 15.0 { 15.0 } else { 20.0 };
    let collar = crate::rules::round2(collar_kg.clamp(0.0, 5.0));
    let mut per_side = ((target - bar) / 2.0 - collar).max(0.0);
    let mut plates = Vec::new();
    for size in PLATE_SIZES {
        while per_side + 1e-9 >= size {
            plates.push(size);
            per_side = crate::rules::round2(per_side - size);
        }
    }
    let loaded = crate::rules::round2(bar + 2.0 * collar + 2.0 * plates.iter().sum::<f64>());
    let remainder = crate::rules::round2((target - loaded).max(0.0));
    PlateLoad {
        target_kg: target,
        bar_kg: bar,
        collar_kg: collar,
        plates_per_side: plates,
        loaded_kg: loaded,
        remainder_kg: remainder,
        exact: remainder < 0.01 && target >= bar,
    }
}

fn round_kg(value: f64) -> f64 {
    value.round().max(1.0)
}

fn round_half(value: f64) -> f64 {
    (value * 2.0).round() / 2.0
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct AttemptSuggestion {
    pub lift: &'static str,
    pub record_kg: Option<f64>,
    pub recent_form_kg: Option<f64>,
    pub base_kg: Option<f64>,
    /// Trzy próby deklarowane: otwarcie, druga, trzecia.
    pub attempts_kg: Vec<f64>,
    pub warmup: Vec<WarmupStep>,
    pub rationale: String,
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct WarmupStep {
    pub weight_kg: f64,
    pub reps: i32,
    pub minutes_before: i32,
}

/// Podpowiedź prób na podstawie rekordu i formy (najlepsza zaliczona seria
/// z ostatnich tygodni). Otwarcie ~92% bazy, druga ~96%, trzecia 100–101%.
/// Forma poniżej 90% rekordu nie obniża bazy mocniej niż do 90% rekordu.
pub fn attempt_suggestion(
    lift: &'static str,
    record_kg: Option<f64>,
    recent_form_kg: Option<f64>,
    bar_kg: f64,
) -> AttemptSuggestion {
    let lift_pl = if lift == "snatch" {
        "rwania"
    } else {
        "podrzutu"
    };
    let base = match (record_kg, recent_form_kg) {
        (Some(record), Some(form)) if record > 0.0 && form > 0.0 => {
            Some(record.min(form.max(record * 0.90)))
        }
        (Some(record), _) if record > 0.0 => Some(record),
        (_, Some(form)) if form > 0.0 => Some(form),
        _ => None,
    };
    let Some(base) = base else {
        return AttemptSuggestion {
            lift,
            record_kg,
            recent_form_kg,
            base_kg: None,
            attempts_kg: Vec::new(),
            warmup: Vec::new(),
            rationale: format!("Brak rekordu i zaliczonych serii {lift_pl} — wpisz próby ręcznie."),
        };
    };
    let opener = round_kg(base * 0.92);
    let second = round_kg(base * 0.96).max(opener + 1.0);
    let third = round_kg(base * 1.005).max(second + 1.0);
    let bar = if bar_kg == 15.0 { 15.0 } else { 20.0 };
    let scheme: [(f64, i32, i32); 6] = [
        (0.0, 5, 25),
        (0.45, 3, 20),
        (0.60, 2, 15),
        (0.72, 1, 11),
        (0.82, 1, 7),
        (0.90, 1, 4),
    ];
    let mut warmup: Vec<WarmupStep> = Vec::new();
    for (ratio, reps, minutes) in scheme {
        let weight = if ratio == 0.0 {
            bar
        } else {
            round_half((opener * ratio).max(bar))
        };
        if weight >= opener {
            continue;
        }
        if warmup
            .last()
            .is_some_and(|last: &WarmupStep| last.weight_kg >= weight)
        {
            continue;
        }
        warmup.push(WarmupStep {
            weight_kg: weight,
            reps,
            minutes_before: minutes,
        });
    }
    let rationale = match (record_kg, recent_form_kg) {
        (Some(record), Some(form)) => format!(
            "Rekord {lift_pl} {record:.0} kg, najlepsza zaliczona seria z ostatnich 60 dni {form:.0} kg — baza {base:.0} kg, otwarcie ok. 92% bazy."
        ),
        (Some(record), None) => format!(
            "Rekord {lift_pl} {record:.0} kg, brak zaliczonych serii z ostatnich 60 dni — otwarcie ok. 92% rekordu."
        ),
        _ => format!(
            "Brak rekordu {lift_pl}; baza z najlepszej zaliczonej serii ({base:.0} kg), otwarcie ok. 92% bazy."
        ),
    };
    AttemptSuggestion {
        lift,
        record_kg,
        recent_form_kg,
        base_kg: Some(crate::rules::round2(base)),
        attempts_kg: vec![opener, second, third],
        warmup,
        rationale,
    }
}

#[derive(Debug, Clone, Copy)]
pub struct LoggedSet {
    pub weight_kg: f64,
    pub reps: i32,
    pub success: bool,
    pub rpe: Option<f64>,
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct ProgressionDecision {
    pub current_kg: f64,
    pub proposed_kg: f64,
    pub delta_kg: f64,
    pub delta_percent: f64,
    pub direction: &'static str,
    pub success_sets: i32,
    pub failed_sets: i32,
    pub success_rate: f64,
    pub rationale: String,
}

/// Algorytm progresji na następny tydzień z zaliczonych/nieudanych serii:
/// - min. 3 serie robocze (pomijane serie nie trafiają tu z zapytania),
/// - baza = najcięższa zaliczona seria,
/// - skuteczność >= 85% i brak nieudanej na bazie oraz średnie RPE < 9,5
///   => +ok. 2% (1–2,5 kg, krok 0,5 kg),
/// - skuteczność < 60% albo >= 2 nieudane przy >= 95% bazy => deload -5%,
/// - w pozostałych przypadkach utrzymanie ciężaru.
///
/// Zwraca None, gdy danych jest za mało albo brak zaliczonej serii.
pub fn progression_decision(
    exercise_name: &str,
    sets: &[LoggedSet],
) -> Option<ProgressionDecision> {
    let working: Vec<&LoggedSet> = sets
        .iter()
        .filter(|set| set.weight_kg > 0.0 && set.reps >= 1)
        .collect();
    if working.len() < 3 {
        return None;
    }
    let current = working
        .iter()
        .filter(|set| set.success)
        .map(|set| set.weight_kg)
        .fold(0.0_f64, f64::max);
    if current <= 0.0 {
        return None;
    }
    let success_sets = working.iter().filter(|set| set.success).count() as i32;
    let failed_sets = working.len() as i32 - success_sets;
    let rate = success_sets as f64 / working.len() as f64;
    let failed_at_top = working
        .iter()
        .filter(|set| !set.success && set.weight_kg >= current * 0.95)
        .count();
    let rpes: Vec<f64> = working.iter().filter_map(|set| set.rpe).collect();
    let avg_rpe = if rpes.is_empty() {
        None
    } else {
        Some(rpes.iter().sum::<f64>() / rpes.len() as f64)
    };
    let rate_pct = (rate * 100.0).round() as i64;
    let (proposed, direction, rationale) = if rate < 0.60 || failed_at_top >= 2 {
        let proposed = round_half(current * 0.95).max(0.5);
        (
            proposed,
            "deload",
            format!(
                "{exercise_name}: {success_sets}/{} serii zaliczonych ({rate_pct}%){} — deload o 5% na następny tydzień, żeby odbudować pewność na pomoście.",
                working.len(),
                if failed_at_top >= 2 {
                    format!(", w tym {failed_at_top} nieudane przy ciężarze bliskim maksymalnemu")
                } else {
                    String::new()
                }
            ),
        )
    } else if rate >= 0.85 && failed_at_top == 0 && avg_rpe.is_none_or(|rpe| rpe < 9.5) {
        let step = round_half(current * 0.02).clamp(1.0, 2.5);
        (
            crate::rules::round2(current + step),
            "up",
            format!(
                "{exercise_name}: {success_sets}/{} serii zaliczonych ({rate_pct}%) bez nieudanej na najcięższym ciężarze{} — propozycja +{step:.1} kg (ok. 2%) na następny tydzień.",
                working.len(),
                avg_rpe
                    .map(|rpe| format!(", średnie RPE {rpe:.1}"))
                    .unwrap_or_default()
            )
            .replace('.', ","),
        )
    } else {
        (
            current,
            "hold",
            format!(
                "{exercise_name}: {success_sets}/{} serii zaliczonych ({rate_pct}%){} — utrzymaj ciężar na następny tydzień i zbierz czyste serie.",
                working.len(),
                if failed_at_top > 0 {
                    format!(", {failed_at_top} nieudana przy ciężarze bliskim maksymalnemu")
                } else if avg_rpe.is_some_and(|rpe| rpe >= 9.5) {
                    ", ale średnie RPE jest bardzo wysokie".to_string()
                } else {
                    String::new()
                }
            ),
        )
    };
    let proposed = crate::rules::round2(proposed);
    let delta = crate::rules::round2(proposed - current);
    Some(ProgressionDecision {
        current_kg: crate::rules::round2(current),
        proposed_kg: proposed,
        delta_kg: delta,
        delta_percent: crate::rules::round2(delta / current * 100.0),
        direction,
        success_sets,
        failed_sets,
        success_rate: crate::rules::round2(rate),
        rationale,
    })
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct ReadinessResult {
    pub score: i32,
    pub alert: bool,
    pub reasons: Vec<String>,
}

/// Wynik gotowości 0–100: sen (godziny do 8 + jakość), ból i zmęczenie
/// odwrotnie. Alert trenera: ból >= 4, sen < 5 h albo zmęczenie >= 4.
pub fn readiness(sleep_hours: f64, sleep_quality: i32, pain: i32, fatigue: i32) -> ReadinessResult {
    let sleep_part = (sleep_hours.clamp(0.0, 8.0) / 8.0) * 35.0;
    let quality_part = (sleep_quality.clamp(1, 5) - 1) as f64 / 4.0 * 20.0;
    let pain_part = (5 - pain.clamp(1, 5)) as f64 / 4.0 * 25.0;
    let fatigue_part = (5 - fatigue.clamp(1, 5)) as f64 / 4.0 * 20.0;
    let score = (sleep_part + quality_part + pain_part + fatigue_part)
        .round()
        .clamp(0.0, 100.0) as i32;
    let mut reasons = Vec::new();
    if pain >= 4 {
        reasons.push(format!("ból {pain}/5"));
    }
    if sleep_hours < 5.0 {
        reasons.push(format!(
            "sen {} h",
            format!("{sleep_hours:.1}").replace('.', ",")
        ));
    }
    if fatigue >= 4 {
        reasons.push(format!("zmęczenie {fatigue}/5"));
    }
    ReadinessResult {
        score,
        alert: !reasons.is_empty(),
        reasons,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn plates_exact_with_and_without_collars() {
        let load = plates_per_side(100.0, 20.0, 0.0);
        assert_eq!(load.plates_per_side, vec![25.0, 15.0]);
        assert!(load.exact);
        let load = plates_per_side(84.0, 20.0, 2.5);
        assert_eq!(load.plates_per_side, vec![25.0, 2.5, 2.0]);
        assert!(load.exact);
        let load = plates_per_side(84.5, 20.0, 2.5);
        assert_eq!(load.loaded_kg, 84.0);
        assert_eq!(load.remainder_kg, 0.5);
        assert!(!load.exact);
        let load = plates_per_side(85.0, 20.0, 2.5);
        assert!(load.exact);
        let load = plates_per_side(15.0, 15.0, 0.0);
        assert!(load.plates_per_side.is_empty());
        assert!(load.exact);
        let load = plates_per_side(61.0, 20.0, 0.0);
        assert_eq!(load.plates_per_side, vec![20.0, 0.5]);
        assert!(load.exact);
    }

    #[test]
    fn attempts_from_record_and_form() {
        let suggestion = attempt_suggestion("snatch", Some(84.0), Some(80.0), 20.0);
        assert_eq!(suggestion.base_kg, Some(80.0));
        assert_eq!(suggestion.attempts_kg, vec![74.0, 77.0, 80.0]);
        assert!(!suggestion.warmup.is_empty());
        assert!(suggestion.warmup.iter().all(|step| step.weight_kg < 74.0));
        // Forma dużo słabsza od rekordu: baza nie spada poniżej 90% rekordu.
        let suggestion = attempt_suggestion("clean_and_jerk", Some(98.0), Some(70.0), 20.0);
        assert_eq!(suggestion.base_kg, Some(88.2));
        let empty = attempt_suggestion("snatch", None, None, 20.0);
        assert!(empty.attempts_kg.is_empty());
    }

    fn set(kg: f64, success: bool) -> LoggedSet {
        LoggedSet {
            weight_kg: kg,
            reps: 1,
            success,
            rpe: None,
        }
    }

    #[test]
    fn progression_up_hold_deload() {
        let up = progression_decision(
            "Rwanie",
            &[
                set(70.0, true),
                set(75.0, true),
                set(80.0, true),
                set(80.0, true),
            ],
        )
        .unwrap();
        assert_eq!(up.direction, "up");
        assert_eq!(up.current_kg, 80.0);
        assert_eq!(up.proposed_kg, 81.5);

        let hold = progression_decision(
            "Przysiad tylny",
            &[
                set(100.0, true),
                set(100.0, false),
                set(95.0, true),
                set(95.0, true),
            ],
        )
        .unwrap();
        assert_eq!(hold.direction, "hold");
        assert_eq!(hold.proposed_kg, 100.0);

        let deload = progression_decision(
            "Podrzut",
            &[
                set(90.0, true),
                set(95.0, false),
                set(95.0, false),
                set(90.0, false),
            ],
        )
        .unwrap();
        assert_eq!(deload.direction, "deload");
        assert_eq!(deload.proposed_kg, 85.5);

        assert!(progression_decision("Rwanie", &[set(80.0, true), set(80.0, true)]).is_none());
        assert!(
            progression_decision(
                "Rwanie",
                &[set(80.0, false), set(80.0, false), set(80.0, false)]
            )
            .is_none()
        );
    }

    #[test]
    fn progression_respects_high_rpe() {
        let mut sets = vec![set(60.0, true), set(60.0, true), set(60.0, true)];
        for entry in &mut sets {
            entry.rpe = Some(9.8);
        }
        let decision = progression_decision("Wyciskanie", &sets).unwrap();
        assert_eq!(decision.direction, "hold");
    }

    #[test]
    fn readiness_score_and_alerts() {
        let good = readiness(8.0, 5, 1, 1);
        assert_eq!(good.score, 100);
        assert!(!good.alert);
        let bad = readiness(4.5, 2, 4, 5);
        assert!(bad.alert);
        assert_eq!(bad.reasons.len(), 3);
        assert!(bad.score < 40);
        let borderline = readiness(5.0, 3, 3, 3);
        assert!(!borderline.alert);
    }
}
