use super::*;

#[derive(Deserialize)]
pub(super) struct ScheduleQuery {
    pub(super) date: Option<String>,
    pub(super) from: Option<String>,
    pub(super) to: Option<String>,
    pub(super) athlete_id: Option<Uuid>,
    pub(super) as_athlete: Option<bool>,
    pub(super) archived: Option<bool>,
    pub(super) include_archived: Option<bool>,
    /// Addytywnie od 1.9.0: stare klienty bez tych pól dostają jak dotąd do 200 wpisów.
    pub(super) limit: Option<i64>,
    pub(super) cursor: Option<Uuid>,
}

#[derive(Serialize)]
pub(super) struct ScheduleOut {
    pub(super) from: NaiveDate,
    pub(super) to: NaiveDate,
    pub(super) empty_message: Option<&'static str>,
    pub(super) sessions: Vec<SessionOut>,
}

#[derive(Serialize)]
pub(super) struct SessionOut {
    pub(super) assignment_id: Uuid,
    pub(super) date: NaiveDate,
    pub(super) plan_id: Uuid,
    pub(super) plan_name: String,
    pub(super) plan_notes: String,
    pub(super) location_type: String,
    pub(super) location_label: &'static str,
    pub(super) location_name: String,
    pub(super) session_type: String,
    pub(super) session_type_label: &'static str,
    pub(super) starts_at_time: Option<String>,
    pub(super) source: String,
    pub(super) confirmation_status: String,
    pub(super) program_id: Option<Uuid>,
    pub(super) program_week_no: Option<i32>,
    pub(super) items: Vec<ItemOut>,
}

#[derive(Serialize, Clone)]
pub(super) struct PreviousOut {
    pub(super) date: NaiveDate,
    pub(super) weight_kg: f64,
    pub(super) reps: i32,
    pub(super) rir: Option<f64>,
}

#[derive(Serialize)]
pub(super) struct ItemOut {
    pub(super) item_id: Uuid,
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) category: String,
    pub(super) sets: i32,
    pub(super) reps: i32,
    pub(super) load_type: String,
    pub(super) load_value: f64,
    pub(super) resolved_kg: Option<f64>,
    pub(super) set_loads: Vec<f64>,
    pub(super) set_load_types: Vec<String>,
    pub(super) set_resolved_kg: Vec<Option<f64>>,
    pub(super) set_reps: Vec<i32>,
    pub(super) rest_seconds: i32,
    pub(super) notes: String,
    pub(super) source_name: Option<String>,
    /// Sekcja planu dnia: "warmup" albo "main".
    pub(super) section: String,
    /// Ostatni zalogowany wynik tego ćwiczenia sprzed dziś (tryb skupienia).
    pub(super) previous: Option<PreviousOut>,
}

#[derive(sqlx::FromRow)]
pub(super) struct SchedRow {
    pub(super) assignment_id: Uuid,
    pub(super) assigned_date: NaiveDate,
    pub(super) location_type: String,
    pub(super) location_name: String,
    pub(super) session_type: String,
    pub(super) starts_at_time: Option<String>,
    pub(super) source: String,
    pub(super) confirmation_status: String,
    pub(super) program_id: Option<Uuid>,
    pub(super) program_week_no: Option<i32>,
    pub(super) program_status: Option<String>,
    pub(super) program_visibility: Option<String>,
    pub(super) program_block_status: Option<String>,
    pub(super) plan_id: Uuid,
    pub(super) plan_name: String,
    pub(super) plan_notes: String,
    pub(super) item_id: Option<Uuid>,
    pub(super) exercise_id: Option<Uuid>,
    pub(super) exercise_name: Option<String>,
    pub(super) category: Option<String>,
    pub(super) sets: Option<i32>,
    pub(super) reps: Option<i32>,
    pub(super) load_type: Option<String>,
    pub(super) load_value: Option<f64>,
    pub(super) percent_basis: Option<String>,
    pub(super) record_lift: Option<String>,
    pub(super) source_name: Option<String>,
    pub(super) source_lift: Option<String>,
    pub(super) rest_seconds: Option<i32>,
    pub(super) item_notes: Option<String>,
    pub(super) section: Option<String>,
    pub(super) set_loads: Option<String>,
    pub(super) set_load_types: Option<String>,
    pub(super) set_reps: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct NewSet {
    pub(super) exercise_id: Uuid,
    pub(super) set_index: i32,
    pub(super) reps: i32,
    pub(super) weight_kg: f64,
    pub(super) rpe: Option<f64>,
    #[serde(default)]
    pub(super) rir: Option<f64>,
    pub(super) skipped: Option<bool>,
    pub(super) notes: Option<String>,
    pub(super) confirm_record: Option<bool>,
    #[serde(default)]
    pub(super) success: Option<bool>,
}

#[derive(Deserialize)]
pub(super) struct NewLog {
    pub(super) athlete_id: Option<Uuid>,
    pub(super) date: String,
    pub(super) assignment_id: Option<Uuid>,
    pub(super) wellbeing: Option<i16>,
    pub(super) notes: Option<String>,
    pub(super) client_id: Option<Uuid>,
    #[serde(default)]
    pub(super) title: Option<String>,
    /// true = zapis całego treningu (web): serie spoza body znikają.
    /// false (aplikacja zawodnika, zapis per ćwiczenie i kolejka offline):
    /// podmieniamy tylko serie ćwiczeń obecnych w body, reszta zostaje —
    /// inaczej zapis drugiego ćwiczenia kasował pierwsze.
    #[serde(default)]
    pub(super) replace_all_sets: bool,
    #[serde(flatten, default)]
    pub(super) fields: SessionFields,
    pub(super) sets: Vec<NewSet>,
}

#[derive(Deserialize)]
pub(super) struct SyncBody {
    pub(super) logs: Vec<NewLog>,
}

#[derive(Serialize)]
pub(super) struct Candidate {
    pub(super) lift: String,
    pub(super) weight_kg: f64,
    pub(super) previous_kg: Option<f64>,
    pub(super) log_set_id: Uuid,
}

#[derive(Serialize)]
pub(super) struct LogSetDto {
    pub(super) id: Uuid,
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) set_index: i32,
    pub(super) reps: i32,
    pub(super) weight_kg: f64,
    pub(super) rpe: Option<f64>,
    pub(super) skipped: bool,
    pub(super) success: bool,
    pub(super) notes: String,
}

#[derive(Serialize)]
pub(super) struct CommentDto {
    pub(super) id: Uuid,
    pub(super) author_name: String,
    pub(super) body: String,
    pub(super) created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Serialize)]
pub(super) struct LogDto {
    pub(super) id: Uuid,
    pub(super) athlete_id: Uuid,
    pub(super) date: NaiveDate,
    pub(super) assignment_id: Option<Uuid>,
    pub(super) wellbeing: Option<i16>,
    pub(super) notes: String,
    pub(super) title: String,
    pub(super) location_type: String,
    pub(super) location_label: &'static str,
    pub(super) location_name: String,
    pub(super) session_type: String,
    pub(super) session_type_label: &'static str,
    pub(super) starts_at_time: Option<String>,
    pub(super) sets: Vec<LogSetDto>,
    pub(super) comments: Vec<CommentDto>,
}

#[derive(Serialize)]
pub(super) struct LogWrite {
    pub(super) log: LogDto,
    pub(super) pr_candidates: Vec<Candidate>,
    pub(super) achievements: Vec<Earned>,
}

#[derive(sqlx::FromRow)]
pub(super) struct LogHead {
    pub(super) id: Uuid,
    pub(super) athlete_id: Uuid,
    pub(super) session_date: NaiveDate,
    pub(super) assignment_id: Option<Uuid>,
    pub(super) wellbeing: Option<i16>,
    pub(super) notes: String,
    pub(super) title: String,
    pub(super) location_type: String,
    pub(super) location_name: String,
    pub(super) session_type: String,
    pub(super) starts_at_time: Option<String>,
}

#[derive(sqlx::FromRow)]
pub(super) struct SetRow {
    pub(super) id: Uuid,
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) set_index: i32,
    pub(super) reps: i32,
    pub(super) weight_kg: f64,
    pub(super) rpe: Option<f64>,
    pub(super) skipped: bool,
    pub(super) success: bool,
    pub(super) notes: String,
}

pub(super) async fn schedule(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ScheduleQuery>,
) -> Result<Json<ScheduleOut>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, query.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let today = rules::warsaw_now().date_naive();
    let (req_from, req_to) = match (query.date, query.from, query.to) {
        (Some(date), _, _) => {
            let date = validate::date(&date)?;
            (date, date)
        }
        (_, Some(from), Some(to)) => (validate::date(&from)?, validate::date(&to)?),
        _ => (today, today),
    };
    if req_from > req_to {
        return Err(AppError::validation("Zakres dat jest odwrócony".into()));
    }
    let restrict =
        actor.preview_as.is_some() || query.as_athlete.unwrap_or(false) || !actor.is_staff();
    // Widoczność zawodnika: plany trenera wg plan_visibility, sesje programu
    // wg widoczności programu (+14 dni / cały blok), własne zawsze.
    // Zapytanie idzie na pełny zakres, filtrowanie per sesja poniżej.
    let (vis_from, vis_to) = if restrict {
        let visibility = PlanVisibility::parse(&athlete.plan_visibility)
            .unwrap_or(PlanVisibility::TodayAndTomorrowAfter18);
        rules::visible_range_at_hour(
            visibility,
            rules::warsaw_now(),
            crate::flags::plan_tomorrow_hour(&state).await,
        )
    } else {
        (req_from, req_to)
    };
    let (from, to) = (req_from, req_to);
    // Pusty plan też jest sesją (LEFT JOIN), a zarchiwizowane plany
    // i ćwiczenia znikają, chyba że jawnie poproszono o archiwum.
    let filter = crate::access::ArchiveFilter::resolve(query.archived, query.include_archived);
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        SchedRow,
        r#"select pa.id as assignment_id, pa.assigned_date,
                  pa.location_type, pa.location_name, pa.session_type, pa.starts_at_time,
                  pa.source, pa.confirmation_status,
                  pa.program_id, pa.program_week_no,
                  pr.status as program_status, pr.visibility as program_visibility,
                  pb.status as program_block_status,
                  p.id as plan_id, p.name as plan_name,
                  p.notes as plan_notes, pi.id as item_id, e.id as exercise_id, e.name as exercise_name,
                  e.category, pi.sets, pi.reps, pi.load_type, pi.load_value, pi.percent_basis,
                  e.record_lift, src.name as source_name, src.record_lift as source_lift,
                  pi.rest_seconds, pi.notes as item_notes, pi.section, pi.set_loads, pi.set_load_types, pi.set_reps
           from plan_assignments pa
           left join programs pr on pr.id = pa.program_id
           left join program_blocks pb on pb.id = pa.program_block_id
           join plans p on p.id = pa.plan_id
             and (($4::bool and p.archived_at is null) or ($5::bool and p.archived_at is not null))
           left join plan_items pi on pi.plan_id = p.id
           left join exercises e on e.id = pi.exercise_id
             and (($4::bool and e.archived_at is null) or ($5::bool and e.archived_at is not null))
           left join exercises src on src.id = pi.percent_exercise_id
           where pa.athlete_id = $1 and pa.assigned_date between $2 and $3
             and (($4::bool and pa.archived_at is null) or ($5::bool and pa.archived_at is not null))
           order by pa.assigned_date, pa.starts_at_time, pa.created_at, pi.sort_order"#,
        athlete_id,
        from,
        to,
        filter.show_active,
        filter.show_archived
    )?;
    let prs = current_prs(&state, athlete_id).await?;
    // Poprzedni wynik per ćwiczenie (najlepsza seria z ostatniego dnia
    // przed dziś) — jedno zapytanie zbiorcze, bez N+1.
    let previous_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, NaiveDate, f64, i32, Option<f64>),
        r#"select ls.exercise_id, wl.session_date, ls.weight_kg, ls.reps, ls.rir
           from log_sets ls
           join workout_logs wl on wl.id = ls.log_id
           where wl.athlete_id = $1 and wl.session_date < $2
             and ls.skipped = false and ls.success = true and ls.reps >= 1
           order by wl.session_date desc, ls.weight_kg desc"#,
        athlete_id,
        today
    )?;
    let mut previous_by_exercise: HashMap<Uuid, PreviousOut> = HashMap::new();
    for (exercise_id, date, weight_kg, reps, rir) in previous_rows {
        previous_by_exercise
            .entry(exercise_id)
            .or_insert(PreviousOut {
                date,
                weight_kg,
                reps,
                rir,
            });
    }
    let rows: Vec<SchedRow> = if restrict {
        rows.into_iter()
            .filter(|row| {
                if row.source == "athlete" {
                    return true;
                }
                if row.program_id.is_some() {
                    return crate::programs::session_visible(
                        row.program_status.as_deref().unwrap_or("draft"),
                        row.program_block_status.as_deref(),
                        row.program_visibility.as_deref().unwrap_or("14_days"),
                        row.assigned_date,
                        today,
                    );
                }
                row.assigned_date >= vis_from && row.assigned_date <= vis_to
            })
            .collect()
    } else {
        rows
    };
    let mut sessions: Vec<SessionOut> = Vec::new();
    for row in rows {
        if sessions
            .last()
            .is_none_or(|session| session.assignment_id != row.assignment_id)
        {
            sessions.push(SessionOut {
                assignment_id: row.assignment_id,
                date: row.assigned_date,
                plan_id: row.plan_id,
                plan_name: row.plan_name,
                plan_notes: row.plan_notes,
                location_label: sessions::location_label(&row.location_type),
                location_type: row.location_type,
                location_name: row.location_name,
                session_type_label: sessions::session_type_label(&row.session_type),
                session_type: row.session_type,
                starts_at_time: row.starts_at_time,
                source: row.source,
                confirmation_status: row.confirmation_status,
                program_id: row.program_id,
                program_week_no: row.program_week_no,
                items: Vec::new(),
            });
        }
        let (Some(item_id), Some(exercise_id), Some(exercise_name), Some(category)) = (
            row.item_id,
            row.exercise_id,
            row.exercise_name,
            row.category,
        ) else {
            continue;
        };
        let load_type = row.load_type.unwrap_or_default();
        let load_value = row.load_value.unwrap_or_default();
        let set_loads: Vec<f64> =
            serde_json::from_str(row.set_loads.as_deref().unwrap_or("")).unwrap_or_default();
        let parsed_types: Vec<String> =
            serde_json::from_str(row.set_load_types.as_deref().unwrap_or("")).unwrap_or_default();
        let set_load_types: Vec<String> = if parsed_types.len() == set_loads.len() {
            parsed_types
        } else {
            vec![load_type.clone(); set_loads.len()]
        };
        let set_resolved_kg: Vec<Option<f64>> = set_loads
            .iter()
            .zip(&set_load_types)
            .map(|(value, kind)| {
                resolve_load(
                    kind,
                    *value,
                    row.source_lift.as_deref().or(row.percent_basis.as_deref()),
                    row.record_lift.as_deref(),
                    &prs,
                )
            })
            .collect();
        let resolved = resolve_load(
            &load_type,
            load_value,
            row.source_lift.as_deref().or(row.percent_basis.as_deref()),
            row.record_lift.as_deref(),
            &prs,
        );
        sessions
            .last_mut()
            .expect("sesja istnieje")
            .items
            .push(ItemOut {
                item_id,
                exercise_id,
                exercise_name,
                category,
                sets: row.sets.unwrap_or_default(),
                reps: row.reps.unwrap_or_default(),
                load_type,
                load_value,
                resolved_kg: resolved,
                set_loads,
                set_load_types,
                set_resolved_kg,
                set_reps: serde_json::from_str(row.set_reps.as_deref().unwrap_or(""))
                    .unwrap_or_default(),
                rest_seconds: row.rest_seconds.unwrap_or_default(),
                notes: row.item_notes.unwrap_or_default(),
                source_name: row.source_name,
                section: row.section.unwrap_or_else(|| "main".to_string()),
                previous: previous_by_exercise.get(&exercise_id).cloned(),
            });
    }
    let empty_message = if sessions.is_empty() {
        Some("Brak zajęć")
    } else {
        None
    };
    Ok(Json(ScheduleOut {
        from,
        to,
        empty_message,
        sessions,
    }))
}
