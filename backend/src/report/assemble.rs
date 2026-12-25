use super::*;

pub(super) fn to_unicode_cmap(used: &HashMap<u16, char>) -> String {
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

pub(super) fn font_objects(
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

pub(super) fn assemble_pdf(
    regular: &Font,
    bold: &Font,
    page: Page,
    report: &MonthlyReport,
) -> Vec<u8> {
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
    use super::super::*;

    fn sample() -> MonthlyReport {
        MonthlyReport {
            athlete_id: uuid::Uuid::nil(),
            slug: Some("jakub-gawron".into()),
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
