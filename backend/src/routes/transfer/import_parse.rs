use super::*;

pub(super) const MAX_FILE_BYTES: usize = 700_000;
pub(super) const MAX_ROWS: usize = 500;
pub(super) const MAX_PLANS: usize = 50;
pub(super) const MAX_ITEMS_PER_PLAN: usize = 40;

#[derive(Deserialize)]
pub(super) struct ImportBody {
    pub(super) filename: String,
    /// Treść pliku zakodowana base64 (CSV albo XLSX).
    pub(super) content_base64: String,
}

#[derive(Clone, Debug)]
pub(super) struct ImportItem {
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) sets: i32,
    pub(super) reps: i32,
    pub(super) load_type: String,
    pub(super) load_value: f64,
    pub(super) percent_basis: Option<String>,
    pub(super) rest_seconds: i32,
    pub(super) notes: String,
}

#[derive(Clone, Debug)]
pub(super) struct ImportPlan {
    pub(super) name: String,
    pub(super) items: Vec<ImportItem>,
}

#[derive(Clone, Debug)]
pub(super) struct RowError {
    pub(super) row: usize,
    pub(super) message: String,
}

/// Normalizacja do dopasowania nagłówków i nazw ćwiczeń: małe litery,
/// bez polskich znaków, pojedyncze spacje.
pub(super) fn normalize(value: &str) -> String {
    let mut out = String::new();
    for ch in value.trim().to_lowercase().chars() {
        let mapped = match ch {
            'ą' => 'a',
            'ć' => 'c',
            'ę' => 'e',
            'ł' => 'l',
            'ń' => 'n',
            'ó' => 'o',
            'ś' => 's',
            'ź' | 'ż' => 'z',
            '_' | '-' => ' ',
            other => other,
        };
        if mapped.is_whitespace() {
            if !out.ends_with(' ') && !out.is_empty() {
                out.push(' ');
            }
        } else {
            out.push(mapped);
        }
    }
    out.trim().to_string()
}

pub(super) fn basis_code(value: &str) -> Option<&'static str> {
    match normalize(value).as_str() {
        "rwanie" | "snatch" => Some("snatch"),
        "podrzut" | "clean and jerk" | "clean_and_jerk" => Some("clean_and_jerk"),
        "przysiad tylny" | "back squat" | "back_squat" => Some("back_squat"),
        "przysiad przedni" | "front squat" | "front_squat" => Some("front_squat"),
        "martwy ciag" | "deadlift" => Some("deadlift"),
        _ => None,
    }
}

pub(super) fn basis_label(code: &str) -> &'static str {
    match code {
        "snatch" => "rwanie",
        "clean_and_jerk" => "podrzut",
        "back_squat" => "przysiad tylny",
        "front_squat" => "przysiad przedni",
        "deadlift" => "martwy ciąg",
        _ => "rekord",
    }
}

pub(super) fn parse_number(raw: &str) -> Option<f64> {
    let cleaned = raw.trim().trim_end_matches('%').trim().replace(',', ".");
    if cleaned.is_empty() {
        return None;
    }
    cleaned.parse::<f64>().ok().filter(|v| v.is_finite())
}

pub(super) fn parse_int(raw: &str) -> Option<i32> {
    let value = parse_number(raw)?;
    if (value - value.round()).abs() > f64::EPSILON {
        return None;
    }
    i32::try_from(value.round() as i64).ok()
}

/// Parsowanie CSV: separator wykrywany z nagłówka (`;`, tab albo `,`),
/// pola w cudzysłowie z ucieczką `""`, BOM i CRLF tolerowane.
pub(super) fn parse_csv(text: &str) -> Result<Vec<Vec<String>>, AppError> {
    let text = text.strip_prefix('\u{feff}').unwrap_or(text);
    let header = text.lines().next().unwrap_or("");
    let delimiter = [';', '\t', ',']
        .into_iter()
        .max_by_key(|candidate| header.matches(*candidate).count())
        .unwrap_or(';');
    let mut rows: Vec<Vec<String>> = Vec::new();
    let mut row: Vec<String> = Vec::new();
    let mut field = String::new();
    let mut chars = text.chars().peekable();
    let mut in_quotes = false;
    while let Some(ch) = chars.next() {
        if in_quotes {
            if ch == '"' {
                if chars.peek() == Some(&'"') {
                    field.push('"');
                    chars.next();
                } else {
                    in_quotes = false;
                }
            } else {
                field.push(ch);
            }
        } else if ch == '"' && field.is_empty() {
            in_quotes = true;
        } else if ch == delimiter {
            row.push(std::mem::take(&mut field));
        } else if ch == '\n' || ch == '\r' {
            if ch == '\r' && chars.peek() == Some(&'\n') {
                chars.next();
            }
            row.push(std::mem::take(&mut field));
            rows.push(std::mem::take(&mut row));
        } else {
            field.push(ch);
        }
    }
    if in_quotes {
        return Err(AppError::validation(
            "Plik CSV ma niezamknięty cudzysłów — sprawdź wiersze z uwagami".into(),
        ));
    }
    if !field.is_empty() || !row.is_empty() {
        row.push(field);
        rows.push(row);
    }
    Ok(rows
        .into_iter()
        .filter(|row| row.iter().any(|cell| !cell.trim().is_empty()))
        .collect())
}

pub(super) fn cell_text(cell: &calamine::Data) -> String {
    match cell {
        calamine::Data::Empty => String::new(),
        calamine::Data::String(value) => value.trim().to_string(),
        calamine::Data::Float(value) => {
            if (value - value.round()).abs() < f64::EPSILON {
                format!("{}", value.round() as i64)
            } else {
                format!("{value}")
            }
        }
        calamine::Data::Int(value) => value.to_string(),
        calamine::Data::Bool(value) => value.to_string(),
        calamine::Data::DateTime(value) => value.to_string(),
        calamine::Data::DateTimeIso(value) | calamine::Data::DurationIso(value) => {
            value.trim().to_string()
        }
        calamine::Data::Error(_) => String::new(),
    }
}

pub(super) fn parse_xlsx(bytes: &[u8]) -> Result<Vec<Vec<String>>, AppError> {
    use calamine::{Reader, Xlsx};
    let cursor = std::io::Cursor::new(bytes.to_vec());
    let mut workbook: Xlsx<_> = calamine::open_workbook_from_rs(cursor).map_err(|_| {
        AppError::validation(
            "Nie udało się odczytać pliku XLSX — zapisz go w Excelu jako .xlsx albo CSV".into(),
        )
    })?;
    let sheet = workbook
        .sheet_names()
        .first()
        .cloned()
        .ok_or_else(|| AppError::validation("Plik XLSX nie ma żadnego arkusza".into()))?;
    let range = workbook.worksheet_range(&sheet).map_err(|_| {
        AppError::validation("Nie udało się odczytać pierwszego arkusza pliku XLSX".into())
    })?;
    Ok(range
        .rows()
        .map(|row| row.iter().map(cell_text).collect::<Vec<_>>())
        .filter(|row| row.iter().any(|cell| !cell.trim().is_empty()))
        .collect())
}

pub(super) fn decode_file(body: &ImportBody) -> Result<Vec<Vec<String>>, AppError> {
    let bytes = base64::engine::general_purpose::STANDARD
        .decode(body.content_base64.trim())
        .map_err(|_| {
            AppError::validation(
                "Nie udało się odczytać pliku — spróbuj wybrać go jeszcze raz".into(),
            )
        })?;
    if bytes.is_empty() {
        return Err(AppError::validation("Plik jest pusty".into()));
    }
    if bytes.len() > MAX_FILE_BYTES {
        return Err(AppError::validation(
            "Plik jest za duży (maksymalnie 700 KB) — podziel import na mniejsze części".into(),
        ));
    }
    let name = body.filename.to_lowercase();
    if name.ends_with(".xlsx") {
        parse_xlsx(&bytes)
    } else if name.ends_with(".csv") || name.ends_with(".txt") {
        let text = String::from_utf8(bytes).map_err(|_| {
            AppError::validation("Plik CSV musi być zapisany w UTF-8 (w Excelu: CSV UTF-8)".into())
        })?;
        parse_csv(&text)
    } else {
        Err(AppError::validation(
            "Obsługiwane formaty to CSV i XLSX — wybierz plik .csv albo .xlsx".into(),
        ))
    }
}

/// Walidacja wierszy względem słownika ćwiczeń. Zwraca plany i błędy
/// per wiersz (numeracja jak w arkuszu: nagłówek = wiersz 1).
pub(super) fn build_plans(
    rows: &[Vec<String>],
    exercises: &HashMap<String, (Uuid, String, Option<String>)>,
) -> (Vec<ImportPlan>, Vec<RowError>, usize) {
    let mut errors: Vec<RowError> = Vec::new();
    let Some(header) = rows.first() else {
        errors.push(RowError {
            row: 1,
            message: "Plik jest pusty — dodaj nagłówki i wiersze z ćwiczeniami".into(),
        });
        return (Vec::new(), errors, 0);
    };
    let column = |aliases: &[&str]| -> Option<usize> {
        header
            .iter()
            .position(|cell| aliases.contains(&normalize(cell).as_str()))
    };
    let plan_col = column(&["plan", "nazwa planu"]);
    let exercise_col = column(&["cwiczenie", "nazwa cwiczenia"]);
    let sets_col = column(&["serie", "serii", "liczba serii"]);
    let reps_col = column(&["powtorzenia", "powt", "powtorzen", "liczba powtorzen"]);
    let load_col = column(&["obciazenie", "kg", "wartosc", "ciezar"]);
    let type_col = column(&["typ", "jednostka", "rodzaj obciazenia"]);
    let basis_col = column(&["procent z", "baza", "baza procentu", "rekord"]);
    let rest_col = column(&["przerwa s", "przerwa", "przerwa sekundy", "odpoczynek s"]);
    let notes_col = column(&["uwagi", "notatka", "uwaga"]);
    let missing: Vec<&str> = [
        (plan_col, "plan"),
        (exercise_col, "ćwiczenie"),
        (sets_col, "serie"),
        (reps_col, "powtórzenia"),
        (load_col, "obciążenie"),
    ]
    .into_iter()
    .filter(|(col, _)| col.is_none())
    .map(|(_, label)| label)
    .collect();
    if !missing.is_empty() {
        errors.push(RowError {
            row: 1,
            message: format!(
                "Brakuje kolumn: {}. Nagłówki mają być: plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi",
                missing.join(", ")
            ),
        });
        return (Vec::new(), errors, 0);
    }
    let (Some(plan_col), Some(exercise_col), Some(sets_col), Some(reps_col), Some(load_col)) =
        (plan_col, exercise_col, sets_col, reps_col, load_col)
    else {
        errors.push(RowError {
            row: 1,
            message: "Nie udało się odczytać wymaganych kolumn pliku.".into(),
        });
        return (Vec::new(), errors, 0);
    };
    let cell = |row: &[String], col: Option<usize>| -> String {
        col.and_then(|index| row.get(index))
            .map(|value| value.trim().to_string())
            .unwrap_or_default()
    };
    let data_rows = &rows[1..];
    if data_rows.len() > MAX_ROWS {
        errors.push(RowError {
            row: 1,
            message: format!(
                "Za dużo wierszy ({}) — maksymalnie {MAX_ROWS}",
                data_rows.len()
            ),
        });
        return (Vec::new(), errors, data_rows.len());
    }
    let mut plans: Vec<ImportPlan> = Vec::new();
    for (offset, row) in data_rows.iter().enumerate() {
        let row_number = offset + 2;
        let mut fail = |message: String| {
            errors.push(RowError {
                row: row_number,
                message,
            });
        };
        let plan_name = cell(row, Some(plan_col));
        if plan_name.chars().count() < 2 || plan_name.chars().count() > 120 {
            fail("Nazwa planu ma mieć od 2 do 120 znaków".into());
            continue;
        }
        let exercise_name = cell(row, Some(exercise_col));
        let Some((exercise_id, canonical_name, record_lift)) =
            exercises.get(&normalize(&exercise_name))
        else {
            fail(format!(
                "Ćwiczenie „{exercise_name}” nie istnieje w słowniku — dodaj je najpierw w Słowniku ćwiczeń"
            ));
            continue;
        };
        let Some(sets) = parse_int(&cell(row, Some(sets_col))).filter(|v| (1..=50).contains(v))
        else {
            fail("Serie: liczba całkowita od 1 do 50".into());
            continue;
        };
        let Some(reps) = parse_int(&cell(row, Some(reps_col))).filter(|v| (1..=100).contains(v))
        else {
            fail("Powtórzenia: liczba całkowita od 1 do 100".into());
            continue;
        };
        let load_raw = cell(row, Some(load_col));
        let Some(load_value) = parse_number(&load_raw) else {
            fail("Obciążenie: wpisz liczbę, np. 60 albo 70%".into());
            continue;
        };
        let type_raw = normalize(&cell(row, type_col));
        let is_percent = load_raw.trim().ends_with('%')
            || matches!(type_raw.as_str(), "procent" | "%" | "percent" | "proc");
        if !type_raw.is_empty() && !is_percent && type_raw != "kg" {
            fail("Typ obciążenia: wpisz kg albo procent".into());
            continue;
        }
        let (load_type, percent_basis) = if is_percent {
            let basis_raw = cell(row, basis_col);
            let basis = if basis_raw.is_empty() {
                record_lift.clone()
            } else {
                match basis_code(&basis_raw) {
                    Some(code) => Some(code.to_string()),
                    None => {
                        fail(format!(
                            "Procent_z „{basis_raw}”: wpisz rwanie, podrzut, przysiad tylny, przysiad przedni albo martwy ciąg"
                        ));
                        continue;
                    }
                }
            };
            let Some(basis) = basis else {
                fail(format!(
                    "Ćwiczenie „{canonical_name}” nie ma przypisanego rekordu — uzupełnij kolumnę procent_z (np. rwanie)"
                ));
                continue;
            };
            let same = record_lift.as_deref() == Some(basis.as_str());
            if let Err(err) = validate::percent_load(load_value, same) {
                fail(err.public_message().to_string());
                continue;
            }
            ("percent".to_string(), Some(basis))
        } else {
            if load_value <= 0.0 || load_value > 500.0 {
                fail("Obciążenie w kg ma być większe od 0 i nie większe niż 500".into());
                continue;
            }
            ("kg".to_string(), None)
        };
        let rest_raw = cell(row, rest_col);
        let rest_seconds = if rest_raw.is_empty() {
            0
        } else {
            match parse_int(&rest_raw).filter(|v| (0..=3600).contains(v)) {
                Some(value) => value,
                None => {
                    fail("Przerwa_s: liczba całkowita od 0 do 3600".into());
                    continue;
                }
            }
        };
        let notes = cell(row, notes_col);
        if notes.chars().count() > 500 {
            fail("Uwagi mogą mieć do 500 znaków".into());
            continue;
        }
        let item = ImportItem {
            exercise_id: *exercise_id,
            exercise_name: canonical_name.clone(),
            sets,
            reps,
            load_type,
            load_value: crate::rules::round2(load_value),
            percent_basis,
            rest_seconds,
            notes,
        };
        match plans.iter_mut().find(|plan| plan.name == plan_name) {
            Some(plan) => plan.items.push(item),
            None => plans.push(ImportPlan {
                name: plan_name,
                items: vec![item],
            }),
        }
    }
    if plans.len() > MAX_PLANS {
        errors.push(RowError {
            row: 1,
            message: format!("Za dużo planów ({}) — maksymalnie {MAX_PLANS}", plans.len()),
        });
    }
    for plan in &plans {
        if plan.items.len() > MAX_ITEMS_PER_PLAN {
            errors.push(RowError {
                row: 1,
                message: format!(
                    "Plan „{}” ma {} ćwiczeń — maksymalnie {MAX_ITEMS_PER_PLAN}",
                    plan.name,
                    plan.items.len()
                ),
            });
        }
    }
    (plans, errors, data_rows.len())
}
