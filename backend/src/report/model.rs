use super::*;

#[derive(Debug, Clone, Serialize)]
pub struct MonthRecord {
    pub lift: String,
    pub lift_label: String,
    pub weight_kg: f64,
    pub achieved_on: NaiveDate,
}

#[derive(Debug, Clone, Serialize)]
pub struct WeekSlice {
    pub label: String,
    pub volume_kg: f64,
    pub sessions: i64,
    pub present: i64,
}

#[derive(Debug, Clone, Serialize)]
pub struct TopExercise {
    pub name: String,
    pub sets: i64,
    pub volume_kg: f64,
    pub best_kg: f64,
}

#[derive(Debug, Clone, Serialize)]
pub struct MonthlyReport {
    pub athlete_id: uuid::Uuid,
    pub slug: Option<String>,
    pub athlete_name: String,
    pub group_name: Option<String>,
    pub weight_category: Option<String>,
    pub month: String,
    pub month_label: String,
    pub period_from: NaiveDate,
    pub period_to: NaiveDate,
    pub generated_on: NaiveDate,
    // Frekwencja
    pub planned_sessions: i64,
    pub present: i64,
    pub late: i64,
    pub excused: i64,
    pub absent: i64,
    pub attendance_rate: Option<f64>,
    // Dziennik
    pub logged_sessions: i64,
    pub volume_kg: f64,
    pub sets: i64,
    pub reps: i64,
    pub success_rate: Option<f64>,
    // Rekordy i Sinclair (stan na koniec miesiąca)
    pub records_in_month: Vec<MonthRecord>,
    pub snatch_kg: Option<f64>,
    pub clean_and_jerk_kg: Option<f64>,
    pub total_kg: Option<f64>,
    pub total_delta_kg: Option<f64>,
    pub body_weight_kg: Option<f64>,
    pub body_weight_delta_kg: Option<f64>,
    pub sinclair: Option<f64>,
    pub sinclair_delta: Option<f64>,
    pub sinclair_points: Vec<crate::rules::SinclairPoint>,
    pub weeks: Vec<WeekSlice>,
    pub top_exercises: Vec<TopExercise>,
}

pub fn lift_label(lift: &str) -> &'static str {
    match lift {
        "snatch" => "Rwanie",
        "clean_and_jerk" => "Podrzut",
        "total" => "Dwubój",
        "back_squat" => "Przysiad tylny",
        "front_squat" => "Przysiad przedni",
        "deadlift" => "Martwy ciąg",
        _ => "Rekord",
    }
}

pub fn month_label(year: i32, month: u32) -> String {
    const NAMES: [&str; 12] = [
        "styczeń",
        "luty",
        "marzec",
        "kwiecień",
        "maj",
        "czerwiec",
        "lipiec",
        "sierpień",
        "wrzesień",
        "październik",
        "listopad",
        "grudzień",
    ];
    let name = NAMES
        .get((month.saturating_sub(1)) as usize)
        .copied()
        .unwrap_or("miesiąc");
    format!("{name} {year}")
}

/// Parsuje `YYYY-MM`; zwraca (rok, miesiąc, pierwszy dzień, ostatni dzień).
pub fn parse_month(raw: &str) -> Option<(i32, u32, NaiveDate, NaiveDate)> {
    let (year, month) = raw.split_once('-')?;
    if year.len() != 4 || month.len() != 2 {
        return None;
    }
    let year: i32 = year.parse().ok()?;
    let month: u32 = month.parse().ok()?;
    if !(2020..=2100).contains(&year) || !(1..=12).contains(&month) {
        return None;
    }
    let first = NaiveDate::from_ymd_opt(year, month, 1)?;
    let next = if month == 12 {
        NaiveDate::from_ymd_opt(year + 1, 1, 1)?
    } else {
        NaiveDate::from_ymd_opt(year, month + 1, 1)?
    };
    Some((year, month, first, next - chrono::Duration::days(1)))
}

pub(super) fn fmt_kg(value: f64) -> String {
    if (value - value.round()).abs() < 0.005 {
        format!("{:.0}", value)
    } else {
        format!("{value:.1}").replace('.', ",")
    }
}

pub(super) fn fmt_thousands(value: f64) -> String {
    let whole = value.round() as i64;
    let digits = whole.abs().to_string();
    let mut out = String::new();
    for (i, ch) in digits.chars().enumerate() {
        if i > 0 && (digits.len() - i) % 3 == 0 {
            out.push(' ');
        }
        out.push(ch);
    }
    if whole < 0 { format!("-{out}") } else { out }
}

pub(super) fn fmt_opt(value: Option<f64>, suffix: &str) -> String {
    value.map_or_else(|| "—".to_string(), |v| format!("{}{suffix}", fmt_kg(v)))
}

pub(super) fn fmt_delta(value: Option<f64>, suffix: &str) -> String {
    match value {
        None => "—".to_string(),
        Some(v) if v.abs() < 0.005 => format!("bez zmian{suffix}"),
        Some(v) => format!(
            "{}{suffix} w miesiącu",
            if v > 0.0 {
                format!("+{}", fmt_kg(v))
            } else {
                fmt_kg(v)
            }
        ),
    }
}

// ---------------------------------------------------------------------------
// Font TTF: cmap format 4 + szerokości hmtx
// ---------------------------------------------------------------------------

pub(super) struct Font {
    pub(super) data: Vec<u8>,
    pub(super) units_per_em: f64,
    pub(super) glyphs: HashMap<char, u16>,
    pub(super) widths: Vec<f64>, // w jednostkach em (1000)
    pub(super) ascent: f64,
    pub(super) descent: f64,
}

pub(super) fn be_u16(data: &[u8], at: usize) -> u16 {
    u16::from_be_bytes([data[at], data[at + 1]])
}
pub(super) fn be_i16(data: &[u8], at: usize) -> i16 {
    i16::from_be_bytes([data[at], data[at + 1]])
}
pub(super) fn be_u32(data: &[u8], at: usize) -> u32 {
    u32::from_be_bytes([data[at], data[at + 1], data[at + 2], data[at + 3]])
}

impl Font {
    pub(super) fn parse(b64: &str) -> Font {
        let data = base64::engine::general_purpose::STANDARD
            .decode(b64)
            .expect("font raportu: base64");
        let tables = be_u16(&data, 4) as usize;
        let mut dir: HashMap<String, (usize, usize)> = HashMap::new();
        for i in 0..tables {
            let at = 12 + i * 16;
            let tag = String::from_utf8_lossy(&data[at..at + 4]).to_string();
            dir.insert(
                tag,
                (
                    be_u32(&data, at + 8) as usize,
                    be_u32(&data, at + 12) as usize,
                ),
            );
        }
        let (head, _) = dir["head"];
        let units = be_u16(&data, head + 18) as f64;
        let (hhea, _) = dir["hhea"];
        let ascent = be_i16(&data, hhea + 4) as f64 / units * 1000.0;
        let descent = be_i16(&data, hhea + 6) as f64 / units * 1000.0;
        let h_metrics = be_u16(&data, hhea + 34) as usize;
        let (maxp, _) = dir["maxp"];
        let num_glyphs = be_u16(&data, maxp + 4) as usize;
        let (hmtx, _) = dir["hmtx"];
        let mut widths = vec![500.0; num_glyphs];
        for (gid, width) in widths.iter_mut().enumerate() {
            let src = gid.min(h_metrics.saturating_sub(1));
            *width = be_u16(&data, hmtx + src * 4) as f64 / units * 1000.0;
        }
        // cmap: wybieramy podtablicę format 4 (platforma 3,1 albo 0,*).
        let (cmap, _) = dir["cmap"];
        let count = be_u16(&data, cmap + 2) as usize;
        let mut sub = None;
        for i in 0..count {
            let at = cmap + 4 + i * 8;
            let offset = cmap + be_u32(&data, at + 4) as usize;
            if be_u16(&data, offset) == 4 {
                sub = Some(offset);
                if be_u16(&data, at) == 3 {
                    break;
                }
            }
        }
        let mut glyphs = HashMap::new();
        if let Some(sub) = sub {
            let seg_count = be_u16(&data, sub + 6) as usize / 2;
            let end_at = sub + 14;
            let start_at = end_at + 2 * seg_count + 2;
            let delta_at = start_at + 2 * seg_count;
            let range_at = delta_at + 2 * seg_count;
            for seg in 0..seg_count {
                let end = be_u16(&data, end_at + seg * 2) as u32;
                let start = be_u16(&data, start_at + seg * 2) as u32;
                let delta = be_i16(&data, delta_at + seg * 2) as i32;
                let range = be_u16(&data, range_at + seg * 2) as usize;
                if start == 0xFFFF {
                    continue;
                }
                for code in start..=end.min(0xFFFE) {
                    let gid = if range == 0 {
                        ((code as i32 + delta) & 0xFFFF) as u16
                    } else {
                        let at = range_at + seg * 2 + range + (code - start) as usize * 2;
                        let raw = be_u16(&data, at);
                        if raw == 0 {
                            0
                        } else {
                            ((raw as i32 + delta) & 0xFFFF) as u16
                        }
                    };
                    if gid != 0 {
                        if let Some(ch) = char::from_u32(code) {
                            glyphs.insert(ch, gid);
                        }
                    }
                }
            }
        }
        Font {
            data,
            units_per_em: units,
            glyphs,
            widths,
            ascent,
            descent,
        }
    }

    pub(super) fn gid(&self, ch: char) -> u16 {
        self.glyphs
            .get(&ch)
            .copied()
            .or_else(|| self.glyphs.get(&'?').copied())
            .unwrap_or(0)
    }

    pub(super) fn text_width(&self, text: &str, size: f64) -> f64 {
        text.chars()
            .map(|ch| {
                self.widths
                    .get(self.gid(ch) as usize)
                    .copied()
                    .unwrap_or(500.0)
            })
            .sum::<f64>()
            / 1000.0
            * size
    }

    pub(super) fn hex(&self, text: &str) -> String {
        text.chars()
            .map(|ch| format!("{:04X}", self.gid(ch)))
            .collect()
    }
}

// ---------------------------------------------------------------------------
// Skład PDF-a
// ---------------------------------------------------------------------------

pub(super) const PAGE_W: f64 = 595.28;
pub(super) const PAGE_H: f64 = 841.89;
pub(super) const MARGIN: f64 = 42.0;

// Paleta weba: ciemny grafit + limonka na jasnej kartce.
pub(super) const INK: (f64, f64, f64) = (0.09, 0.10, 0.11);
pub(super) const MUTE: (f64, f64, f64) = (0.42, 0.45, 0.48);
pub(super) const LIME: (f64, f64, f64) = (0.64, 0.90, 0.16);
pub(super) const LIME_DARK: (f64, f64, f64) = (0.32, 0.55, 0.04);
pub(super) const CARD: (f64, f64, f64) = (0.96, 0.97, 0.94);
pub(super) const LINE: (f64, f64, f64) = (0.85, 0.87, 0.83);
