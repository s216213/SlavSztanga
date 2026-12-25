//! Zgłoszenia rekordów 2.0: zawodnik zgłasza wynik w jednym z 9
//! oficjalnych bojów (dwubój pochodny bez zgłoszeń), trener akceptuje
//! albo odrzuca. Akceptacja dopiero wtedy wpisuje `personal_records`
//! (historia + dwubój + odznaki + rekord klubu Sinclair). Flaga
//! `record_submissions` wyłącza nowe zgłoszenia i decyzje; lista
//! historyczna zostaje czytelna.

use super::*;

#[derive(sqlx::FromRow)]
struct SubmissionRow {
    id: Uuid,
    athlete_id: Uuid,
    display_name: String,
    lift: String,
    weight_kg: f64,
    achieved_on: NaiveDate,
    note: String,
    status: String,
    submitted_by: Uuid,
    decided_by: Option<Uuid>,
    decision_note: String,
    created_at: chrono::DateTime<chrono::Utc>,
}

const SUBMISSION_SELECT: &str = r#"select rs.id, rs.athlete_id, u.display_name, rs.lift,
       rs.weight_kg, rs.achieved_on, rs.note, rs.status, rs.submitted_by,
       rs.decided_by, rs.decision_note, rs.created_at
from record_submissions rs
join users u on u.id = rs.athlete_id"#;

fn submission_json(row: &SubmissionRow) -> serde_json::Value {
    json!({
        "id": row.id,
        "athlete_id": row.athlete_id,
        "display_name": row.display_name,
        "lift": row.lift,
        "lift_label": crate::club_spec::official_lift_label(&row.lift),
        "weight_kg": row.weight_kg,
        "achieved_on": row.achieved_on,
        "note": row.note,
        "status": row.status,
        "submitted_by": row.submitted_by,
        "decided_by": row.decided_by,
        "decision_note": row.decision_note,
        "created_at": row.created_at,
    })
}

async fn require_flag(state: &AppState) -> Result<(), AppError> {
    if crate::flags::flag_bool(state, "record_submissions").await {
        Ok(())
    } else {
        Err(AppError::FeatureDisabled(
            "Zgłoszenia rekordów są wyłączone".into(),
        ))
    }
}

#[derive(Deserialize)]
pub(super) struct SubmissionBody {
    athlete_id: Option<Uuid>,
    lift: String,
    weight_kg: f64,
    achieved_on: String,
    note: Option<String>,
}

/// POST /records/submissions — zgłoszenie własnego rekordu
/// (personel może zgłosić za swojego zawodnika).
pub(super) async fn create_submission(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<SubmissionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_flag(&state).await?;
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let athlete_id = resolve_athlete(&state, &actor, body.athlete_id).await?;
    let athlete = require_athlete(&state, &actor, athlete_id).await?;
    let lift = validate::lift_name(&body.lift)?;
    if !crate::club_spec::submittable_lift(&lift) {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu — zgłoś rwanie albo podrzut".into(),
        ));
    }
    let weight = validate::kg(body.weight_kg, "Rekord")?;
    if weight <= 0.0 {
        return Err(AppError::validation(
            "Rekord musi być większy od zera".into(),
        ));
    }
    let date = validate::date(&body.achieved_on)?;
    if date > rules::warsaw_now().date_naive() {
        return Err(AppError::validation(
            "Data rekordu nie może być z przyszłości".into(),
        ));
    }
    let note = notes(body.note.as_deref().unwrap_or(""))?;
    // Duplikat oczekującego zgłoszenia tego samego wyniku = konflikt,
    // żeby podwójne kliknięcie nie tworzyło dwóch decyzji.
    let duplicate: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        r#"select count(*) from record_submissions
           where athlete_id = $1 and lift = $2 and weight_kg = $3
             and achieved_on = $4 and status = 'pending'"#,
        athlete_id,
        &lift,
        rules::round2(weight),
        date
    )?;
    if duplicate > 0 {
        return Err(AppError::conflict(
            "Takie zgłoszenie rekordu już czeka na decyzję trenera".into(),
        ));
    }
    let id = Uuid::new_v4();
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into record_submissions
           (id, athlete_id, lift, weight_kg, achieved_on, note, submitted_by)
           values ($1, $2, $3, $4, $5, $6, $7)"#,
        id,
        athlete_id,
        &lift,
        rules::round2(weight),
        date,
        &note,
        actor.id
    )?;
    crate::access::audit(
        &state,
        actor.id,
        "create",
        "record_submission",
        Some(id),
        json!({"athlete_id": athlete_id, "lift": lift, "weight_kg": weight}),
    )
    .await?;
    // Powiadomienie trenera zawodnika (nie do siebie).
    if athlete.coach_id != actor.id {
        let label = crate::club_spec::official_lift_label(&lift).unwrap_or(&lift);
        let _ = notify::deliver_from(
            &state,
            athlete.coach_id,
            "record_submission",
            "Zgłoszenie rekordu",
            &format!(
                "{} zgłasza rekord: {} {} kg ({}). Zaakceptuj albo odrzuć w rekordach.",
                athlete.display_name,
                label,
                rules::round2(weight),
                date.format("%d.%m.%Y")
            ),
            Some(notify::EntityRef::athlete(athlete_id)),
            Some(athlete_id),
        )
        .await;
    }
    let row = load_submission(&state, id).await?;
    Ok(Json(json!({ "submission": submission_json(&row) })))
}

async fn load_submission(state: &AppState, id: Uuid) -> Result<SubmissionRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        SubmissionRow,
        &format!("{SUBMISSION_SELECT} where rs.id = $1"),
        id
    )?
    .ok_or(AppError::NotFound)
}

#[derive(Deserialize)]
pub(super) struct SubmissionQuery {
    athlete_id: Option<Uuid>,
    status: Option<String>,
}

/// GET /records/submissions — zawodnik widzi swoje, personel swoich
/// zawodników (superadmin wszystkich); filtr statusu opcjonalny.
pub(super) async fn list_submissions(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Query(query): Query<SubmissionQuery>,
) -> Result<Json<serde_json::Value>, AppError> {
    let status = match query.status.as_deref().map(str::trim) {
        None | Some("") => None,
        Some(value @ ("pending" | "accepted" | "rejected")) => Some(value.to_string()),
        Some(_) => {
            return Err(AppError::validation(
                "Status zgłoszenia: pending, accepted albo rejected".into(),
            ));
        }
    };
    let rows = if let Some(athlete_id) = query.athlete_id.or(actor.preview_as) {
        require_athlete(&state, &actor, athlete_id).await?;
        dbq!(
            fetch_all,
            pool & state.pool,
            SubmissionRow,
            &format!(
                "{SUBMISSION_SELECT} where rs.athlete_id = $1
                   and ($2::text is null or rs.status = $2)
                 order by rs.created_at desc limit 100"
            ),
            athlete_id,
            status
        )?
    } else if actor.is_staff() {
        dbq!(
            fetch_all,
            pool & state.pool,
            SubmissionRow,
            &format!(
                "{SUBMISSION_SELECT}
                 join athletes a on a.user_id = rs.athlete_id
                 where ($1::bool or a.coach_id = $2
                        or exists (select 1 from club_members cm
                                   where cm.user_id = $2
                                     and cm.club_role = 'club_admin'
                                     and cm.club_id = a.club_id))
                   and ($3::text is null or rs.status = $3)
                 order by rs.created_at desc limit 100"
            ),
            actor.is_superadmin(),
            actor.id,
            status
        )?
    } else {
        dbq!(
            fetch_all,
            pool & state.pool,
            SubmissionRow,
            &format!(
                "{SUBMISSION_SELECT} where rs.athlete_id = $1
                   and ($2::text is null or rs.status = $2)
                 order by rs.created_at desc limit 100"
            ),
            actor.id,
            status
        )?
    };
    Ok(Json(json!({
        "submissions": rows.iter().map(submission_json).collect::<Vec<_>>(),
        "official_lifts": crate::club_spec::OFFICIAL_LIFTS
            .iter()
            .map(|(key, label)| json!({
                "lift": key,
                "label": label,
                "submittable": crate::club_spec::submittable_lift(key),
            }))
            .collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
pub(super) struct DecisionBody {
    decision: String,
    note: Option<String>,
}

/// POST /records/submissions/{id}/decision — akceptacja/odrzucenie
/// przez personel zawodnika. Akceptacja wpisuje rekord w tej samej
/// transakcji co decyzję (brak stanu „zaakceptowane bez rekordu”).
pub(super) async fn decide_submission(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<DecisionBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_flag(&state).await?;
    crate::access::require_staff(&actor)?;
    if actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let accepted = match body.decision.trim() {
        "accepted" | "accept" => true,
        "rejected" | "reject" => false,
        _ => {
            return Err(AppError::validation(
                "Decyzja: accepted albo rejected".into(),
            ));
        }
    };
    let row = load_submission(&state, id).await?;
    require_athlete(&state, &actor, row.athlete_id).await?;
    if row.status != "pending" {
        return Err(AppError::conflict(
            "To zgłoszenie ma już decyzję trenera".into(),
        ));
    }
    let decision_note = notes(body.note.as_deref().unwrap_or(""))?;
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        r#"update record_submissions
           set status = $2, decided_by = $3, decided_at = now(),
               decision_note = $4, updated_at = now()
           where id = $1 and status = 'pending'"#,
        id,
        if accepted { "accepted" } else { "rejected" },
        actor.id,
        &decision_note
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::conflict(
            "To zgłoszenie ma już decyzję trenera".into(),
        ));
    }
    let mut is_pr = false;
    if accepted {
        is_pr = records::insert_history(
            &mut tx,
            row.athlete_id,
            &row.lift,
            row.weight_kg,
            row.achieved_on,
        )
        .await?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        if accepted { "accept" } else { "reject" },
        "record_submission",
        Some(id),
        json!({"athlete_id": row.athlete_id, "lift": row.lift, "is_pr": is_pr}),
    )
    .await?;
    tx.commit().await?;

    let mut achievements = Vec::new();
    if accepted {
        achievements = notify::evaluate(&state, row.athlete_id)
            .await
            .unwrap_or_default();
        if is_pr && matches!(row.lift.as_str(), "snatch" | "clean_and_jerk") {
            club_record_check_logged(&state, row.athlete_id).await;
        }
    }
    if row.athlete_id != actor.id {
        let label = crate::club_spec::official_lift_label(&row.lift).unwrap_or(&row.lift);
        let _ = notify::deliver(
            &state,
            row.athlete_id,
            "record_submission_decision",
            if accepted {
                "Rekord zaakceptowany"
            } else {
                "Zgłoszenie rekordu odrzucone"
            },
            &format!(
                "{} {} kg: {}.{}",
                label,
                row.weight_kg,
                if accepted {
                    "trener zaakceptował zgłoszenie"
                } else {
                    "trener odrzucił zgłoszenie"
                },
                if decision_note.is_empty() {
                    String::new()
                } else {
                    format!(" Notatka: {decision_note}")
                }
            ),
            Some(notify::EntityRef::athlete(row.athlete_id)),
        )
        .await;
    }
    let row = load_submission(&state, id).await?;
    Ok(Json(json!({
        "submission": submission_json(&row),
        "is_pr": is_pr,
        "achievements": achievements,
    })))
}
