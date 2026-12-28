use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::AppState;
use crate::{notify, records, validate};
use axum::{
    Json, Router,
    extract::{Path, State},
    routing::{get, patch},
};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/record-submissions", get(list).post(create))
        .route("/record-submissions/{id}", patch(review))
}

/// Lista: zawodnik własne, trener tylko podopiecznych (i zawodników
/// klubu jako admin klubu), superadmin wszystkie. Ukryte konto widzi
/// tylko superadmin i samo siebie.
async fn list(State(state): State<AppState>, Ready(actor): Ready) -> Result<Json<Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, f64, chrono::NaiveDate, String),
        r#"select rs.id, rs.athlete_id, rs.lift, rs.weight_kg, rs.achieved_on, rs.status
           from record_submissions rs
           join users u on u.id = rs.athlete_id
           join athletes a on a.user_id = rs.athlete_id
           where (u.hidden = false or $3::bool or rs.athlete_id = $2)
             and u.blocked = false and u.archived_at is null
             and (rs.athlete_id = $2
                  or ($1::bool and ($3::bool or a.coach_id = $4
                      or exists (select 1 from club_members cm
                                 where cm.user_id = $4
                                   and cm.club_role = 'club_admin'
                                   and cm.club_id = a.club_id))))
           order by rs.created_at desc limit 200"#,
        actor.is_staff(),
        actor.effective_id(),
        actor.is_superadmin(),
        actor.id
    )?;
    Ok(Json(
        json!({"submissions": rows.into_iter().map(|(id,athlete_id,lift,weight_kg,achieved_on,status)| json!({"id":id,"athlete_id":athlete_id,"lift":lift,"weight_kg":weight_kg,"achieved_on":achieved_on,"status":status})).collect::<Vec<_>>() }),
    ))
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct CreateBody {
    lift: String,
    weight_kg: f64,
    achieved_on: String,
}

async fn create(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<CreateBody>,
) -> Result<Json<Value>, AppError> {
    if !actor.has_athlete_profile || actor.preview_as.is_some() {
        return Err(AppError::Forbidden);
    }
    let lift = validate::lift_name(&body.lift)?;
    if lift == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = validate::record_kg(body.weight_kg, "Rekord")?;
    let date = validate::past_date(&body.achieved_on, "Data rekordu")?;
    let id = Uuid::new_v4();
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "insert into record_submissions(id,athlete_id,lift,weight_kg,achieved_on) values($1,$2,$3,$4,$5)",
        id,
        actor.id,
        lift,
        weight,
        date
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "record_submission",
        Some(id),
        json!({"lift": lift, "weight_kg": weight, "achieved_on": date}),
    )
    .await?;
    tx.commit().await?;
    // Trener podopiecznego dostaje zgłoszenie do rozpatrzenia.
    if let Ok(Some(athlete)) = crate::access::load_athlete(&state, actor.id).await
        && athlete.coach_id != actor.id
    {
        let _ = notify::notify_user_from(
            &state,
            athlete.coach_id,
            "record_submission",
            "Zgłoszenie rekordu",
            &format!(
                "{} zgłasza rekord {} kg do zatwierdzenia.",
                actor.display_name, weight
            ),
            Some(notify::EntityRef::athlete(actor.id)),
            Some(actor.id),
        )
        .await;
    }
    Ok(Json(json!({"id":id,"status":"pending"})))
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct ReviewBody {
    status: String,
}

/// Rozpatruje wyłącznie trener podopiecznego, admin jego klubu albo
/// superadmin; własnego zgłoszenia nie zatwierdza się samemu
/// (wyjątek: superadmin). Decyzja jest atomowa: status w WHERE
/// i rows_affected rozstrzygają wyścig dwóch recenzentów.
async fn review(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<ReviewBody>,
) -> Result<Json<Value>, AppError> {
    if !actor.is_staff() {
        return Err(AppError::Forbidden);
    }
    if !matches!(body.status.as_str(), "approved" | "rejected") {
        return Err(AppError::validation(
            "Status: approved albo rejected".into(),
        ));
    }
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (Uuid, String, f64, chrono::NaiveDate, String),
        "select athlete_id,lift,weight_kg,achieved_on,status from record_submissions where id=$1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    // Zakres trenera/admina klubu/superadmina; obcy trener dostaje 404.
    crate::access::require_athlete(&state, &actor, row.0).await?;
    if row.0 == actor.id && !actor.is_superadmin() {
        return Err(AppError::Forbidden);
    }
    // Walidacja także przy decyzji (stare wiersze mogły wejść bez niej).
    let lift = validate::lift_name(&row.1)?;
    if lift == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = validate::record_kg(row.2, "Rekord")?;
    if row.3 > crate::rules::warsaw_now().date_naive() {
        return Err(AppError::validation(
            "Data rekordu nie może być z przyszłości".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    let claimed = dbq!(
        execute,
        tx tx,
        "update record_submissions set status=$1, reviewed_by=$2, reviewed_at=now() where id=$3 and status='pending'",
        body.status,
        actor.id,
        id
    )?;
    if claimed.rows_affected() == 0 {
        return Err(AppError::validation("Zgłoszenie już rozpatrzone".into()));
    }
    let is_pr = if body.status == "approved" {
        records::insert_history(&mut tx, row.0, &lift, weight, row.3).await?
    } else {
        false
    };
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "review",
        "record_submission",
        Some(id),
        json!({"athlete_id": row.0, "status": body.status, "is_pr": is_pr}),
    )
    .await?;
    tx.commit().await?;
    // Powiadomienie zawodnika + odznaki i rekord klubu jak przy
    // rekordzie wpisanym ręcznie przez trenera.
    let approved = body.status == "approved";
    let _ = notify::notify_user(
        &state,
        row.0,
        "record_submission",
        if approved {
            "Rekord zatwierdzony"
        } else {
            "Zgłoszenie rekordu odrzucone"
        },
        &format!(
            "{} kg — {}.",
            weight,
            if approved {
                "zatwierdzone"
            } else {
                "odrzucone"
            }
        ),
        Some(notify::EntityRef::athlete(row.0)),
    )
    .await;
    let achievements = if approved {
        notify::evaluate(&state, row.0).await.unwrap_or_default()
    } else {
        Vec::new()
    };
    if approved && is_pr && matches!(lift.as_str(), "snatch" | "clean_and_jerk") {
        if let Err(err) = notify::club_record_check(&state, row.0).await {
            tracing::warn!(error = %err, "rekord klubu po zgłoszeniu nie wyszedł");
        }
    }
    Ok(Json(
        json!({"id":id,"status":body.status,"is_pr":is_pr,"achievements":achievements}),
    ))
}
