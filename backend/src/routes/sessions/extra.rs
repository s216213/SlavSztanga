use super::*;
use std::collections::HashMap;

/// Treningi dodatkowe/własne zawodników dla trenera — poza planami.
/// Zwraca ćwiczenia z planu sesji oraz wykonane serie z dziennika.
pub(super) async fn extra_sessions(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_staff(&actor)?;
    #[derive(sqlx::FromRow)]
    struct Row {
        id: Uuid,
        athlete_id: Uuid,
        display_name: String,
        assigned_date: NaiveDate,
        plan_id: Uuid,
        plan_name: String,
        location_type: String,
        location_name: String,
        session_type: String,
        starts_at_time: Option<String>,
        confirmation_status: String,
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        Row,
        r#"select pa.id, pa.athlete_id, u.display_name, pa.assigned_date,
                  pa.plan_id, p.name as plan_name, pa.location_type, pa.location_name,
                  pa.session_type, pa.starts_at_time, pa.confirmation_status
           from plan_assignments pa
           join athletes a on a.user_id = pa.athlete_id
           join users u on u.id = pa.athlete_id
           join plans p on p.id = pa.plan_id
           where pa.source = 'athlete' and pa.archived_at is null and u.hidden = false
             and ($1::bool or a.coach_id = $2 or exists (select 1 from club_members cm where cm.user_id = $2 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by pa.assigned_date desc, pa.starts_at_time desc, pa.created_at desc
           limit 200"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut items: HashMap<Uuid, Vec<serde_json::Value>> = HashMap::new();
    let mut performed: HashMap<Uuid, Vec<serde_json::Value>> = HashMap::new();
    for row in &rows {
        let planned = dbq!(
            fetch_all,
            pool & state.pool,
            (String, i32, i32, String, f64, String),
            r#"select e.name, i.sets, i.reps, i.load_type, i.load_value, i.notes
               from plan_items i join exercises e on e.id = i.exercise_id
               where i.plan_id = $1 order by i.sort_order"#,
            row.plan_id
        )?;
        items.insert(
            row.id,
            planned
                .into_iter()
                .map(|(name, sets, reps, load_type, load_value, notes)| {
                    json!({
                        "exercise_name": name, "sets": sets, "reps": reps,
                        "load_type": load_type, "load_value": load_value, "notes": notes,
                    })
                })
                .collect(),
        );
        let done = dbq!(
            fetch_all,
            pool & state.pool,
            (String, i32, i32, f64, bool, bool),
            r#"select e.name, s.set_index, s.reps, s.weight_kg, s.skipped, s.success
               from workout_logs wl join log_sets s on s.log_id = wl.id
               join exercises e on e.id = s.exercise_id
               where wl.assignment_id = $1 order by s.set_index"#,
            row.id
        )?;
        performed.insert(
            row.id,
            done.into_iter()
                .map(|(name, set_index, reps, weight_kg, skipped, success)| {
                    json!({
                        "exercise_name": name, "set_index": set_index, "reps": reps,
                        "weight_kg": weight_kg, "skipped": skipped, "success": success,
                    })
                })
                .collect(),
        );
    }
    Ok(Json(json!({"sessions": rows.into_iter().map(|row| json!({
        "assignment_id": row.id, "athlete_id": row.athlete_id,
        "display_name": row.display_name, "date": row.assigned_date,
        "plan_name": row.plan_name, "location_type": row.location_type,
        "location_label": sessions::location_label(&row.location_type),
        "location_name": row.location_name, "session_type": row.session_type,
        "session_type_label": sessions::session_type_label(&row.session_type),
        "starts_at_time": row.starts_at_time,
        "confirmation_status": row.confirmation_status,
        "exercises": items.remove(&row.id).unwrap_or_default(),
        "performed_sets": performed.remove(&row.id).unwrap_or_default(),
    })).collect::<Vec<_>>()})))
}
