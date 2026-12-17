//! Raport miesięczny zawodnika (pozycja 8): dane do podglądu JSON i
//! generowanie PDF na backendzie — frekwencja, rekordy, Sinclair, wykresy
//! (objętość tygodniowa, forma), gotowość i najczęstsze ćwiczenia.
//!
//! PDF składamy ręcznie (bez nowej zależności): A4, ciemny nagłówek z
//! limonką jak web, osadzony Liberation Sans z polskimi znakami
//! (`report_font`, base64). Tekst idzie jako glify Identity-H z mapą
//! ToUnicode, więc polskie znaki działają też przy kopiowaniu z PDF-a.

use base64::Engine;
use chrono::NaiveDate;
use serde::Serialize;
use std::collections::HashMap;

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
    // Gotowość
    pub readiness_checkins: i64,
    pub readiness_avg_score: Option<f64>,
    pub readiness_avg_sleep_hours: Option<f64>,
    pub readiness_alerts: i64,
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

fn fmt_kg(value: f64) -> String {
    if (value - value.round()).abs() < 0.005 {
        format!("{:.0}", value)
    } else {
        format!("{value:.1}").replace('.', ",")
    }
}

fn fmt_thousands(value: f64) -> String {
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

fn fmt_opt(value: Option<f64>, suffix: &str) -> String {
    value.map_or_else(|| "—".to_string(), |v| format!("{}{suffix}", fmt_kg(v)))
}

fn fmt_delta(value: Option<f64>, suffix: &str) -> String {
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

struct Font {
    data: Vec<u8>,
    units_per_em: f64,
    glyphs: HashMap<char, u16>,
    widths: Vec<f64>, // w jednostkach em (1000)
    ascent: f64,
    descent: f64,
}

fn be_u16(data: &[u8], at: usize) -> u16 {
    u16::from_be_bytes([data[at], data[at + 1]])
}
fn be_i16(data: &[u8], at: usize) -> i16 {
    i16::from_be_bytes([data[at], data[at + 1]])
}
fn be_u32(data: &[u8], at: usize) -> u32 {
    u32::from_be_bytes([data[at], data[at + 1], data[at + 2], data[at + 3]])
}

impl Font {
    fn parse(b64: &str) -> Font {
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

    fn gid(&self, ch: char) -> u16 {
        self.glyphs
            .get(&ch)
            .copied()
            .or_else(|| self.glyphs.get(&'?').copied())
            .unwrap_or(0)
    }

    fn text_width(&self, text: &str, size: f64) -> f64 {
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

    fn hex(&self, text: &str) -> String {
        text.chars()
            .map(|ch| format!("{:04X}", self.gid(ch)))
            .collect()
    }
}

// ---------------------------------------------------------------------------
// Skład PDF-a
// ---------------------------------------------------------------------------

const PAGE_W: f64 = 595.28;
const PAGE_H: f64 = 841.89;
const MARGIN: f64 = 42.0;

// Paleta weba: ciemny grafit + limonka na jasnej kartce.
const INK: (f64, f64, f64) = (0.09, 0.10, 0.11);
const MUTE: (f64, f64, f64) = (0.42, 0.45, 0.48);
const LIME: (f64, f64, f64) = (0.64, 0.90, 0.16);
const LIME_DARK: (f64, f64, f64) = (0.32, 0.55, 0.04);
const CARD: (f64, f64, f64) = (0.96, 0.97, 0.94);
const LINE: (f64, f64, f64) = (0.85, 0.87, 0.83);
const RED: (f64, f64, f64) = (0.85, 0.20, 0.25);

struct Page {
    ops: String,
    used_regular: HashMap<u16, char>,
    used_bold: HashMap<u16, char>,
}

impl Page {
    fn new() -> Page {
        Page {
            ops: String::new(),
            used_regular: HashMap::new(),
            used_bold: HashMap::new(),
        }
    }
    fn fill(&mut self, c: (f64, f64, f64)) {
        self.ops
            .push_str(&format!("{:.3} {:.3} {:.3} rg\n", c.0, c.1, c.2));
    }
    fn stroke(&mut self, c: (f64, f64, f64)) {
        self.ops
            .push_str(&format!("{:.3} {:.3} {:.3} RG\n", c.0, c.1, c.2));
    }
    fn rect(&mut self, x: f64, y: f64, w: f64, h: f64, c: (f64, f64, f64)) {
        self.fill(c);
        self.ops
            .push_str(&format!("{x:.1} {y:.1} {w:.1} {h:.1} re f\n"));
    }
    fn rounded(&mut self, x: f64, y: f64, w: f64, h: f64, r: f64, c: (f64, f64, f64)) {
        let k = 0.5523 * r;
        self.fill(c);
        self.ops.push_str(&format!(
            "{:.1} {:.1} m {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c f\n",
            x + r,
            y,
            x + w - r,
            y,
            x + w - r + k,
            y,
            x + w,
            y + r - k,
            x + w,
            y + r,
            x + w,
            y + h - r,
            x + w,
            y + h - r + k,
            x + w - r + k,
            y + h,
            x + w - r,
            y + h,
            x + r,
            y + h,
            x + r - k,
            y + h,
            x,
            y + h - r + k,
            x,
            y + h - r,
            x,
            y + r,
            x,
            y + r - k,
            x + r - k,
            y,
            x + r,
            y,
        ));
    }
    fn line(&mut self, x1: f64, y1: f64, x2: f64, y2: f64, width: f64, c: (f64, f64, f64)) {
        self.stroke(c);
        self.ops.push_str(&format!(
            "{width:.1} w 1 J {x1:.1} {y1:.1} m {x2:.1} {y2:.1} l S\n"
        ));
    }
    fn circle(&mut self, cx: f64, cy: f64, r: f64, c: (f64, f64, f64)) {
        let k = 0.5523 * r;
        self.fill(c);
        self.ops.push_str(&format!(
            "{:.1} {:.1} m {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c f\n",
            cx + r,
            cy,
            cx + r,
            cy + k,
            cx + k,
            cy + r,
            cx,
            cy + r,
            cx - k,
            cy + r,
            cx - r,
            cy + k,
            cx - r,
            cy,
            cx - r,
            cy - k,
            cx - k,
            cy - r,
            cx,
            cy - r,
            cx + k,
            cy - r,
            cx + r,
            cy - k,
            cx + r,
            cy,
        ));
    }
    #[allow(clippy::too_many_arguments)]
    fn text(
        &mut self,
        font: &Font,
        bold: bool,
        x: f64,
        y: f64,
        size: f64,
        c: (f64, f64, f64),
        value: &str,
    ) {
        let used = if bold {
            &mut self.used_bold
        } else {
            &mut self.used_regular
        };
        for ch in value.chars() {
            used.insert(font.gid(ch), ch);
        }
        self.fill(c);
        self.ops.push_str(&format!(
            "BT /{} {size:.1} Tf {x:.1} {y:.1} Td <{}> Tj ET\n",
            if bold { "FB" } else { "FR" },
            font.hex(value)
        ));
    }
    #[allow(clippy::too_many_arguments)]
    fn text_right(
        &mut self,
        font: &Font,
        bold: bool,
        x_right: f64,
        y: f64,
        size: f64,
        c: (f64, f64, f64),
        value: &str,
    ) {
        let x = x_right - font.text_width(value, size);
        self.text(font, bold, x, y, size, c, value);
    }
    #[allow(clippy::too_many_arguments)]
    fn text_center(
        &mut self,
        font: &Font,
        bold: bool,
        cx: f64,
        y: f64,
        size: f64,
        c: (f64, f64, f64),
        value: &str,
    ) {
        let x = cx - font.text_width(value, size) / 2.0;
        self.text(font, bold, x, y, size, c, value);
    }
}

fn truncate(font: &Font, value: &str, size: f64, max_width: f64) -> String {
    if font.text_width(value, size) <= max_width {
        return value.to_string();
    }
    let mut out = String::new();
    for ch in value.chars() {
        if font.text_width(&format!("{out}{ch}…"), size) > max_width {
            break;
        }
        out.push(ch);
    }
    format!("{out}…")
}

fn section_title(page: &mut Page, bold: &Font, y: f64, title: &str) {
    page.rect(MARGIN, y - 2.0, 4.0, 15.0, LIME);
    page.text(bold, true, MARGIN + 11.0, y, 12.5, INK, title);
}

/// Renderuje raport do bajtów PDF (1 strona A4; przy dużej liczbie rekordów
/// lista jest przycinana z dopiskiem, pełna historia jest w aplikacji).
pub fn render_pdf(report: &MonthlyReport) -> Vec<u8> {
    let regular = Font::parse(crate::report_font::REGULAR_B64);
    let bold = Font::parse(crate::report_font::BOLD_B64);
    let mut p = Page::new();
    let width = PAGE_W - 2.0 * MARGIN;

    // Nagłówek
    p.rect(0.0, PAGE_H - 118.0, PAGE_W, 118.0, INK);
    p.rect(0.0, PAGE_H - 122.0, PAGE_W, 4.0, LIME);
    p.text(
        &bold,
        true,
        MARGIN,
        PAGE_H - 48.0,
        11.0,
        LIME,
        "SLAVSZTANGA",
    );
    p.text(
        &bold,
        true,
        MARGIN,
        PAGE_H - 76.0,
        23.0,
        (1.0, 1.0, 1.0),
        "Raport miesięczny zawodnika",
    );
    let meta = [
        Some(report.athlete_name.clone()),
        report.group_name.clone(),
        report
            .weight_category
            .as_ref()
            .map(|c| format!("kategoria {c} kg")),
    ]
    .into_iter()
    .flatten()
    .collect::<Vec<_>>()
    .join("  ·  ");
    p.text(
        &regular,
        false,
        MARGIN,
        PAGE_H - 96.0,
        11.0,
        (0.78, 0.80, 0.82),
        &truncate(&regular, &meta, 11.0, width - 130.0),
    );
    p.text_right(
        &bold,
        true,
        PAGE_W - MARGIN,
        PAGE_H - 76.0,
        16.0,
        LIME,
        &report.month_label,
    );
    p.text_right(
        &regular,
        false,
        PAGE_W - MARGIN,
        PAGE_H - 96.0,
        9.5,
        (0.78, 0.80, 0.82),
        &format!(
            "{} – {}",
            report.period_from.format("%d.%m.%Y"),
            report.period_to.format("%d.%m.%Y")
        ),
    );

    // Karty KPI
    let mut y = PAGE_H - 146.0;
    let attendance = report
        .attendance_rate
        .map_or_else(|| "—".into(), |v| format!("{:.0}%", v * 100.0));
    let kpis = [
        (
            "Frekwencja",
            attendance,
            format!(
                "{} obecności · {} planów",
                report.present + report.late,
                report.planned_sessions
            ),
        ),
        (
            "Dwubój",
            fmt_opt(report.total_kg, " kg"),
            fmt_delta(report.total_delta_kg, " kg"),
        ),
        (
            "Sinclair",
            report
                .sinclair
                .map_or_else(|| "—".into(), |v| format!("{v:.2}").replace('.', ",")),
            fmt_delta(report.sinclair_delta, " pkt"),
        ),
        (
            "Objętość",
            format!("{} kg", fmt_thousands(report.volume_kg)),
            format!("{} sesji · {} serii", report.logged_sessions, report.sets),
        ),
    ];
    let gap = 10.0;
    let card_w = (width - 3.0 * gap) / 4.0;
    for (i, (label, value, hint)) in kpis.iter().enumerate() {
        let x = MARGIN + i as f64 * (card_w + gap);
        p.rounded(x, y - 68.0, card_w, 68.0, 10.0, CARD);
        p.rect(x + 12.0, y - 18.0, 18.0, 3.0, LIME);
        p.text(&regular, false, x + 12.0, y - 32.0, 8.5, MUTE, label);
        p.text(
            &bold,
            true,
            x + 12.0,
            y - 50.0,
            15.0,
            INK,
            &truncate(&bold, value, 15.0, card_w - 20.0),
        );
        p.text(
            &regular,
            false,
            x + 12.0,
            y - 62.0,
            7.8,
            MUTE,
            &truncate(&regular, hint, 7.8, card_w - 20.0),
        );
    }

    // Frekwencja + rekordy bieżące
    y -= 100.0;
    section_title(&mut p, &bold, y, "Frekwencja i rekordy");
    y -= 22.0;
    let rows = [
        (
            "Obecności (w tym spóźnienia)",
            format!(
                "{} ({} spóźnień)",
                report.present + report.late,
                report.late
            ),
        ),
        (
            "Nieobecności usprawiedliwione",
            format!("{}", report.excused),
        ),
        ("Nieobecności", format!("{}", report.absent)),
        (
            "Zaliczone serie",
            report.success_rate.map_or_else(
                || "—".into(),
                |v| format!("{:.0}% z {} serii", v * 100.0, report.sets),
            ),
        ),
    ];
    for (label, value) in &rows {
        p.text(&regular, false, MARGIN, y, 10.0, MUTE, label);
        p.text_right(
            &bold,
            true,
            MARGIN + width / 2.0 - 14.0,
            y,
            10.0,
            INK,
            value,
        );
        y -= 16.0;
    }
    // Prawa kolumna: rekordy na koniec miesiąca
    let mut ry = y + 64.0;
    let rx = MARGIN + width / 2.0 + 14.0;
    let records_now = [
        ("Rwanie", report.snatch_kg),
        ("Podrzut", report.clean_and_jerk_kg),
        ("Dwubój", report.total_kg),
        ("Masa ciała", report.body_weight_kg),
    ];
    for (label, value) in records_now {
        p.text(&regular, false, rx, ry, 10.0, MUTE, label);
        p.text_right(
            &bold,
            true,
            PAGE_W - MARGIN,
            ry,
            10.0,
            INK,
            &fmt_opt(value, " kg"),
        );
        ry -= 16.0;
    }
    if let Some(delta) = report.body_weight_delta_kg {
        p.text(&regular, false, rx, ry, 8.5, MUTE, "Zmiana masy w miesiącu");
        p.text_right(
            &regular,
            false,
            PAGE_W - MARGIN,
            ry,
            8.5,
            MUTE,
            &fmt_delta(Some(delta), " kg"),
        );
    }
    // Pasek frekwencji
    y -= 8.0;
    let bar_w = width / 2.0 - 14.0;
    p.rounded(MARGIN, y - 8.0, bar_w, 8.0, 4.0, LINE);
    if let Some(rate) = report.attendance_rate {
        let filled = (bar_w * rate.clamp(0.0, 1.0)).max(if rate > 0.0 { 8.0 } else { 0.0 });
        if filled > 0.0 {
            p.rounded(MARGIN, y - 8.0, filled, 8.0, 4.0, LIME_DARK);
        }
    }
    p.text(
        &regular,
        false,
        MARGIN,
        y - 22.0,
        8.5,
        MUTE,
        "Udział obecności w oznaczonych treningach miesiąca.",
    );

    // Wykresy: objętość tygodniowa (słupki) + Sinclair/dwubój (linia)
    y -= 52.0;
    section_title(&mut p, &bold, y, "Wykresy miesiąca");
    let chart_top = y - 18.0;
    let chart_h = 104.0;
    let chart_y = chart_top - chart_h;
    let half = (width - 18.0) / 2.0;
    // Słupki objętości
    p.text(
        &bold,
        true,
        MARGIN,
        chart_top + 2.0,
        9.5,
        INK,
        "Objętość tygodniowa (kg)",
    );
    let max_volume = report
        .weeks
        .iter()
        .map(|w| w.volume_kg)
        .fold(0.0_f64, f64::max)
        .max(1.0);
    let slot = half / report.weeks.len().max(1) as f64;
    for (i, week) in report.weeks.iter().enumerate() {
        let bar_h = (chart_h - 34.0) * (week.volume_kg / max_volume);
        let x = MARGIN + i as f64 * slot + slot * 0.18;
        let bw = slot * 0.64;
        if bar_h > 1.0 {
            p.rounded(x, chart_y + 18.0, bw, bar_h, 4.0, LIME_DARK);
        } else {
            p.rect(x, chart_y + 18.0, bw, 2.0, LINE);
        }
        p.text_center(
            &regular,
            false,
            x + bw / 2.0,
            chart_y + 22.0 + bar_h,
            7.8,
            MUTE,
            &fmt_kg(week.volume_kg),
        );
        p.text_center(
            &regular,
            false,
            x + bw / 2.0,
            chart_y + 6.0,
            7.8,
            MUTE,
            &week.label,
        );
    }
    p.line(
        MARGIN,
        chart_y + 18.0,
        MARGIN + half,
        chart_y + 18.0,
        0.7,
        LINE,
    );
    // Linia formy
    let lx = MARGIN + half + 18.0;
    p.text(
        &bold,
        true,
        lx,
        chart_top + 2.0,
        9.5,
        INK,
        "Dwubój i Sinclair",
    );
    let points: Vec<(f64, Option<f64>)> = report
        .sinclair_points
        .iter()
        .map(|pt| (pt.total_kg, pt.sinclair))
        .collect();
    if points.is_empty() {
        p.text(
            &regular,
            false,
            lx,
            chart_y + 52.0,
            9.5,
            MUTE,
            "Brak rekordów dwuboju do końca tego miesiąca.",
        );
    } else {
        let values: Vec<f64> = points.iter().map(|(total, _)| *total).collect();
        let min_v = values.iter().copied().fold(f64::INFINITY, f64::min);
        let max_v = values.iter().copied().fold(f64::NEG_INFINITY, f64::max);
        let span = (max_v - min_v).max(5.0);
        let plot_y = chart_y + 24.0;
        let plot_h = chart_h - 48.0;
        let px = |i: usize| -> f64 {
            if points.len() == 1 {
                lx + half / 2.0
            } else {
                lx + 8.0 + (half - 16.0) * i as f64 / (points.len() - 1) as f64
            }
        };
        let py = |v: f64| plot_y + plot_h * (v - (min_v - span * 0.15)) / (span * 1.3);
        p.line(lx, plot_y, lx + half, plot_y, 0.7, LINE);
        for i in 1..points.len() {
            p.line(
                px(i - 1),
                py(points[i - 1].0),
                px(i),
                py(points[i].0),
                2.2,
                LIME_DARK,
            );
        }
        for (i, (total, sinclair)) in points.iter().enumerate() {
            p.circle(px(i), py(*total), 3.4, INK);
            p.circle(px(i), py(*total), 1.8, LIME);
            if i == 0 || i == points.len() - 1 {
                let label = match sinclair {
                    Some(s) => format!("{} kg · {:.1} pkt", fmt_kg(*total), s).replace('.', ","),
                    None => format!("{} kg", fmt_kg(*total)),
                };
                let label_w = regular.text_width(&label, 7.8);
                let cx = px(i).clamp(lx + label_w / 2.0, lx + half - label_w / 2.0);
                p.text_center(&regular, false, cx, py(*total) + 9.0, 7.8, MUTE, &label);
            }
        }
        if let (Some(first), Some(last)) = (
            report.sinclair_points.first(),
            report.sinclair_points.last(),
        ) {
            p.text(
                &regular,
                false,
                lx,
                chart_y + 6.0,
                7.8,
                MUTE,
                &first.date.format("%d.%m.%Y").to_string(),
            );
            p.text_right(
                &regular,
                false,
                lx + half,
                chart_y + 6.0,
                7.8,
                MUTE,
                &last.date.format("%d.%m.%Y").to_string(),
            );
        }
    }

    // Rekordy w miesiącu + gotowość + top ćwiczenia
    y = chart_y - 30.0;
    section_title(&mut p, &bold, y, "Nowe rekordy w miesiącu");
    y -= 20.0;
    if report.records_in_month.is_empty() {
        p.text(
            &regular,
            false,
            MARGIN,
            y,
            10.0,
            MUTE,
            "W tym miesiącu nie zapisano nowych rekordów.",
        );
        y -= 16.0;
    } else {
        for record in report.records_in_month.iter().take(6) {
            p.circle(MARGIN + 4.0, y + 3.5, 3.0, LIME_DARK);
            p.text(&bold, true, MARGIN + 14.0, y, 10.0, INK, &record.lift_label);
            p.text_right(
                &bold,
                true,
                MARGIN + width / 2.0 - 14.0,
                y,
                10.0,
                INK,
                &format!("{} kg", fmt_kg(record.weight_kg)),
            );
            p.text(
                &regular,
                false,
                MARGIN + width / 2.0 + 14.0,
                y,
                9.5,
                MUTE,
                &record.achieved_on.format("%d.%m.%Y").to_string(),
            );
            y -= 16.0;
        }
        if report.records_in_month.len() > 6 {
            p.text(
                &regular,
                false,
                MARGIN + 14.0,
                y,
                8.5,
                MUTE,
                &format!(
                    "…i {} kolejnych w aplikacji (zakładka Rekordy).",
                    report.records_in_month.len() - 6
                ),
            );
            y -= 16.0;
        }
    }

    y -= 14.0;
    section_title(&mut p, &bold, y, "Gotowość i najczęstsze ćwiczenia");
    y -= 20.0;
    let readiness_lines = [
        format!("Check-inów: {}", report.readiness_checkins),
        format!(
            "Średni wynik: {}",
            report
                .readiness_avg_score
                .map_or_else(|| "—".into(), |v| format!("{:.0}/100", v))
        ),
        format!(
            "Średni sen: {}",
            report
                .readiness_avg_sleep_hours
                .map_or_else(|| "—".into(), |v| format!("{} h", fmt_kg(v)))
        ),
        format!("Dni z alertem: {}", report.readiness_alerts),
    ];
    for line in &readiness_lines {
        p.text(&regular, false, MARGIN, y, 10.0, MUTE, line);
        y -= 16.0;
    }
    let mut ty = y + 64.0;
    if report.top_exercises.is_empty() {
        p.text(
            &regular,
            false,
            rx,
            ty,
            10.0,
            MUTE,
            "Brak zapisanych serii w tym miesiącu.",
        );
    } else {
        for exercise in report.top_exercises.iter().take(4) {
            p.text(
                &regular,
                false,
                rx,
                ty,
                10.0,
                INK,
                &truncate(&regular, &exercise.name, 10.0, width / 2.0 - 120.0),
            );
            p.text_right(
                &regular,
                false,
                PAGE_W - MARGIN,
                ty,
                9.5,
                MUTE,
                &format!(
                    "{} serii · maks. {} kg",
                    exercise.sets,
                    fmt_kg(exercise.best_kg)
                ),
            );
            ty -= 16.0;
        }
    }

    // Stopka
    p.line(MARGIN, 52.0, PAGE_W - MARGIN, 52.0, 0.7, LINE);
    p.text(
        &regular,
        false,
        MARGIN,
        38.0,
        8.5,
        MUTE,
        &format!(
            "Wygenerowano {} w SlavSztandze. Sinclair liczony z masy ciała zapisanej w dzienniku.",
            report.generated_on.format("%d.%m.%Y")
        ),
    );
    if report.readiness_alerts > 0 {
        p.text_right(
            &bold,
            true,
            PAGE_W - MARGIN,
            38.0,
            8.5,
            RED,
            "Uwaga: alerty gotowości",
        );
    }

    assemble_pdf(&regular, &bold, p, report)
}

fn to_unicode_cmap(used: &HashMap<u16, char>) -> String {
    let mut entries: Vec<(&u16, &char)> = used.iter().collect();
    entries.sort_by_key(|(gid, _)| **gid);
    let mut out = String::from(
        "/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n\
         /CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n\
         /CMapName /Adobe-Identity-UCS def\n/CMapType 2 def\n\
         1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n",
    );
    for chunk in entries.chunks(100) {
        out.push_str(&format!("{} beginbfchar\n", chunk.len()));
        for (gid, ch) in chunk {
            let mut buf = [0u16; 2];
            let encoded: String = ch
                .encode_utf16(&mut buf)
                .iter()
                .map(|unit| format!("{unit:04X}"))
                .collect();
            out.push_str(&format!("<{gid:04X}> <{encoded}>\n"));
        }
        out.push_str("endbfchar\n");
    }
    out.push_str("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n");
    out
}

fn font_objects(
    objects: &mut Vec<Vec<u8>>,
    font: &Font,
    base_name: &str,
    used: &HashMap<u16, char>,
) -> usize {
    // Zwraca numer obiektu Type0; dokłada: plik fontu, deskryptor,
    // CIDFontType2, ToUnicode, Type0.
    let file_id = objects.len() + 1;
    let mut file_obj = format!("<< /Length {} >>\nstream\n", font.data.len()).into_bytes();
    file_obj.extend_from_slice(&font.data);
    file_obj.extend_from_slice(b"\nendstream");
    objects.push(file_obj);

    let descriptor_id = objects.len() + 1;
    objects.push(
        format!(
            "<< /Type /FontDescriptor /FontName /{base_name} /Flags 32 \
             /FontBBox [-100 -300 1200 1000] /Ascent {:.0} /Descent {:.0} \
             /CapHeight 700 /StemV 80 /FontFile2 {file_id} 0 R >>",
            font.ascent, font.descent
        )
        .into_bytes(),
    );

    let widths: Vec<String> = font
        .widths
        .iter()
        .enumerate()
        .map(|(gid, w)| format!("{gid} [{w:.0}]"))
        .collect();
    let cid_id = objects.len() + 1;
    objects.push(
        format!(
            "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /{base_name} \
             /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> \
             /FontDescriptor {descriptor_id} 0 R /DW 500 /W [{}] >>",
            widths.join(" ")
        )
        .into_bytes(),
    );

    let cmap = to_unicode_cmap(used);
    let cmap_id = objects.len() + 1;
    objects.push(format!("<< /Length {} >>\nstream\n{cmap}endstream", cmap.len()).into_bytes());

    let type0_id = objects.len() + 1;
    objects.push(
        format!(
            "<< /Type /Font /Subtype /Type0 /BaseFont /{base_name} /Encoding /Identity-H \
             /DescendantFonts [{cid_id} 0 R] /ToUnicode {cmap_id} 0 R >>"
        )
        .into_bytes(),
    );
    let _ = font.units_per_em;
    type0_id
}

fn assemble_pdf(regular: &Font, bold: &Font, page: Page, report: &MonthlyReport) -> Vec<u8> {
    let mut objects: Vec<Vec<u8>> = Vec::new();
    // 1: katalog, 2: strony, 3: strona, 4: treść — numery ustalamy z góry,
    // fonty doklejamy potem i wstawiamy ich numery do strony.
    objects.push(Vec::new());
    objects.push(Vec::new());
    objects.push(Vec::new());
    let content = page.ops.into_bytes();
    objects.push(
        [
            format!("<< /Length {} >>\nstream\n", content.len()).into_bytes(),
            content,
            b"\nendstream".to_vec(),
        ]
        .concat(),
    );
    let regular_id = font_objects(&mut objects, regular, "LiberationSans", &page.used_regular);
    let bold_id = font_objects(&mut objects, bold, "LiberationSans-Bold", &page.used_bold);

    let title = format!(
        "Raport miesięczny — {} — {}",
        report.athlete_name, report.month_label
    );
    let info_id = objects.len() + 1;
    objects.push(
        format!(
            "<< /Title <{}> /Author (SlavSztanga) /Creator (SlavSztanga) >>",
            title
                .encode_utf16()
                .map(|unit| format!("{unit:04X}"))
                .collect::<String>()
        )
        .into_bytes(),
    );
    // Tytuł jako UTF-16BE z BOM — poprawiamy prefiks FEFF.
    let info = String::from_utf8_lossy(&objects[info_id - 1]).to_string();
    objects[info_id - 1] = info.replacen("/Title <", "/Title <FEFF", 1).into_bytes();

    objects[0] = b"<< /Type /Catalog /Pages 2 0 R >>".to_vec();
    objects[1] = b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>".to_vec();
    objects[2] = format!(
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {PAGE_W} {PAGE_H}] \
         /Resources << /Font << /FR {regular_id} 0 R /FB {bold_id} 0 R >> >> \
         /Contents 4 0 R >>"
    )
    .into_bytes();

    let mut pdf = b"%PDF-1.7\n%\xE2\xE3\xCF\xD3\n".to_vec();
    let mut offsets = Vec::new();
    for (index, object) in objects.iter().enumerate() {
        offsets.push(pdf.len());
        pdf.extend_from_slice(format!("{} 0 obj\n", index + 1).as_bytes());
        pdf.extend_from_slice(object);
        pdf.extend_from_slice(b"\nendobj\n");
    }
    let xref = pdf.len();
    pdf.extend_from_slice(format!("xref\n0 {}\n", objects.len() + 1).as_bytes());
    pdf.extend_from_slice(b"0000000000 65535 f \n");
    for offset in offsets {
        pdf.extend_from_slice(format!("{offset:010} 00000 n \n").as_bytes());
    }
    pdf.extend_from_slice(
        format!(
            "trailer\n<< /Size {} /Root 1 0 R /Info {info_id} 0 R >>\nstartxref\n{xref}\n%%EOF\n",
            objects.len() + 1
        )
        .as_bytes(),
    );
    pdf
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample() -> MonthlyReport {
        MonthlyReport {
            athlete_id: uuid::Uuid::nil(),
            athlete_name: "Jakub Gawron Żźć".into(),
            group_name: Some("Seniorzy".into()),
            weight_category: Some("65".into()),
            month: "2026-12".into(),
            month_label: month_label(2026, 12),
            period_from: NaiveDate::from_ymd_opt(2026, 12, 1).unwrap(),
            period_to: NaiveDate::from_ymd_opt(2026, 12, 31).unwrap(),
            generated_on: NaiveDate::from_ymd_opt(2026, 12, 17).unwrap(),
            planned_sessions: 12,
            present: 10,
            late: 1,
            excused: 1,
            absent: 0,
            attendance_rate: Some(11.0 / 12.0),
            logged_sessions: 11,
            volume_kg: 18450.0,
            sets: 132,
            reps: 410,
            success_rate: Some(0.94),
            records_in_month: vec![MonthRecord {
                lift: "snatch".into(),
                lift_label: lift_label("snatch").into(),
                weight_kg: 86.0,
                achieved_on: NaiveDate::from_ymd_opt(2026, 12, 10).unwrap(),
            }],
            snatch_kg: Some(86.0),
            clean_and_jerk_kg: Some(100.0),
            total_kg: Some(186.0),
            total_delta_kg: Some(4.0),
            body_weight_kg: Some(64.8),
            body_weight_delta_kg: Some(-0.4),
            sinclair: Some(281.25),
            sinclair_delta: Some(5.5),
            sinclair_points: vec![
                crate::rules::SinclairPoint {
                    date: NaiveDate::from_ymd_opt(2026, 11, 20).unwrap(),
                    total_kg: 182.0,
                    sinclair: Some(275.75),
                },
                crate::rules::SinclairPoint {
                    date: NaiveDate::from_ymd_opt(2026, 12, 10).unwrap(),
                    total_kg: 186.0,
                    sinclair: Some(281.25),
                },
            ],
            readiness_checkins: 14,
            readiness_avg_score: Some(78.0),
            readiness_avg_sleep_hours: Some(7.4),
            readiness_alerts: 1,
            weeks: vec![
                WeekSlice {
                    label: "1–7".into(),
                    volume_kg: 4200.0,
                    sessions: 3,
                    present: 3,
                },
                WeekSlice {
                    label: "8–14".into(),
                    volume_kg: 5100.0,
                    sessions: 3,
                    present: 3,
                },
                WeekSlice {
                    label: "15–21".into(),
                    volume_kg: 4800.0,
                    sessions: 3,
                    present: 2,
                },
                WeekSlice {
                    label: "22–31".into(),
                    volume_kg: 4350.0,
                    sessions: 2,
                    present: 2,
                },
            ],
            top_exercises: vec![TopExercise {
                name: "Przysiad tylny".into(),
                sets: 24,
                volume_kg: 5200.0,
                best_kg: 140.0,
            }],
        }
    }

    #[test]
    fn pdf_has_polish_glyphs_and_structure() {
        let pdf = render_pdf(&sample());
        assert!(pdf.starts_with(b"%PDF-1.7"));
        assert!(pdf.windows(5).any(|w| w == b"%%EOF"));
        let text = String::from_utf8_lossy(&pdf);
        assert!(text.contains("/Type0"));
        assert!(text.contains("beginbfchar"));
        assert!(pdf.len() > 90_000, "font osadzony, rozmiar {}", pdf.len());
        // Font ma polskie znaki.
        let font = Font::parse(crate::report_font::REGULAR_B64);
        for ch in "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ".chars() {
            assert!(font.glyphs.contains_key(&ch), "brak glifu {ch}");
        }
    }

    #[test]
    fn month_parsing() {
        assert!(parse_month("2026-12").is_some());
        assert!(parse_month("2026-13").is_none());
        assert!(parse_month("12-2026").is_none());
        assert_eq!(month_label(2026, 1), "styczeń 2026");
        let (_, _, _, last) = parse_month("2028-02").unwrap();
        assert_eq!(last, NaiveDate::from_ymd_opt(2028, 2, 29).unwrap());
    }
}
