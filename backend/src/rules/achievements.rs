use super::*;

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

pub(super) fn at_least(value: Option<f64>, threshold: f64) -> bool {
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
    use super::super::*;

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
