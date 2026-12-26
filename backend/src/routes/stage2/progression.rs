use super::*;

#[derive(Debug, Clone, Serialize, sqlx::FromRow)]
pub(super) struct ProposalRow {
    pub(super) id: Uuid,
    pub(super) coach_id: Uuid,
    pub(super) athlete_id: Uuid,
    pub(super) athlete_name: String,
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) current_kg: f64,
    pub(super) proposed_kg: f64,
    pub(super) delta_kg: f64,
    pub(super) delta_percent: f64,
    pub(super) direction: String,
    pub(super) rationale: String,
    pub(super) success_sets: i32,
    pub(super) failed_sets: i32,
    pub(super) success_rate: f64,
    pub(super) based_from: NaiveDate,
    pub(super) based_to: NaiveDate,
    pub(super) status: String,
    pub(super) applied_assignments: i32,
    pub(super) created_at: DateTime<Utc>,
    pub(super) decided_at: Option<DateTime<Utc>>,
}

pub(super) const PROPOSAL_SELECT: &str = r#"select p.id, p.coach_id, p.athlete_id,
       u.display_name as athlete_name, p.exercise_id, e.name as exercise_name,
       p.current_kg, p.proposed_kg, p.delta_kg, p.delta_percent, p.direction,
       p.rationale, p.success_sets, p.failed_sets, p.success_rate,
       p.based_from, p.based_to, p.status, p.applied_assignments,
       p.created_at, p.decided_at
   from progression_proposals p
   join users u on u.id = p.athlete_id
   join exercises e on e.id = p.exercise_id"#;

pub(super) async fn scoped_athlete_ids(
    state: &AppState,
    actor: &Actor,
    only: Option<Uuid>,
) -> Result<Vec<(Uuid, Uuid)>, AppError> {
    // (athlete_id, coach_id)
    if let Some(athlete_id) = only {
        let athlete = access::require_athlete(state, actor, athlete_id).await?;
        return Ok(vec![(athlete.user_id, athlete.coach_id)]);
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        r#"select a.user_id, a.coach_id from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null and (u.hidden = false or $1::bool)
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by u.display_name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(rows)
}

#[derive(Deserialize, Default)]
pub(super) struct GenerateBody {
    pub(super) athlete_id: Option<Uuid>,
}

pub(super) async fn generate_progression(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<GenerateBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    access::require_staff(&actor)?;
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let athletes = scoped_athlete_ids(&state, &actor, body.athlete_id).await?;
    let today = rules::warsaw_now().date_naive();
    let from = today - chrono::Duration::days(13);
    let mut created = 0_i64;
    let mut updated = 0_i64;
    for (athlete_id, coach_id) in &athletes {
        let rows = dbq!(
            fetch_all,
            pool & state.pool,
            (Uuid, String, f64, i32, bool, Option<f64>),
            r#"select s.exercise_id, e.name, s.weight_kg, s.reps, s.success, s.rpe
               from log_sets s
               join workout_logs l on l.id = s.log_id
               join exercises e on e.id = s.exercise_id
               where l.athlete_id = $1 and l.session_date >= $2 and l.session_date <= $3
                 and not s.skipped and s.weight_kg > 0 and s.reps >= 1
               order by e.name, l.session_date, s.set_index"#,
            athlete_id,
            from,
            today
        )?;
        let mut by_exercise: BTreeMap<Uuid, (String, Vec<LoggedSet>)> = BTreeMap::new();
        for (exercise_id, name, kg, reps, success, rpe) in rows {
            by_exercise
                .entry(exercise_id)
                .or_insert_with(|| (name, Vec::new()))
                .1
                .push(LoggedSet {
                    weight_kg: kg,
                    reps,
                    success,
                    rpe,
                });
        }
        for (exercise_id, (name, sets)) in by_exercise {
            let Some(decision) = stage2::progression_decision(&name, &sets) else {
                continue;
            };
            // Nie wskrzeszaj tej samej propozycji po decyzji trenera
            // w bieżącym oknie analizy.
            let decided_same: i64 = dbq!(
                scalar_one,
                pool & state.pool,
                r#"select count(*) from progression_proposals
                   where athlete_id = $1 and exercise_id = $2 and status <> 'pending'
                     and based_from >= $3 and current_kg = $4 and proposed_kg = $5"#,
                athlete_id,
                exercise_id,
                from,
                decision.current_kg,
                decision.proposed_kg
            )?;
            if decided_same > 0 {
                continue;
            }
            let pending: Option<Uuid> = dbq!(
                scalar_opt,
                pool & state.pool,
                r#"select id from progression_proposals
                   where athlete_id = $1 and exercise_id = $2 and status = 'pending'"#,
                athlete_id,
                exercise_id
            )?;
            if let Some(proposal_id) = pending {
                dbq!(
                    execute,
                    pool & state.pool,
                    r#"update progression_proposals set coach_id = $2, current_kg = $3,
                           proposed_kg = $4, delta_kg = $5, delta_percent = $6,
                           direction = $7, rationale = $8, success_sets = $9,
                           failed_sets = $10, success_rate = $11, based_from = $12,
                           based_to = $13, updated_at = now()
                       where id = $1"#,
                    proposal_id,
                    coach_id,
                    decision.current_kg,
                    decision.proposed_kg,
                    decision.delta_kg,
                    decision.delta_percent,
                    decision.direction,
                    &decision.rationale,
                    decision.success_sets,
                    decision.failed_sets,
                    decision.success_rate,
                    from,
                    today
                )?;
                updated += 1;
            } else {
                let proposal_id = Uuid::new_v4();
                dbq!(
                    execute,
                    pool & state.pool,
                    r#"insert into progression_proposals
                           (id, coach_id, athlete_id, exercise_id, current_kg, proposed_kg,
                            delta_kg, delta_percent, direction, rationale, success_sets,
                            failed_sets, success_rate, based_from, based_to)
                       values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15)"#,
                    proposal_id,
                    coach_id,
                    athlete_id,
                    exercise_id,
                    decision.current_kg,
                    decision.proposed_kg,
                    decision.delta_kg,
                    decision.delta_percent,
                    decision.direction,
                    &decision.rationale,
                    decision.success_sets,
                    decision.failed_sets,
                    decision.success_rate,
                    from,
                    today
                )?;
                access::audit(
                    &state,
                    actor.id,
                    "generate",
                    "progression_proposal",
                    Some(proposal_id),
                    json!({
                        "athlete_id": athlete_id,
                        "exercise_id": exercise_id,
                        "direction": decision.direction,
                        "current_kg": decision.current_kg,
                        "proposed_kg": decision.proposed_kg,
                    }),
                )
                .await?;
                created += 1;
            }
        }
    }
    Ok(Json(json!({
        "created": created,
        "updated": updated,
        "based_from": from,
        "based_to": today,
        "note": "Propozycje nie zmieniają planu — dopiero akceptacja trenera stosuje ciężar w przypisaniach na najbliższe 7 dni.",
    })))
}

#[derive(Deserialize)]
pub(super) struct ProposalQuery {
    pub(super) status: Option<String>,
    pub(super) athlete_id: Option<Uuid>,
}

pub(super) async fn list_proposals(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<ProposalQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let status = query.status.as_deref().unwrap_or("pending");
    if !["pending", "accepted", "rejected", "all"].contains(&status) {
        return Err(AppError::validation("Nieznany status propozycji".into()));
    }
    let staff = actor.is_staff() && actor.preview_as.is_none();
    let athlete_filter = if staff {
        query.athlete_id
    } else {
        Some(actor.effective_id())
    };
    if let Some(athlete_id) = athlete_filter {
        access::require_athlete(&state, &actor, athlete_id).await?;
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ProposalRow,
        &format!(
            "{PROPOSAL_SELECT}
             where ($1 = 'all' or p.status = $1)
               and ($2::bool or p.coach_id = $3 or exists (select 1 from club_members cm join club_members mine on mine.club_id = cm.club_id and mine.user_id = $3 and mine.club_role = 'club_admin' where cm.user_id = p.coach_id))
               and ($4::uuid is null or p.athlete_id = $4)
             order by p.created_at desc limit 200"
        ),
        status,
        actor.is_superadmin() || !staff,
        actor.id,
        athlete_filter
    )?;
    Ok(Json(json!({"proposals": rows})))
}

pub(super) async fn load_proposal(state: &AppState, id: Uuid) -> Result<ProposalRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        ProposalRow,
        &format!("{PROPOSAL_SELECT} where p.id = $1"),
        id
    )?
    .ok_or(AppError::NotFound)
}

pub(super) fn require_proposal_coach(
    actor: &Actor,
    proposal: &ProposalRow,
) -> Result<(), AppError> {
    if actor.preview_as.is_some() || !actor.is_staff() {
        return Err(AppError::Forbidden);
    }
    if actor.can_manage_coach(proposal.coach_id) {
        Ok(())
    } else {
        Err(AppError::NotFound)
    }
}
