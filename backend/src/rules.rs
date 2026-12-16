use chrono::{DateTime, Datelike, Duration, NaiveDate, NaiveTime, TimeZone, Weekday};
use chrono_tz::Europe::Warsaw;
use chrono_tz::Tz;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;

/// Współczynniki Sinclaira na cykl 1 stycznia 2025 – 31 grudnia 2028
/// (Alberta Weightlifting Association, Rev 1.0, marzec 2025; tabele PZPC).
pub const MEN_A: f64 = 0.700767819;
pub const MEN_B: f64 = 201.159;
pub const WOMEN_A: f64 = 0.674107991;
pub const WOMEN_B: f64 = 163.918;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Sex {
    Male,
    Female,
}

impl Sex {
    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "male" => Some(Self::Male),
            "female" => Some(Self::Female),
            _ => None,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PlanVisibility {
    TodayOnly,
    TodayAndTomorrowAfter18,
    FullWeek,
}

impl PlanVisibility {
    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "today_only" => Some(Self::TodayOnly),
            "today_and_tomorrow_after_18" => Some(Self::TodayAndTomorrowAfter18),
            "full_week" => Some(Self::FullWeek),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::TodayOnly => "today_only",
            Self::TodayAndTomorrowAfter18 => "today_and_tomorrow_after_18",
            Self::FullWeek => "full_week",
        }
    }
}

pub fn warsaw_now() -> DateTime<Tz> {
    chrono::Utc::now().with_timezone(&Warsaw)
}

pub fn visible_range(visibility: PlanVisibility, now: DateTime<Tz>) -> (NaiveDate, NaiveDate) {
    let today = now.date_naive();
    match visibility {
        PlanVisibility::TodayOnly => (today, today),
        PlanVisibility::TodayAndTomorrowAfter18 => {
            let unlock = NaiveTime::from_hms_opt(18, 0, 0).expect("18:00");
            if now.time() >= unlock {
                (today, today + Duration::days(1))
            } else {
                (today, today)
            }
        }
        PlanVisibility::FullWeek => {
            let offset = i64::from(today.weekday().num_days_from_monday());
            let start = today - Duration::days(offset);
            (start, start + Duration::days(6))
        }
    }
}

pub fn date_is_visible(visibility: PlanVisibility, now: DateTime<Tz>, date: NaiveDate) -> bool {
    let (start, end) = visible_range(visibility, now);
    date >= start && date <= end
}

pub fn sinclair_coefficient(body_weight_kg: f64, sex: Sex) -> f64 {
    let (a, b) = match sex {
        Sex::Male => (MEN_A, MEN_B),
        Sex::Female => (WOMEN_A, WOMEN_B),
    };
    if body_weight_kg <= 0.0 || body_weight_kg >= b {
        return 1.0;
    }
    let x = (body_weight_kg / b).log10();
    10f64.powf(a * x * x)
}

pub fn sinclair_total(total_kg: f64, body_weight_kg: f64, sex: Sex) -> f64 {
    round3(total_kg * sinclair_coefficient(body_weight_kg, sex))
}

/// Punkt historii formy: dwubój i Sinclair na dzień rekordu.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct SinclairPoint {
    pub date: NaiveDate,
    pub total_kg: f64,
    pub sinclair: Option<f64>,
}

/// Historia dwuboju/Sinclair z historii rekordów: dla każdego dnia, w którym
/// poprawił się najlepszy wynik rwania albo podrzutu, liczymy sumę najlepszych
/// wyników do tego dnia. Sinclair używa masy ciała z tego dnia lub ostatniej
/// wcześniejszej (a gdy brak wcześniejszej — najstarszej znanej), bo masa
/// zwykle jest zapisywana rzadziej niż rekordy.
pub fn sinclair_history(
    records: &[(String, NaiveDate, f64)],
    body_weights: &[(NaiveDate, f64)],
    sex: Option<Sex>,
) -> Vec<SinclairPoint> {
    let mut sorted: Vec<&(String, NaiveDate, f64)> = records
        .iter()
        .filter(|(lift, _, _)| lift == "snatch" || lift == "clean_and_jerk")
        .collect();
    sorted.sort_by_key(|(_, date, _)| *date);
    let mut weights: Vec<&(NaiveDate, f64)> = body_weights.iter().collect();
    weights.sort_by_key(|(date, _)| *date);
    let body_on = |date: NaiveDate| -> Option<f64> {
        weights
            .iter()
            .rev()
            .find(|(day, _)| *day <= date)
            .or_else(|| weights.first())
            .map(|(_, kg)| *kg)
    };
    let (mut best_snatch, mut best_clean) = (None::<f64>, None::<f64>);
    let mut out: Vec<SinclairPoint> = Vec::new();
    for (lift, date, kg) in sorted {
        let slot = if lift == "snatch" {
            &mut best_snatch
        } else {
            &mut best_clean
        };
        if slot.is_some_and(|best| *kg <= best) {
            continue;
        }
        *slot = Some(*kg);
        let (Some(snatch), Some(clean)) = (best_snatch, best_clean) else {
            continue;
        };
        let total = round2(snatch + clean);
        let sinclair = match (body_on(*date), sex) {
            (Some(body), Some(sex)) => Some(sinclair_total(total, body, sex)),
            _ => None,
        };
        // Kilka rekordów jednego dnia = jeden punkt (ostatni, najlepszy).
        if let Some(last) = out.last_mut().filter(|point| point.date == *date) {
            last.total_kg = total;
            last.sinclair = sinclair;
        } else {
            out.push(SinclairPoint {
                date: *date,
                total_kg: total,
                sinclair,
            });
        }
    }
    out
}

pub fn round2(value: f64) -> f64 {
    (value * 100.0).round() / 100.0
}

/// Najbliższa wielokrotność 2,5 kg — tak ładuje się sztangę.
pub fn round_plate(value: f64) -> f64 {
    round2((value / 2.5).round() * 2.5)
}

pub fn round3(value: f64) -> f64 {
    (value * 1000.0).round() / 1000.0
}

pub fn is_training_day(date: NaiveDate) -> bool {
    matches!(date.weekday(), Weekday::Mon | Weekday::Wed | Weekday::Fri)
}

pub fn attendance_streak(today: NaiveDate, marks: &HashMap<NaiveDate, bool>) -> i64 {
    let mut streak = 0_i64;
    let mut cursor = today;
    for _ in 0..400 {
        if is_training_day(cursor) {
            match marks.get(&cursor).copied() {
                Some(true) => streak += 1,
                Some(false) => return streak,
                None if cursor == today => {}
                None => return streak,
            }
        }
        cursor -= Duration::days(1);
    }
    streak
}

pub fn has_full_week(marks: &HashMap<NaiveDate, bool>) -> bool {
    let mut mondays = Vec::new();
    for date in marks.keys() {
        let offset = i64::from(date.weekday().num_days_from_monday());
        let monday = *date - Duration::days(offset);
        if !mondays.contains(&monday) {
            mondays.push(monday);
        }
    }
    mondays.into_iter().any(|monday| {
        let wednesday = monday + Duration::days(2);
        let friday = monday + Duration::days(4);
        marks.get(&monday) == Some(&true)
            && marks.get(&wednesday) == Some(&true)
            && marks.get(&friday) == Some(&true)
    })
}

/// Kompletne statystyki obecności jednego zawodnika.
/// `absent` to nieobecności bez usprawiedliwienia; `rate_percent` liczy
/// obecności do wszystkich oznaczonych treningów.
#[derive(Debug, Clone, Serialize, PartialEq)]
pub struct AttendanceSummary {
    pub total: i64,
    pub present: i64,
    pub absent: i64,
    pub late: i64,
    pub excused: i64,
    pub rate_percent: f64,
    pub streak: i64,
    pub full_week: bool,
    pub last_present: Option<NaiveDate>,
    pub last_marked: Option<NaiveDate>,
}

/// `marks`: (data, obecny, spóźniony, usprawiedliwiony).
pub fn attendance_summary(
    today: NaiveDate,
    marks: &[(NaiveDate, bool, bool, bool)],
) -> AttendanceSummary {
    let total = i64::try_from(marks.len()).unwrap_or(i64::MAX);
    let present = marks.iter().filter(|mark| mark.1).count() as i64;
    let excused = marks.iter().filter(|mark| !mark.1 && mark.3).count() as i64;
    let late = marks.iter().filter(|mark| mark.1 && mark.2).count() as i64;
    let map: HashMap<NaiveDate, bool> = marks.iter().map(|mark| (mark.0, mark.1)).collect();
    AttendanceSummary {
        total,
        present,
        absent: total - present - excused,
        late,
        excused,
        rate_percent: if total > 0 {
            round2(present as f64 * 100.0 / total as f64)
        } else {
            0.0
        },
        streak: attendance_streak(today, &map),
        full_week: has_full_week(&map),
        last_present: marks.iter().filter(|mark| mark.1).map(|mark| mark.0).max(),
        last_marked: marks.iter().map(|mark| mark.0).max(),
    }
}

#[derive(Debug, Clone, Deserialize, Serialize, PartialEq)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum AchievementRule {
    SnatchKg { threshold: f64 },
    CleanAndJerkKg { threshold: f64 },
    TotalKg { threshold: f64 },
    Streak { count: i64 },
    Sessions { count: i64 },
    Sinclair { points: f64 },
    FirstSession,
    FirstRecord,
    FullWeek,
}

#[derive(Debug, Clone, Default)]
pub struct AthleteSnapshot {
    pub snatch_kg: Option<f64>,
    pub clean_and_jerk_kg: Option<f64>,
    pub total_kg: Option<f64>,
    pub sinclair: Option<f64>,
    pub session_count: i64,
    pub streak: i64,
    pub full_week: bool,
    pub has_record: bool,
}

pub fn rule_met(rule: &AchievementRule, snap: &AthleteSnapshot) -> bool {
    match rule {
        AchievementRule::SnatchKg { threshold } => at_least(snap.snatch_kg, *threshold),
        AchievementRule::CleanAndJerkKg { threshold } => {
            at_least(snap.clean_and_jerk_kg, *threshold)
        }
        AchievementRule::TotalKg { threshold } => at_least(snap.total_kg, *threshold),
        AchievementRule::Streak { count } => snap.streak >= *count,
        AchievementRule::Sessions { count } => snap.session_count >= *count,
        AchievementRule::Sinclair { points } => at_least(snap.sinclair, *points),
        AchievementRule::FirstSession => snap.session_count >= 1,
        AchievementRule::FirstRecord => snap.has_record,
        AchievementRule::FullWeek => snap.full_week,
    }
}

pub fn rule_progress(rule: &AchievementRule, snap: &AthleteSnapshot) -> (f64, f64) {
    match rule {
        AchievementRule::SnatchKg { threshold } => (snap.snatch_kg.unwrap_or(0.0), *threshold),
        AchievementRule::CleanAndJerkKg { threshold } => {
            (snap.clean_and_jerk_kg.unwrap_or(0.0), *threshold)
        }
        AchievementRule::TotalKg { threshold } => (snap.total_kg.unwrap_or(0.0), *threshold),
        AchievementRule::Streak { count } => (snap.streak as f64, *count as f64),
        AchievementRule::Sessions { count } => (snap.session_count as f64, *count as f64),
        AchievementRule::Sinclair { points } => (snap.sinclair.unwrap_or(0.0), *points),
        AchievementRule::FirstSession => (if snap.session_count > 0 { 1.0 } else { 0.0 }, 1.0),
        AchievementRule::FirstRecord => (if snap.has_record { 1.0 } else { 0.0 }, 1.0),
        AchievementRule::FullWeek => (if snap.full_week { 1.0 } else { 0.0 }, 1.0),
    }
}

fn at_least(value: Option<f64>, threshold: f64) -> bool {
    value.is_some_and(|v| v + 1e-6 >= threshold)
}

pub fn at_warsaw(y: i32, m: u32, d: u32, hh: u32, mm: u32) -> DateTime<Tz> {
    match Warsaw.with_ymd_and_hms(y, m, d, hh, mm, 0) {
        chrono::LocalResult::Single(dt) => dt,
        other => panic!("niepoprawna data warszawska: {other:?}"),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sinclair_matches_published_tables() {
        let men_81 = sinclair_coefficient(81.0, Sex::Male);
        assert!((men_81 - 1.286375).abs() < 0.00002, "{men_81}");
        let men_32 = sinclair_coefficient(32.0, Sex::Male);
        assert!((men_32 - 2.796968).abs() < 0.00002, "{men_32}");
        let women_28 = sinclair_coefficient(28.0, Sex::Female);
        assert!((women_28 - 2.494911).abs() < 0.00002, "{women_28}");
        assert!((sinclair_coefficient(MEN_B, Sex::Male) - 1.0).abs() < f64::EPSILON);
        assert!((sinclair_coefficient(MEN_B + 10.0, Sex::Male) - 1.0).abs() < f64::EPSILON);
        let total = sinclair_total(250.0, 81.0, Sex::Male);
        assert!((total - round3(250.0 * men_81)).abs() < 0.001);
    }

    #[test]
    fn sinclair_history_tracks_best_total_per_day() {
        let d = |day: u32| NaiveDate::from_ymd_opt(2026, 1, day).unwrap();
        let records = vec![
            ("snatch".to_string(), d(5), 80.0),
            ("clean_and_jerk".to_string(), d(5), 100.0),
            ("snatch".to_string(), d(12), 78.0), // słabszy — bez punktu
            ("snatch".to_string(), d(19), 84.0),
            ("back_squat".to_string(), d(20), 140.0), // inny bój — pomijany
            ("clean_and_jerk".to_string(), d(19), 102.0), // ten sam dzień
        ];
        let weights = vec![(d(1), 65.0), (d(15), 66.0)];
        let history = sinclair_history(&records, &weights, Some(Sex::Male));
        assert_eq!(history.len(), 2);
        assert_eq!(history[0].total_kg, 180.0);
        assert_eq!(history[1].date, d(19));
        assert_eq!(history[1].total_kg, 186.0);
        assert_eq!(
            history[0].sinclair,
            Some(sinclair_total(180.0, 65.0, Sex::Male))
        );
        assert_eq!(
            history[1].sinclair,
            Some(sinclair_total(186.0, 66.0, Sex::Male))
        );
        // Bez masy ciała/płci dwubój dalej jest, Sinclair nie.
        let bare = sinclair_history(&records, &[], None);
        assert_eq!(bare.len(), 2);
        assert!(bare.iter().all(|point| point.sinclair.is_none()));
    }

    #[test]
    fn plan_visibility_uses_warsaw_evening() {
        let before = at_warsaw(2026, 12, 14, 17, 59);
        let after = at_warsaw(2026, 12, 14, 18, 0);
        let today = NaiveDate::from_ymd_opt(2026, 12, 14).unwrap();
        let tomorrow = NaiveDate::from_ymd_opt(2026, 12, 15).unwrap();
        let vis = PlanVisibility::TodayAndTomorrowAfter18;
        assert!(!date_is_visible(vis, before, tomorrow));
        assert!(date_is_visible(vis, before, today));
        assert!(date_is_visible(vis, after, tomorrow));
        assert!(!date_is_visible(vis, after, tomorrow + Duration::days(1)));

        let (start, end) = visible_range(PlanVisibility::FullWeek, before);
        assert_eq!(start, NaiveDate::from_ymd_opt(2026, 12, 14).unwrap());
        assert_eq!(end, NaiveDate::from_ymd_opt(2026, 12, 20).unwrap());

        assert!(!date_is_visible(PlanVisibility::TodayOnly, after, tomorrow));
    }

    #[test]
    fn streak_skips_unmarked_today_and_stops_on_absence() {
        let monday = NaiveDate::from_ymd_opt(2026, 12, 14).unwrap();
        let friday = monday - Duration::days(3);
        let wednesday = monday - Duration::days(5);
        let mut marks = HashMap::new();
        marks.insert(friday, true);
        marks.insert(wednesday, true);
        assert_eq!(attendance_streak(monday, &marks), 2);

        marks.insert(monday, true);
        marks.insert(wednesday, false);
        assert_eq!(attendance_streak(monday, &marks), 2);
    }

    #[test]
    fn full_week_requires_mon_wed_fri() {
        let monday = NaiveDate::from_ymd_opt(2026, 12, 14).unwrap();
        let mut marks = HashMap::new();
        marks.insert(monday, true);
        marks.insert(monday + Duration::days(2), true);
        assert!(!has_full_week(&marks));
        marks.insert(monday + Duration::days(4), true);
        assert!(has_full_week(&marks));
    }

    #[test]
    fn achievement_rules_match_snapshot() {
        let snap = AthleteSnapshot {
            snatch_kg: Some(80.0),
            clean_and_jerk_kg: Some(100.0),
            total_kg: Some(180.0),
            sinclair: Some(230.0),
            session_count: 12,
            streak: 10,
            full_week: true,
            has_record: true,
        };
        assert!(rule_met(
            &AchievementRule::SnatchKg { threshold: 80.0 },
            &snap
        ));
        assert!(!rule_met(
            &AchievementRule::SnatchKg { threshold: 90.0 },
            &snap
        ));
        assert!(rule_met(
            &AchievementRule::TotalKg { threshold: 180.0 },
            &snap
        ));
        assert!(rule_met(&AchievementRule::Streak { count: 10 }, &snap));
        assert!(!rule_met(&AchievementRule::Streak { count: 25 }, &snap));
        assert!(rule_met(
            &AchievementRule::Sinclair { points: 225.0 },
            &snap
        ));
        assert!(rule_met(&AchievementRule::FirstSession, &snap));
        assert!(rule_met(&AchievementRule::FirstRecord, &snap));
        assert!(rule_met(&AchievementRule::FullWeek, &snap));
        assert!(rule_met(
            &AchievementRule::CleanAndJerkKg { threshold: 100.0 },
            &snap
        ));
        assert!(rule_met(&AchievementRule::Sessions { count: 10 }, &snap));
    }
    #[test]
    fn attendance_summary_counts_everything() {
        let today = NaiveDate::from_ymd_opt(2026, 12, 16).expect("data");
        let marks = vec![
            (
                NaiveDate::from_ymd_opt(2026, 12, 14).expect("data"),
                true,
                false,
                false,
            ),
            (
                NaiveDate::from_ymd_opt(2026, 12, 16).expect("data"),
                true,
                true,
                false,
            ),
            (
                NaiveDate::from_ymd_opt(2026, 12, 11).expect("data"),
                false,
                false,
                true,
            ),
            (
                NaiveDate::from_ymd_opt(2026, 12, 9).expect("data"),
                false,
                false,
                false,
            ),
        ];
        let summary = attendance_summary(today, &marks);
        assert_eq!(summary.total, 4);
        assert_eq!(summary.present, 2);
        assert_eq!(summary.absent, 1);
        assert_eq!(summary.excused, 1);
        assert_eq!(summary.late, 1);
        assert_eq!(summary.rate_percent, 50.0);
        assert_eq!(summary.last_present, Some(today));
        let empty = attendance_summary(today, &[]);
        assert_eq!(empty.rate_percent, 0.0);
        assert_eq!(empty.last_present, None);
    }
}
