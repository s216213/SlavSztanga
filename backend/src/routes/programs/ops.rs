use super::*;

#[derive(Deserialize)]
pub(super) struct ShiftWeekBody {
    /// Pierwszy tydzień przesuwany (ten i wszystkie późniejsze).
    pub(super) from_week: i32,
    /// Przesunięcie w tygodniach: +1 albo −1 (dozwolone −4..4 bez 0).
    pub(super) shift_weeks: i32,
}

/// Operacja zbiorcza: przesuń tydzień programu (i późniejsze) o N tygodni.
pub(super) async fn shift_week(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ShiftWeekBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    if body.from_week < 1 || body.shift_weeks == 0 || !(-4..=4).contains(&body.shift_weeks) {
        return Err(AppError::validation(
            "Przesunięcie tygodnia: od tygodnia ≥1 o −4..+4 tygodni (bez zera)".into(),
        ));
    }
    let days = i64::from(body.shift_weeks) * 7;
    let mut tx = state.pool.begin().await?;
    // Daty przypisań przesuwamy w SQL zależnie od dialektu przez parametr dni:
    // PostgreSQL i SQLite wspierają assigned_date + $n::int przez cast daty
    // tylko w PG; bezpiecznie robimy to w Rust per wiersz.
    let rows = dbq!(
        fetch_all,
        tx tx,
        (Uuid, NaiveDate),
        r#"select id, assigned_date from plan_assignments
           where program_id = $1 and program_week_no >= $2 and archived_at is null"#,
        id,
        body.from_week
    )?;
    let mut moved = 0_i64;
    for (assignment_id, date) in rows {
        dbq!(
            execute,
            tx tx,
            "update plan_assignments set assigned_date = $2 where id = $1",
            assignment_id,
            date + Duration::days(days)
        )?;
        moved += 1;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "shift_week",
        "program",
        Some(id),
        json!({"from_week": body.from_week, "shift_weeks": body.shift_weeks, "moved": moved}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "moved": moved})))
}

#[derive(Deserialize)]
pub(super) struct CancelBlockBody {
    pub(super) block_id: Uuid,
}

/// Operacja zbiorcza: anuluj przyszły blok (przypisania od dziś archiwizowane,
/// historia zostaje; blok oznaczony jako anulowany i ukryty dla zawodnika).
pub(super) async fn cancel_block(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<CancelBlockBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    let today = rules::warsaw_now().date_naive();
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        "update program_blocks set status = 'cancelled' where id = $1 and program_id = $2",
        body.block_id,
        id
    )?
    .rows_affected();
    if updated == 0 {
        return Err(AppError::NotFound);
    }
    let archived = dbq!(
        execute,
        tx tx,
        r#"update plan_assignments set archived_at = now()
           where program_id = $1 and program_block_id = $2
             and assigned_date >= $3 and archived_at is null"#,
        id,
        body.block_id,
        today
    )?
    .rows_affected();
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "cancel_block",
        "program",
        Some(id),
        json!({"block_id": body.block_id, "archived": archived}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "archived": archived})))
}

#[derive(Deserialize)]
pub(super) struct ChangeLocationBody {
    pub(super) session_type: String,
    #[serde(flatten)]
    pub(super) fields: sessions::SessionFields,
}

/// Operacja zbiorcza: zmień miejsce wszystkich sesji danego typu w programie
/// (np. wszystkie dodatkowe z siłowni A na siłownię B).
pub(super) async fn change_location(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ChangeLocationBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    own_program(&state, &actor, id).await?;
    if !sessions::SESSION_TYPES.contains(&body.session_type.as_str()) {
        return Err(AppError::validation("Nieznany typ sesji".into()));
    }
    let meta = sessions::validate(&body.fields)?;
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        r#"update plan_assignments
           set location_type = $3, location_name = $4,
               starts_at_time = coalesce($5, starts_at_time)
           where program_id = $1 and session_type = $2 and archived_at is null"#,
        id,
        &body.session_type,
        &meta.location_type,
        &meta.location_name,
        &meta.starts_at_time
    )?
    .rows_affected();
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "change_location",
        "program",
        Some(id),
        json!({
            "session_type": body.session_type,
            "location_type": meta.location_type,
            "updated": updated,
        }),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true, "updated": updated})))
}

/// Realizacja programu dla trenera: per tydzień wykonane / pominięte
/// (przeszłe bez wpisu) / dodatkowe (własne sesje zawodnika w zakresie).
pub(super) async fn realization(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    let (_, name, weeks, start_date, status, _, athlete_id, group_id, _) =
        own_program(&state, &actor, id).await?;
    let today = rules::warsaw_now().date_naive();
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (i32, i64, i64, i64),
        r#"select pa.program_week_no, count(*),
                  sum(case when exists(select 1 from workout_logs wl where wl.assignment_id = pa.id)
                           then 1 else 0 end),
                  sum(case when pa.assigned_date < $2
                            and not exists(select 1 from workout_logs wl where wl.assignment_id = pa.id)
                           then 1 else 0 end)
           from plan_assignments pa
           where pa.program_id = $1 and pa.archived_at is null
             and pa.program_week_no is not null
           group by pa.program_week_no order by pa.program_week_no"#,
        id,
        today
    )?;
    // Sesje dodatkowe: własne treningi zawodników programu w jego zakresie.
    let end_date = start_date + Duration::days(i64::from(weeks) * 7 - 1);
    let extra: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           where pa.source = 'athlete' and pa.archived_at is null
             and pa.assigned_date between $1 and $2
             and (($3::uuid is not null and pa.athlete_id = $3)
                  or ($4::uuid is not null and (a.group_id = $4
                      or exists (select 1 from athlete_groups ag
                                 where ag.athlete_id = a.user_id and ag.group_id = $4))))"#,
        start_date,
        end_date,
        athlete_id,
        group_id
    )?;
    let mut done_total = 0_i64;
    let mut missed_total = 0_i64;
    let mut planned_total = 0_i64;
    let week_rows: Vec<serde_json::Value> = (1..=weeks)
        .map(|week_no| {
            let (planned, done, missed) = rows
                .iter()
                .find(|(no, _, _, _)| *no == week_no)
                .map(|(_, planned, done, missed)| (*planned, *done, *missed))
                .unwrap_or((0, 0, 0));
            planned_total += planned;
            done_total += done;
            missed_total += missed;
            json!({
                "week_no": week_no,
                "week_start": start_date + Duration::days(i64::from(week_no - 1) * 7),
                "planned": planned,
                "done": done,
                "missed": missed,
                "upcoming": planned - done - missed,
            })
        })
        .collect();
    Ok(Json(json!({
        "program_id": id,
        "name": name,
        "status": status,
        "weeks": weeks,
        "start_date": start_date,
        "end_date": end_date,
        "planned": planned_total,
        "done": done_total,
        "missed": missed_total,
        "extra_sessions": extra,
        "completion_percent": if planned_total > 0 {
            (done_total as f64 * 100.0 / planned_total as f64).round()
        } else { 0.0 },
        "week_rows": week_rows,
    })))
}

#[derive(Deserialize)]
pub(super) struct MyProgramQuery {
    pub(super) athlete_id: Option<Uuid>,
}

/// Karta bieżącego programu zawodnika: blok, tydzień, cel i odliczanie
/// do sprawdzianu/zawodów — tylko opublikowane bloki, wg widoczności.
pub(super) async fn my_current_program(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<MyProgramQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = if actor.is_staff() && actor.preview_as.is_none() {
        match query.athlete_id {
            Some(id) => {
                require_athlete(&state, &actor, id).await?;
                id
            }
            None => actor.id,
        }
    } else {
        actor.preview_as.unwrap_or(actor.id)
    };
    let today = rules::warsaw_now().date_naive();
    let candidates = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, i32, NaiveDate, String),
        r#"select p.id, p.name, p.weeks, p.start_date, p.visibility
           from programs p
           join athletes a on a.user_id = $1
           where p.status = 'published'
             and (p.athlete_id = $1 or (p.group_id is not null and (p.group_id = a.group_id
                  or exists (select 1 from athlete_groups ag
                             where ag.athlete_id = a.user_id and ag.group_id = p.group_id))))
             and p.start_date <= $2
           order by p.start_date desc limit 10"#,
        athlete_id,
        today
    )?;
    let program = candidates.into_iter().find(|(_, _, weeks, start_date, _)| {
        *start_date + Duration::days(i64::from(*weeks) * 7) > today
    });
    let Some((program_id, name, weeks, start_date, visibility)) = program else {
        return Ok(Json(json!({"program": null})));
    };
    let current_week = programs::week_no_for(start_date, today).unwrap_or(1);
    let block = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String, String, i32, i32, String, String),
        r#"select id, kind, name, start_week, end_week, goal, status
           from program_blocks
           where program_id = $1 and start_week <= $2 and end_week >= $2
           order by sort_order limit 1"#,
        program_id,
        current_week
    )?;
    let week_goal: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select goal from program_weeks where program_id = $1 and week_no = $2",
        program_id,
        current_week
    )?;
    // Najbliższy sprawdzian (tydzień is_test). Sama data odliczania jest
    // widoczna także przed publikacją bloku startowego — szczegóły planu
    // pozostają ukryte wg widoczności programu.
    let test_week: Option<i32> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select pw.week_no from program_weeks pw
           left join program_blocks pb on pb.id = pw.block_id
           where pw.program_id = $1 and pw.is_test and pw.week_no >= $2
             and (pb.id is null or pb.status != 'cancelled')
           order by pw.week_no limit 1"#,
        program_id,
        current_week
    )?
    .flatten();
    let test_date = test_week.map(|week_no| {
        // Sprawdzian zwykle w piątek tygodnia testowego.
        start_date + Duration::days(i64::from(week_no - 1) * 7 + 4)
    });
    let block_visible = block
        .as_ref()
        .is_some_and(|(_, _, _, _, _, _, status)| status == "published");
    Ok(Json(json!({
        "program": {
            "id": program_id,
            "name": name,
            "weeks": weeks,
            "start_date": start_date,
            "end_date": start_date + Duration::days(i64::from(weeks) * 7 - 1),
            "visibility": visibility,
            "current_week": current_week,
            "week_goal": week_goal.unwrap_or_default(),
            "block": if block_visible {
                block.map(|(block_id, kind, block_name, start_week, end_week, goal, _)| json!({
                    "id": block_id,
                    "kind": kind,
                    "kind_label": programs::block_label(&kind),
                    "name": block_name,
                    "start_week": start_week,
                    "end_week": end_week,
                    "goal": goal,
                }))
            } else {
                None
            },
            "next_test_date": test_date,
            "days_to_test": test_date.map(|date| (date - today).num_days()),
        }
    })))
}
