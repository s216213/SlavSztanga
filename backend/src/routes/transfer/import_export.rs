use super::*;

pub(super) async fn load_exercise_map(
    state: &AppState,
) -> Result<HashMap<String, (Uuid, String, Option<String>)>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<String>),
        "select id, name, record_lift from exercises where archived_at is null"
    )?;
    Ok(rows
        .into_iter()
        .map(|(id, name, lift)| (normalize(&name), (id, name, lift)))
        .collect())
}

pub(super) fn preview_json(
    plans: &[ImportPlan],
    errors: &[RowError],
    total_rows: usize,
) -> serde_json::Value {
    serde_json::json!({
        "plans": plans.iter().map(|plan| serde_json::json!({
            "name": plan.name,
            "items": plan.items.iter().map(|item| serde_json::json!({
                "exercise_name": item.exercise_name,
                "sets": item.sets,
                "reps": item.reps,
                "load_type": item.load_type,
                "load_value": item.load_value,
                "percent_basis": item.percent_basis,
                "percent_basis_label": item.percent_basis.as_deref().map(basis_label),
                "notes": item.notes,
            })).collect::<Vec<_>>(),
        })).collect::<Vec<_>>(),
        "errors": errors.iter().map(|error| serde_json::json!({
            "row": error.row,
            "message": error.message,
        })).collect::<Vec<_>>(),
        "total_rows": total_rows,
        "valid_rows": plans.iter().map(|plan| plan.items.len()).sum::<usize>(),
    })
}

pub(super) async fn parse_and_validate(
    state: &AppState,
    body: &ImportBody,
) -> Result<(Vec<ImportPlan>, Vec<RowError>, usize), AppError> {
    let rows = decode_file(body)?;
    let exercises = load_exercise_map(state).await?;
    Ok(build_plans(&rows, &exercises))
}

pub(super) async fn import_preview(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ImportBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (plans, errors, total_rows) = parse_and_validate(&state, &body).await?;
    Ok(Json(preview_json(&plans, &errors, total_rows)))
}

pub(super) async fn import_plans(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ImportBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (plans, errors, total_rows) = parse_and_validate(&state, &body).await?;
    if !errors.is_empty() {
        let first = errors
            .iter()
            .take(5)
            .map(|error| format!("Wiersz {}: {}", error.row, error.message))
            .collect::<Vec<_>>()
            .join(" ");
        return Err(AppError::validation(format!(
            "Import wstrzymany — popraw {} błędów. {first}",
            errors.len()
        )));
    }
    if plans.is_empty() {
        return Err(AppError::validation(
            "Plik nie zawiera żadnego planu do zaimportowania".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    let mut created: Vec<serde_json::Value> = Vec::new();
    for plan in &plans {
        let plan_id: Uuid = dbq!(
            scalar_one,
            tx tx,
            "insert into plans (coach_id, name, kind, notes) values ($1, $2, 'day', '') returning id",
            actor.id,
            &plan.name
        )?;
        for (index, item) in plan.items.iter().enumerate() {
            dbq!(
                execute,
                tx tx,
                r#"insert into plan_items
                   (plan_id, exercise_id, sort_order, sets, reps, load_type, load_value,
                    percent_basis, notes, percent_exercise_id, tempo, complex_key, set_loads)
                   values ($1, $2, $3, $4, $5, $6, $7, $8, $9, null, '', '', '')"#,
                plan_id,
                item.exercise_id,
                i32::try_from(index).unwrap_or(0),
                item.sets,
                item.reps,
                &item.load_type,
                item.load_value,
                item.percent_basis.as_deref(),
                &item.notes
            )?;
        }
        created.push(serde_json::json!({
            "id": plan_id,
            "name": plan.name,
            "item_count": plan.items.len(),
        }));
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "import_plans",
        "plan",
        None,
        serde_json::json!({
            "filename": body.filename,
            "plans": created.len(),
            "rows": total_rows,
        }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(serde_json::json!({
        "ok": true,
        "created": created,
        "imported_plans": created.len(),
        "imported_rows": total_rows,
    })))
}

#[derive(Deserialize)]
pub(super) struct ExportQuery {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
}

pub(super) fn csv_field(value: &str) -> String {
    // CSV injection: komórka zaczynająca się od = + - @ (też po
    // białych znakach) byłaby formułą w Excelu — neutralizujemy apostrofem.
    let trimmed = value.trim_start_matches([' ', '\t', '\r']);
    let guarded = if trimmed.starts_with(['=', '+', '-', '@']) {
        format!("'{value}")
    } else {
        value.to_string()
    };
    if guarded.contains([';', '"', '\n', '\r']) {
        format!("\"{}\"", guarded.replace('"', "\"\""))
    } else {
        guarded
    }
}

pub(super) fn csv_number(value: f64) -> String {
    if (value - value.round()).abs() < f64::EPSILON {
        format!("{}", value.round() as i64)
    } else {
        format!("{value:.2}").replace('.', ",")
    }
}

/// Eksport dziennika zawodnika do CSV (separator `;`, BOM dla Excela).
/// Trener eksportuje swoich zawodników, zawodnik — własny dziennik.
pub(super) async fn export_journal(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ExportQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = if let Some(preview) = actor.preview_as {
        preview
    } else if let Some(id) = query.athlete_id {
        id
    } else if actor.has_athlete_profile || !actor.is_staff() {
        actor.id
    } else {
        return Err(AppError::validation(
            "Wskaż zawodnika, którego dziennik chcesz wyeksportować".into(),
        ));
    };
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let from = match &query.from {
        Some(raw) if !raw.trim().is_empty() => validate::date(raw)?,
        _ => NaiveDate::from_ymd_opt(2000, 1, 1).expect("2000-01-01"),
    };
    let to = match &query.to {
        Some(raw) if !raw.trim().is_empty() => validate::date(raw)?,
        _ => crate::rules::warsaw_now().date_naive(),
    };
    if from > to {
        return Err(AppError::validation(
            "Data początkowa nie może być późniejsza niż końcowa".into(),
        ));
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            NaiveDate,
            String,
            i32,
            i32,
            f64,
            Option<f64>,
            bool,
            bool,
            Option<i16>,
            String,
            String,
        ),
        r#"select l.session_date, e.name, s.set_index, s.reps, s.weight_kg, s.rpe,
                  s.skipped, s.success, l.wellbeing, l.notes, s.notes
           from workout_logs l
           join log_sets s on s.log_id = l.id
           join exercises e on e.id = s.exercise_id
           where l.athlete_id = $1 and l.session_date >= $2 and l.session_date <= $3
           order by l.session_date, s.set_index
           limit 5000"#,
        athlete_id,
        from,
        to
    )?;
    let mut csv = String::from(
        "\u{feff}data;zawodnik;ćwiczenie;seria;powtórzenia;ciężar_kg;rpe;pominięta;udana;samopoczucie;uwagi_wpisu;uwagi_serii\n",
    );
    for (
        date,
        exercise,
        set_index,
        reps,
        weight,
        rpe,
        skipped,
        success,
        wellbeing,
        log_notes,
        set_notes,
    ) in &rows
    {
        let fields = [
            date.to_string(),
            athlete.display_name.clone(),
            exercise.clone(),
            (set_index + 1).to_string(),
            reps.to_string(),
            csv_number(*weight),
            rpe.map(csv_number).unwrap_or_default(),
            if *skipped { "tak".into() } else { "nie".into() },
            if *success { "tak".into() } else { "nie".into() },
            wellbeing.map(|value| value.to_string()).unwrap_or_default(),
            log_notes.clone(),
            set_notes.clone(),
        ];
        csv.push_str(
            &fields
                .iter()
                .map(|field| csv_field(field))
                .collect::<Vec<_>>()
                .join(";"),
        );
        csv.push('\n');
    }
    crate::access::audit(
        &state,
        actor.id,
        "export_journal",
        "athlete",
        Some(athlete_id),
        serde_json::json!({"from": from.to_string(), "to": to.to_string(), "rows": rows.len()}),
    )
    .await?;
    Ok(Json(serde_json::json!({
        "filename": format!("dziennik-{}-{}-{}.csv", normalize(&athlete.display_name).replace(' ', "-"), from, to),
        "rows": rows.len(),
        "csv": csv,
    })))
}

#[cfg(test)]
mod tests {
    use super::super::*;

    fn exercises() -> HashMap<String, (Uuid, String, Option<String>)> {
        [
            ("Rwanie", Some("snatch")),
            ("Zarzut + podrzut", Some("clean_and_jerk")),
            ("Ciągi rwaniowe", None),
            ("Przysiad tylny", Some("back_squat")),
        ]
        .into_iter()
        .map(|(name, lift)| {
            (
                normalize(name),
                (Uuid::new_v4(), name.to_string(), lift.map(str::to_string)),
            )
        })
        .collect()
    }

    #[test]
    fn csv_import_groups_plans_and_percent_basis() {
        let text = "plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi\n\
            Poniedziałek;Rwanie;5;2;70;procent;;120;technika\n\
            Poniedziałek;Ciągi rwaniowe;4;3;150%;procent;rwanie;180;\n\
            Środa;przysiad tylny;5;5;100,5;kg;;180;\"ciężko; ale dobrze\"\n";
        let rows = parse_csv(text).unwrap();
        let (plans, errors, total) = build_plans(&rows, &exercises());
        assert!(errors.is_empty(), "{errors:?}");
        assert_eq!(total, 3);
        assert_eq!(plans.len(), 2);
        assert_eq!(plans[0].items.len(), 2);
        assert_eq!(plans[0].items[0].percent_basis.as_deref(), Some("snatch"));
        assert_eq!(plans[0].items[1].load_value, 150.0);
        assert_eq!(plans[1].items[0].load_value, 100.5);
        assert_eq!(plans[1].items[0].notes, "ciężko; ale dobrze");
    }

    #[test]
    fn csv_import_reports_polish_row_errors() {
        let text = "plan,ćwiczenie,serie,powtórzenia,obciążenie,typ,procent_z\n\
            Plan A,Nie ma takiego,5,2,70,procent,\n\
            Plan A,Rwanie,0,2,70,procent,\n\
            Plan A,Ciągi rwaniowe,4,3,150,procent,\n\
            Plan A,Rwanie,5,2,150,procent,\n";
        let rows = parse_csv(text).unwrap();
        let (plans, errors, _) = build_plans(&rows, &exercises());
        assert!(plans.is_empty());
        assert_eq!(errors.len(), 4);
        assert_eq!(errors[0].row, 2);
        assert!(errors[0].message.contains("nie istnieje w słowniku"));
        assert!(errors[1].message.contains("Serie"));
        assert!(errors[2].message.contains("procent_z"));
        assert!(errors[3].message.contains("30 do 110"));
    }

    #[test]
    fn csv_import_requires_headers() {
        let rows = parse_csv("a;b;c\n1;2;3\n").unwrap();
        let (_, errors, _) = build_plans(&rows, &exercises());
        assert_eq!(errors.len(), 1);
        assert!(errors[0].message.contains("Brakuje kolumn"));
    }

    #[test]
    fn xlsx_import_reads_first_sheet() {
        // Minimalny arkusz XLSX (nagłówki + 1 wiersz) zakodowany base64.
        let bytes = base64::engine::general_purpose::STANDARD
            .decode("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")
            .unwrap();
        let rows = parse_xlsx(&bytes).unwrap();
        let (plans, errors, total) = build_plans(&rows, &exercises());
        assert!(errors.is_empty(), "{errors:?}");
        assert_eq!(total, 1);
        assert_eq!(plans[0].name, "Poniedziałek");
        assert_eq!(plans[0].items[0].exercise_name, "Rwanie");
        assert_eq!(plans[0].items[0].load_value, 70.0);
    }

    #[test]
    fn journal_csv_escapes_fields() {
        assert_eq!(csv_field("zwykły"), "zwykły");
        assert_eq!(csv_field("a;b"), "\"a;b\"");
        assert_eq!(csv_field("a\"b"), "\"a\"\"b\"");
        assert_eq!(csv_number(100.5), "100,50");
        assert_eq!(csv_number(100.0), "100");
        // CSV injection: formuła neutralizowana apostrofem.
        assert_eq!(csv_field("=2+2"), "'=2+2");
        assert_eq!(csv_field(" @SUM(A1)"), "' @SUM(A1)");
        assert_eq!(csv_field("-5"), "'-5");
    }
}
