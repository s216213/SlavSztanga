use crate::auth::Actor;
use crate::error::AppError;
use crate::state::AppState;
use serde::Serialize;
use uuid::Uuid;

#[derive(Debug, Clone, sqlx::FromRow, Serialize)]
pub struct AthleteRow {
    pub user_id: Uuid,
    pub coach_id: Uuid,
    pub group_id: Option<Uuid>,
    pub weight_category: Option<String>,
    pub plan_visibility: String,
    pub display_name: String,
    pub login: String,
    pub sex: Option<String>,
    pub group_name: Option<String>,
    pub birth_date: Option<chrono::NaiveDate>,
    pub training_days: String,
}

pub async fn load_athlete(
    state: &AppState,
    athlete_id: Uuid,
) -> Result<Option<AthleteRow>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        AthleteRow,
        r#"select a.user_id, a.coach_id, a.group_id, a.weight_category, a.plan_visibility,
                  u.display_name, u.login, u.sex, g.name as group_name,
                  a.birth_date, a.training_days
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           where a.user_id = $1"#,
        athlete_id
    )?;
    Ok(row)
}

pub async fn require_athlete(
    state: &AppState,
    actor: &Actor,
    athlete_id: Uuid,
) -> Result<AthleteRow, AppError> {
    let Some(row) = load_athlete(state, athlete_id).await? else {
        return Err(AppError::NotFound);
    };
    if can_see_athlete(actor, &row) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

pub fn can_see_athlete(actor: &Actor, row: &AthleteRow) -> bool {
    if actor.is_superadmin() {
        return true;
    }
    if actor.role == "coach" && row.coach_id == actor.id {
        return true;
    }
    actor.id == row.user_id
}

pub fn require_staff(actor: &Actor) -> Result<(), AppError> {
    if actor.is_staff() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

pub async fn audit(
    state: &AppState,
    actor_id: Uuid,
    action: &str,
    entity: &str,
    entity_id: Option<Uuid>,
    details: serde_json::Value,
) -> Result<(), AppError> {
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into audit_log (actor_id, action, entity, entity_id, details)
           values ($1, $2, $3, $4, $5)"#,
        actor_id,
        action,
        entity,
        entity_id,
        sqlx::types::Json(details)
    )?;
    Ok(())
}
