use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::AppState;
use crate::{records, validate};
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
async fn list(State(state): State<AppState>, Ready(actor): Ready) -> Result<Json<Value>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, f64, chrono::NaiveDate, String),
        "select rs.id, rs.athlete_id, rs.lift, rs.weight_kg, rs.achieved_on, rs.status from record_submissions rs join users u on u.id=rs.athlete_id where (($1::bool and (u.hidden=false or $3::bool)) or rs.athlete_id=$2) order by rs.created_at desc limit 200",
        actor.is_staff(),
        actor.effective_id()
    )?;
    Ok(Json(
        json!({"submissions": rows.into_iter().map(|(id,athlete_id,lift,weight_kg,achieved_on,status)| json!({"id":id,"athlete_id":athlete_id,"lift":lift,"weight_kg":weight_kg,"achieved_on":achieved_on,"status":status})).collect::<Vec<_>>()}),
    ))
}
#[derive(Deserialize)]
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
    if !actor.has_athlete_profile {
        return Err(AppError::Forbidden);
    }
    let lift = validate::lift_name(&body.lift)?;
    if lift == "total" {
        return Err(AppError::validation(
            "Dwubój liczy się z rwania i podrzutu".into(),
        ));
    }
    let weight = validate::kg(body.weight_kg, "Rekord")?;
    let date = validate::date(&body.achieved_on)?;
    let id = Uuid::new_v4();
    dbq!(
        execute,
        pool & state.pool,
        "insert into record_submissions(id,athlete_id,lift,weight_kg,achieved_on) values($1,$2,$3,$4,$5)",
        id,
        actor.id,
        lift,
        weight,
        date
    )?;
    Ok(Json(json!({"id":id,"status":"pending"})))
}
#[derive(Deserialize)]
struct ReviewBody {
    status: String,
}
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
    if row.4 != "pending" {
        return Err(AppError::validation("Zgłoszenie już rozpatrzone".into()));
    }
    let mut tx = state.pool.begin().await?;
    dbq!(execute, tx tx, "update record_submissions set status=$1, reviewed_by=$2, reviewed_at=now() where id=$3", body.status, actor.id, id)?;
    if body.status == "approved" {
        records::insert_history(&mut tx, row.0, &row.1, row.2, row.3).await?;
    }
    tx.commit().await?;
    Ok(Json(json!({"id":id,"status":body.status})))
}
