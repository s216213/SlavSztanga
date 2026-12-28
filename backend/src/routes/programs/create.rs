use super::*;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct BlockIn {
    pub(super) kind: String,
    #[serde(default)]
    pub(super) name: Option<String>,
    pub(super) start_week: i32,
    pub(super) end_week: i32,
    #[serde(default)]
    pub(super) goal: Option<String>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct WeekIn {
    pub(super) week_no: i32,
    #[serde(default)]
    pub(super) goal: Option<String>,
    #[serde(default)]
    pub(super) percent_delta: Option<f64>,
    #[serde(default)]
    pub(super) kg_delta: Option<f64>,
    #[serde(default)]
    pub(super) sets_delta: Option<i32>,
    #[serde(default)]
    pub(super) reps_delta: Option<i32>,
    #[serde(default)]
    pub(super) deload_factor: Option<f64>,
    #[serde(default)]
    pub(super) is_test: Option<bool>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct ProgramBody {
    pub(super) name: String,
    pub(super) weeks: i32,
    pub(super) start_date: String,
    #[serde(default)]
    pub(super) athlete_id: Option<Uuid>,
    #[serde(default)]
    pub(super) group_id: Option<Uuid>,
    #[serde(default)]
    pub(super) template_id: Option<Uuid>,
    #[serde(default)]
    pub(super) target_event_id: Option<Uuid>,
    #[serde(default)]
    pub(super) visibility: Option<String>,
    #[serde(default)]
    pub(super) notes: Option<String>,
    #[serde(default)]
    pub(super) blocks: Vec<BlockIn>,
    #[serde(default)]
    pub(super) week_rows: Vec<WeekIn>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct PatchProgramBody {
    #[serde(default)]
    pub(super) name: Option<String>,
    #[serde(default)]
    pub(super) visibility: Option<String>,
    /// null czyści notatki.
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) notes: Option<Option<String>>,
    #[serde(default)]
    pub(super) status: Option<String>,
    /// null czyści zawody docelowe.
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) target_event_id: Option<Option<Uuid>>,
    /// Edycja progresji tygodni (procenty/kg/serie/deload) po utworzeniu.
    #[serde(default)]
    pub(super) week_rows: Option<Vec<WeekIn>>,
}

pub(super) fn validate_program_body(body: &ProgramBody) -> Result<(NaiveDate, String), AppError> {
    if !(1..=52).contains(&body.weeks) {
        return Err(AppError::validation("Program ma od 1 do 52 tygodni".into()));
    }
    let start = validate::date(&body.start_date)?;
    if start.weekday() != Weekday::Mon {
        return Err(AppError::validation(
            "Program musi zaczynać się w poniedziałek".into(),
        ));
    }
    let visibility = body.visibility.as_deref().unwrap_or("14_days");
    if visibility != "14_days" && visibility != "block" {
        return Err(AppError::validation(
            "Widoczność programu: 14_days albo block".into(),
        ));
    }
    for block in &body.blocks {
        if !programs::BLOCK_KINDS.contains(&block.kind.as_str()) {
            return Err(AppError::validation(
                "Rodzaj bloku: akumulacja, intensyfikacja, deload albo start".into(),
            ));
        }
        if block.start_week < 1 || block.end_week < block.start_week || block.end_week > body.weeks
        {
            return Err(AppError::validation(
                "Blok programu musi mieścić się w tygodniach programu".into(),
            ));
        }
    }
    for week in &body.week_rows {
        if week.week_no < 1 || week.week_no > body.weeks {
            return Err(AppError::validation(
                "Tydzień programu poza zakresem programu".into(),
            ));
        }
        WeekProgression {
            percent_delta: week.percent_delta.unwrap_or(0.0),
            kg_delta: week.kg_delta.unwrap_or(0.0),
            sets_delta: week.sets_delta.unwrap_or(0),
            reps_delta: week.reps_delta.unwrap_or(0),
            deload_factor: week.deload_factor,
            is_test: week.is_test.unwrap_or(false),
        }
        .validate()?;
    }
    Ok((start, visibility.to_string()))
}

/// Domyślny układ bloków, gdy kreator ich nie poda: akumulacja →
/// intensyfikacja → deload → start (proporcje zależne od długości).
pub(super) fn default_blocks(weeks: i32) -> Vec<BlockIn> {
    if weeks <= 2 {
        return vec![BlockIn {
            kind: "accumulation".into(),
            name: None,
            start_week: 1,
            end_week: weeks,
            goal: None,
        }];
    }
    let deload_week = weeks - 1;
    let intens_start = (weeks / 2).max(2);
    vec![
        BlockIn {
            kind: "accumulation".into(),
            name: None,
            start_week: 1,
            end_week: intens_start - 1,
            goal: None,
        },
        BlockIn {
            kind: "intensification".into(),
            name: None,
            start_week: intens_start,
            end_week: deload_week - 1,
            goal: None,
        },
        BlockIn {
            kind: "deload".into(),
            name: None,
            start_week: deload_week,
            end_week: deload_week,
            goal: None,
        },
        BlockIn {
            kind: "competition".into(),
            name: None,
            start_week: weeks,
            end_week: weeks,
            goal: None,
        },
    ]
    .into_iter()
    .filter(|block| block.end_week >= block.start_week)
    .collect()
}

pub(super) async fn own_program(
    state: &AppState,
    actor: &crate::auth::Actor,
    id: Uuid,
) -> Result<
    (
        Uuid,
        String,
        i32,
        NaiveDate,
        String,
        String,
        Option<Uuid>,
        Option<Uuid>,
        Option<Uuid>,
    ),
    AppError,
> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (
            Uuid,
            String,
            i32,
            NaiveDate,
            String,
            String,
            Option<Uuid>,
            Option<Uuid>,
            Option<Uuid>
        ),
        r#"select coach_id, name, weeks, start_date, status, visibility,
                  athlete_id, group_id, template_id
           from programs where id = $1"#,
        id
    )?
    .ok_or(AppError::NotFound)?;
    if actor.can_manage_coach(row.0) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

pub(super) async fn create_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<ProgramBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa programu")?;
    let (start, visibility) = validate_program_body(&body)?;
    if let Some(athlete_id) = body.athlete_id {
        require_athlete(&state, &actor, athlete_id).await?;
    }
    if let Some(group_id) = body.group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from groups where id = $1",
            group_id
        )?;
        match owner {
            Some(owner) if actor.can_manage_coach(owner) => {}
            _ => return Err(AppError::NotFound),
        }
    }
    if let Some(template_id) = body.template_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from week_templates where id = $1",
            template_id
        )?;
        match owner {
            Some(owner) if actor.can_manage_coach(owner) => {}
            _ => return Err(AppError::NotFound),
        }
    }
    if let Some(event_id) = body.target_event_id {
        let row: Option<(Uuid, String)> = dbq!(
            fetch_optional,
            pool & state.pool,
            (Uuid, String),
            "select coach_id, kind from events where id = $1 and archived_at is null",
            event_id
        )?;
        match row {
            Some((owner, kind)) if actor.can_manage_coach(owner) && kind == "competition" => {}
            Some(_) => {
                return Err(AppError::validation(
                    "Zawody docelowe muszą być wydarzeniem typu zawody".into(),
                ));
            }
            None => return Err(AppError::NotFound),
        }
    }
    let blocks = if body.blocks.is_empty() {
        default_blocks(body.weeks)
    } else {
        body.blocks
    };
    let notes = validate::notes(body.notes.as_deref().unwrap_or(""))?;
    let mut tx = state.pool.begin().await?;
    let program_id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into programs
           (coach_id, athlete_id, group_id, name, weeks, start_date,
            visibility, template_id, notes, created_by, target_event_id)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11)
           returning id"#,
        actor.id,
        body.athlete_id,
        body.group_id,
        &name,
        body.weeks,
        start,
        &visibility,
        body.template_id,
        &notes,
        actor.id,
        body.target_event_id
    )?;
    let mut block_ids: Vec<(i32, i32, Uuid)> = Vec::new();
    for (index, block) in blocks.iter().enumerate() {
        let block_name = block
            .name
            .as_deref()
            .map(str::trim)
            .filter(|value| !value.is_empty())
            .map(str::to_string)
            .unwrap_or_else(|| programs::block_label(&block.kind).to_string());
        let goal = validate::notes(block.goal.as_deref().unwrap_or(""))?;
        let block_id: Uuid = dbq!(
            scalar_one,
            tx tx,
            r#"insert into program_blocks
               (program_id, kind, name, start_week, end_week, goal, sort_order)
               values ($1, $2, $3, $4, $5, $6, $7) returning id"#,
            program_id,
            &block.kind,
            &block_name,
            block.start_week,
            block.end_week,
            &goal,
            i32::try_from(index).unwrap_or(0)
        )?;
        block_ids.push((block.start_week, block.end_week, block_id));
    }
    // Tygodnie: podane przez kreator albo domyślne (progresja % rośnie
    // w akumulacji/intensyfikacji, deload 0,7, ostatni tydzień sprawdzian).
    let provided: std::collections::HashMap<i32, &WeekIn> = body
        .week_rows
        .iter()
        .map(|week| (week.week_no, week))
        .collect();
    for week_no in 1..=body.weeks {
        let block_id = block_ids
            .iter()
            .find(|(from, to, _)| week_no >= *from && week_no <= *to)
            .map(|(_, _, id)| *id);
        let (goal, progression) = match provided.get(&week_no) {
            Some(week) => (
                validate::notes(week.goal.as_deref().unwrap_or(""))?,
                WeekProgression {
                    percent_delta: week.percent_delta.unwrap_or(0.0),
                    kg_delta: week.kg_delta.unwrap_or(0.0),
                    sets_delta: week.sets_delta.unwrap_or(0),
                    reps_delta: week.reps_delta.unwrap_or(0),
                    deload_factor: week.deload_factor,
                    is_test: week.is_test.unwrap_or(false),
                },
            ),
            None => {
                let kind = blocks
                    .iter()
                    .find(|block| week_no >= block.start_week && week_no <= block.end_week)
                    .map(|block| block.kind.as_str())
                    .unwrap_or("accumulation");
                let progression = match kind {
                    "deload" => WeekProgression {
                        deload_factor: Some(0.7),
                        sets_delta: -1,
                        ..Default::default()
                    },
                    "competition" => WeekProgression {
                        percent_delta: 5.0,
                        is_test: true,
                        ..Default::default()
                    },
                    _ => WeekProgression {
                        // +2,5 pkt proc. co tydzień względem tygodnia 1.
                        percent_delta: f64::from(week_no - 1) * 2.5,
                        ..Default::default()
                    },
                };
                (String::new(), progression)
            }
        };
        dbq!(
            execute,
            tx tx,
            r#"insert into program_weeks
               (program_id, block_id, week_no, goal, percent_delta, kg_delta,
                sets_delta, reps_delta, deload_factor, is_test)
               values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)"#,
            program_id,
            block_id,
            week_no,
            &goal,
            progression.percent_delta,
            progression.kg_delta,
            progression.sets_delta,
            progression.reps_delta,
            progression.deload_factor,
            progression.is_test
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "program",
        Some(program_id),
        json!({"name": name, "weeks": body.weeks, "start_date": start}),
    )
    .await?;
    tx.commit().await?;
    load_program(&state, program_id).await.map(Json)
}
