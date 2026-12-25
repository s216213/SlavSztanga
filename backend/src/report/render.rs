use super::*;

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

    // Rekordy w miesiącu + top ćwiczenia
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
    section_title(&mut p, &bold, y, "Najczęstsze ćwiczenia");
    y -= 20.0;
    if report.top_exercises.is_empty() {
        p.text(
            &regular,
            false,
            MARGIN,
            y,
            10.0,
            MUTE,
            "Brak zapisanych serii w tym miesiącu.",
        );
    } else {
        for exercise in report.top_exercises.iter().take(4) {
            p.text(
                &regular,
                false,
                MARGIN,
                y,
                10.0,
                INK,
                &truncate(&regular, &exercise.name, 10.0, width - 120.0),
            );
            p.text_right(
                &regular,
                false,
                PAGE_W - MARGIN,
                y,
                9.5,
                MUTE,
                &format!(
                    "{} serii · maks. {} kg",
                    exercise.sets,
                    fmt_kg(exercise.best_kg)
                ),
            );
            y -= 16.0;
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

    assemble_pdf(&regular, &bold, p, report)
}
