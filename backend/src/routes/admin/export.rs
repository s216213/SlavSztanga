use super::*;

/// Kompletny eksport platformy: wszystkie dane domenowe poza sekretami
/// (hasła, tokeny odświeżania i urządzeń oraz szyfrogramy haseł
/// tymczasowych nie wychodzą w eksporcie).
pub(super) async fn export(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let users = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            String,
            Option<String>,
            bool,
            bool,
            bool,
            Option<chrono::DateTime<chrono::Utc>>,
            bool
        ),
        r#"select id, login, display_name, role, roles, sex, must_change_password, blocked,
                  has_athlete_profile, archived_at, hidden
           from users order by login"#
    )?;
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Option<Uuid>,
            Option<String>,
            String,
            Option<chrono::NaiveDate>,
            String,
            Option<Uuid>,
            Option<String>,
            Option<f64>
        ),
        r#"select user_id, coach_id, group_id, weight_category, plan_visibility,
                  birth_date, training_days, club_id, slug, target_weight_kg
           from athletes order by user_id"#
    )?;
    let groups = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, Option<Uuid>),
        "select id, coach_id, name, club_id from groups order by name"
    )?;
    let tags = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<chrono::DateTime<chrono::Utc>>),
        "select id, name, archived_at from tags order by name"
    )?;
    let exercises = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            Option<String>,
            Option<String>,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, name, description, category, video_url, record_lift, archived_at
           from exercises order by name"#
    )?;
    let exercise_tags = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid),
        "select exercise_id, tag_id from exercise_tags order by exercise_id, tag_id"
    )?;
    let plans = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            String,
            String,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        "select id, coach_id, name, kind, notes, archived_at from plans order by created_at"
    )?;
    let plan_items = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            i32,
            i32,
            i32,
            String,
            f64,
            Option<String>,
            Option<Uuid>,
            String,
            String,
            String,
            String
        ),
        r#"select id, plan_id, exercise_id, sort_order, sets, reps, load_type, load_value,
                  percent_basis, percent_exercise_id, notes, tempo, complex_key,
                  set_loads
           from plan_items order by plan_id, sort_order"#
    )?;
    let assignments = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            chrono::NaiveDate,
            Option<Uuid>,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, plan_id, athlete_id, assigned_date, group_id, archived_at
           from plan_assignments order by assigned_date"#
    )?;
    let templates = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String),
        "select id, coach_id, name from week_templates order by name"
    )?;
    let template_days = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, i32, Uuid),
        "select template_id, weekday, plan_id from week_template_days order by template_id, weekday"
    )?;
    let logs = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            chrono::NaiveDate,
            Option<Uuid>,
            Option<i16>,
            String
        ),
        r#"select id, athlete_id, session_date, assignment_id, wellbeing, notes
           from workout_logs order by session_date, created_at"#
    )?;
    let log_sets = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            i32,
            i32,
            f64,
            Option<f64>,
            bool,
            bool,
            String
        ),
        r#"select id, log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, success, notes
           from log_sets order by log_id, set_index"#
    )?;
    let comments = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, Uuid, String, chrono::DateTime<chrono::Utc>),
        "select id, log_id, author_id, body, created_at from workout_comments order by created_at"
    )?;
    let records = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            f64,
            chrono::NaiveDate,
            Option<Uuid>,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, athlete_id, lift, weight_kg, achieved_on, log_set_id, archived_at
           from personal_records order by achieved_on"#
    )?;
    let body_weight = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, f64, chrono::NaiveDate),
        "select id, athlete_id, weight_kg, recorded_on from body_weight_entries order by recorded_on"
    )?;
    let attendance = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            chrono::NaiveDate,
            bool,
            bool,
            bool,
            String,
            Option<Uuid>,
            bool
        ),
        r#"select athlete_id, session_date, present, late, excused, note, marked_by, auto
           from attendance order by session_date"#
    )?;
    let achievements = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            String,
            sqlx::types::Json<Value>,
            bool,
            i32,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        r#"select id, name, description, category, rule, active, sort_order, archived_at
           from achievements order by sort_order"#
    )?;
    let earned = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, chrono::DateTime<chrono::Utc>),
        "select athlete_id, achievement_id, earned_at from athlete_achievements order by earned_at"
    )?;
    let notifications = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            String,
            String,
            String,
            Option<String>,
            Option<Uuid>,
            Option<String>,
            Option<chrono::DateTime<chrono::Utc>>,
            chrono::DateTime<chrono::Utc>
        ),
        r#"select id, user_id, kind, title, body, entity_type, entity_id, deep_link,
                  read_at, created_at
           from notifications order by created_at"#
    )?;
    let audit_log = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Option<Uuid>,
            String,
            String,
            Option<Uuid>,
            sqlx::types::Json<Value>,
            chrono::DateTime<chrono::Utc>
        ),
        r#"select id, actor_id, action, entity, entity_id, details, created_at
           from audit_log order by created_at"#
    )?;
    let feature_flags = crate::flags::load_flags(&state).await?;
    let athlete_starts = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            chrono::NaiveDate,
            String,
            Option<String>,
            sqlx::types::Json<Value>,
            Option<f64>,
            sqlx::types::Json<Value>,
            Option<f64>,
            f64,
            Option<f64>,
            Option<f64>,
            Option<i32>,
            String,
            bool,
            Option<Uuid>
        ),
        r#"select id, athlete_id, date, competition_name, category,
                  snatch_attempts, snatch_result_kg, cj_attempts, cj_result_kg,
                  total_kg, sinclair, bodyweight_kg, place, note, historical,
                  created_by
           from athlete_starts order by date, created_at"#
    )?;
    let weigh_ins = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            Uuid,
            Uuid,
            String,
            f64,
            Option<Uuid>,
            chrono::DateTime<chrono::Utc>
        ),
        r#"select id, athlete_id, event_id, checkpoint, bodyweight_kg,
                  created_by, created_at
           from weigh_ins order by created_at"#
    )?;
    let log_count = i64::try_from(logs.len()).unwrap_or(i64::MAX);
    crate::access::audit(&state, actor.id, "export", "platform", None, json!({})).await?;
    let group_map = crate::athlete_groups::load_map(&state.pool).await?;
    let mut export = json!({
        "platform": "SlavSztanga",
        "exported_at": chrono::Utc::now(),
        "log_count": log_count,
        "settings": load_settings(&state).await?,
        "users": users.into_iter().map(|(id, login, display_name, role, roles, sex, must_change_password, blocked, has_athlete_profile, archived_at, hidden)| json!({
            "id": id, "login": login, "display_name": display_name, "role": role, "roles": crate::state::parse_roles(&roles, &role, has_athlete_profile), "sex": sex,
            "must_change_password": must_change_password, "blocked": blocked, "hidden": hidden,
            "has_athlete_profile": has_athlete_profile, "archived": archived_at.is_some(),
            "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "athletes": athletes.into_iter().map(|(user_id, coach_id, group_id, weight_category, plan_visibility, birth_date, training_days, club_id, slug, target_weight_kg)| json!({
            "user_id": user_id, "coach_id": coach_id, "group_id": group_id,
            "club_id": club_id, "slug": slug, "target_weight_kg": target_weight_kg,
            "group_ids": group_map.get(&user_id).map(|groups| groups.iter().map(|(id, _)| *id).collect::<Vec<_>>()).unwrap_or_default(),
            "weight_category": weight_category, "plan_visibility": plan_visibility,
            "birth_date": birth_date, "training_days": training_days
        })).collect::<Vec<_>>(),
        "athlete_groups": group_map.iter().flat_map(|(athlete_id, groups)| groups.iter().map(move |(group_id, _)| json!({
            "athlete_id": athlete_id, "group_id": group_id
        }))).collect::<Vec<_>>(),
        "groups": groups.into_iter().map(|(id, coach_id, name, club_id)| json!({
            "id": id, "coach_id": coach_id, "name": name, "club_id": club_id
        })).collect::<Vec<_>>(),
        "tags": tags.into_iter().map(|(id, name, archived_at)| json!({
            "id": id, "name": name, "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "exercises": exercises.into_iter().map(|(id, name, description, category, video_url, record_lift, archived_at)| json!({
            "id": id, "name": name, "description": description, "category": category,
            "video_url": video_url, "record_lift": record_lift,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "exercise_tags": exercise_tags.into_iter().map(|(exercise_id, tag_id)| json!({
            "exercise_id": exercise_id, "tag_id": tag_id
        })).collect::<Vec<_>>(),
        "plans": plans.into_iter().map(|(id, coach_id, name, kind, notes, archived_at)| json!({
            "id": id, "coach_id": coach_id, "name": name, "kind": kind, "notes": notes,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "plan_items": plan_items.into_iter().map(|(id, plan_id, exercise_id, sort_order, sets, reps, load_type, load_value, percent_basis, percent_exercise_id, notes, tempo, complex_key, set_loads)| json!({
            "id": id, "plan_id": plan_id, "exercise_id": exercise_id, "sort_order": sort_order,
            "sets": sets, "reps": reps, "load_type": load_type, "load_value": load_value,
            "percent_basis": percent_basis, "percent_exercise_id": percent_exercise_id,
            "notes": notes, "tempo": tempo,
            "complex_key": complex_key, "set_loads": set_loads
        })).collect::<Vec<_>>(),
        "plan_assignments": assignments.into_iter().map(|(id, plan_id, athlete_id, assigned_date, group_id, archived_at)| json!({
            "id": id, "plan_id": plan_id, "athlete_id": athlete_id,
            "assigned_date": assigned_date, "group_id": group_id,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "week_templates": templates.into_iter().map(|(id, coach_id, name)| json!({
            "id": id, "coach_id": coach_id, "name": name
        })).collect::<Vec<_>>(),
        "week_template_days": template_days.into_iter().map(|(template_id, weekday, plan_id)| json!({
            "template_id": template_id, "weekday": weekday, "plan_id": plan_id
        })).collect::<Vec<_>>(),
        "workout_logs": logs.into_iter().map(|(id, athlete_id, session_date, assignment_id, wellbeing, notes)| json!({
            "id": id, "athlete_id": athlete_id, "session_date": session_date,
            "assignment_id": assignment_id, "wellbeing": wellbeing, "notes": notes
        })).collect::<Vec<_>>(),
        "log_sets": log_sets.into_iter().map(|(id, log_id, exercise_id, set_index, reps, weight_kg, rpe, skipped, success, notes)| json!({
            "id": id, "log_id": log_id, "exercise_id": exercise_id, "set_index": set_index,
            "reps": reps, "weight_kg": weight_kg, "rpe": rpe, "skipped": skipped,
            "success": success, "notes": notes
        })).collect::<Vec<_>>(),
        "workout_comments": comments.into_iter().map(|(id, log_id, author_id, body, created_at)| json!({
            "id": id, "log_id": log_id, "author_id": author_id, "body": body,
            "created_at": created_at
        })).collect::<Vec<_>>(),
        "personal_records": records.into_iter().map(|(id, athlete_id, lift, weight_kg, achieved_on, log_set_id, archived_at)| json!({
            "id": id, "athlete_id": athlete_id, "lift": lift, "weight_kg": weight_kg,
            "achieved_on": achieved_on, "log_set_id": log_set_id,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "body_weight_entries": body_weight.into_iter().map(|(id, athlete_id, weight_kg, recorded_on)| json!({
            "id": id, "athlete_id": athlete_id, "weight_kg": weight_kg, "recorded_on": recorded_on
        })).collect::<Vec<_>>(),
        "attendance": attendance.into_iter().map(|(athlete_id, session_date, present, late, excused, note, marked_by, auto)| json!({
            "athlete_id": athlete_id, "session_date": session_date, "present": present,
            "late": late, "excused": excused, "note": note, "marked_by": marked_by,
            "auto": auto
        })).collect::<Vec<_>>(),
        "achievements": achievements.into_iter().map(|(id, name, description, category, rule, active, sort_order, archived_at)| json!({
            "id": id, "name": name, "description": description, "category": category,
            "rule": rule.0, "active": active, "sort_order": sort_order,
            "archived": archived_at.is_some(), "archived_at": archived_at
        })).collect::<Vec<_>>(),
        "athlete_achievements": earned.into_iter().map(|(athlete_id, achievement_id, earned_at)| json!({
            "athlete_id": athlete_id, "achievement_id": achievement_id, "earned_at": earned_at
        })).collect::<Vec<_>>(),
        "notifications": notifications.into_iter().map(|(id, user_id, kind, title, body, entity_type, entity_id, deep_link, read_at, created_at)| json!({
            "id": id, "user_id": user_id, "kind": kind, "title": title, "body": body,
            "entity_type": entity_type, "entity_id": entity_id, "deep_link": deep_link,
            "read_at": read_at, "created_at": created_at
        })).collect::<Vec<_>>(),
        "audit_log": audit_log.into_iter().map(|(id, actor_id, action, entity, entity_id, details, created_at)| json!({
            "id": id, "actor_id": actor_id, "action": action, "entity": entity,
            "entity_id": entity_id, "details": details.0, "created_at": created_at
        })).collect::<Vec<_>>(),
    });
    // Nowe tabele dokładamy poza makrem json! (limit rekurencji).
    if let Some(object) = export.as_object_mut() {
        object.insert("feature_flags".into(), Value::Object(feature_flags));
        object.insert(
            "athlete_starts".into(),
            Value::Array(
                athlete_starts
                    .into_iter()
                    .map(
                        |(
                            id,
                            athlete_id,
                            date,
                            competition_name,
                            category,
                            snatch_attempts,
                            snatch_result_kg,
                            cj_attempts,
                            cj_result_kg,
                            total_kg,
                            sinclair,
                            bodyweight_kg,
                            place,
                            note,
                            historical,
                            created_by,
                        )| {
                            json!({
                                "id": id, "athlete_id": athlete_id, "date": date,
                                "competition_name": competition_name, "category": category,
                                "snatch_attempts": snatch_attempts.0,
                                "snatch_result_kg": snatch_result_kg,
                                "cj_attempts": cj_attempts.0, "cj_result_kg": cj_result_kg,
                                "total_kg": total_kg, "sinclair": sinclair,
                                "bodyweight_kg": bodyweight_kg, "place": place,
                                "note": note, "historical": historical,
                                "created_by": created_by
                            })
                        },
                    )
                    .collect(),
            ),
        );
        object.insert(
            "weigh_ins".into(),
            Value::Array(
                weigh_ins
                    .into_iter()
                    .map(
                        |(
                            id,
                            athlete_id,
                            event_id,
                            checkpoint,
                            bodyweight_kg,
                            created_by,
                            created_at,
                        )| {
                            json!({
                                "id": id, "athlete_id": athlete_id, "event_id": event_id,
                                "checkpoint": checkpoint, "bodyweight_kg": bodyweight_kg,
                                "created_by": created_by, "created_at": created_at
                            })
                        },
                    )
                    .collect(),
            ),
        );
        super::export_tables::append_domain_tables(&state, object).await?;
    }
    Ok(Json(export))
}
