use super::*;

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
    visible_range_at_hour(visibility, now, 18)
}

/// Jak `visible_range`, ale godzina odblokowania planu na jutro pochodzi
/// z flagi `plan_tomorrow_hour` (domyślnie 18).
pub fn visible_range_at_hour(
    visibility: PlanVisibility,
    now: DateTime<Tz>,
    tomorrow_hour: u32,
) -> (NaiveDate, NaiveDate) {
    let today = now.date_naive();
    match visibility {
        PlanVisibility::TodayOnly => (today, today),
        PlanVisibility::TodayAndTomorrowAfter18 => {
            let unlock =
                NaiveTime::from_hms_opt(tomorrow_hour.min(23), 0, 0).expect("godzina 0-23");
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

pub fn date_is_visible_at_hour(
    visibility: PlanVisibility,
    now: DateTime<Tz>,
    date: NaiveDate,
    tomorrow_hour: u32,
) -> bool {
    let (start, end) = visible_range_at_hour(visibility, now, tomorrow_hour);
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

/// Ciężar wyliczony z procentu rekordu: pełne kg, zawsze w górę.
pub fn ceil_kg(value: f64) -> f64 {
    // Błąd reprezentacji (np. 70% ze 90 kg = 63.00000000001) nie może
    // podbijać ciężaru o cały kilogram.
    let epsilon = 1e-9 * value.abs().max(1.0);
    (value - epsilon).ceil()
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

#[cfg(test)]
mod tests {
    use super::ceil_kg;

    #[test]
    fn ceil_kg_ignores_float_noise_at_integer_boundary() {
        assert_eq!(ceil_kg(63.00000000001), 63.0);
        assert_eq!(ceil_kg(63.0), 63.0);
        assert_eq!(ceil_kg(63.2), 64.0);
        assert_eq!(ceil_kg(0.7 * 90.0), 63.0);
    }
}
