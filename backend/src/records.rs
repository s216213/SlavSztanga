use crate::error::AppError;
use crate::pg::Tx;
use crate::rules;
use chrono::NaiveDate;
use uuid::Uuid;

pub async fn max_lift(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    lift: &str,
) -> Result<Option<f64>, AppError> {
    let value = dbq!(scalar_one, tx tx, "select max(weight_kg) from personal_records where athlete_id = $1 and lift = $2 and archived_at is null", athlete_id, lift)?;
    Ok(value)
}

pub async fn promote_if_heavier(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    lift: &str,
    weight_kg: f64,
    achieved_on: NaiveDate,
    log_set_id: Option<Uuid>,
) -> Result<bool, AppError> {
    let current = max_lift(tx, athlete_id, lift).await?;
    if current.is_some_and(|kg| weight_kg <= kg + 0.001) {
        return Ok(false);
    }
    dbq!(execute, tx tx, r#"insert into personal_records (athlete_id, lift, weight_kg, achieved_on, log_set_id)
           values ($1, $2, $3, $4, $5)"#, athlete_id, lift, rules::round2(weight_kg), achieved_on, log_set_id)?;
    if lift == "snatch" || lift == "clean_and_jerk" {
        refresh_total(tx, athlete_id, achieved_on).await?;
    }
    Ok(true)
}

pub async fn insert_history(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    lift: &str,
    weight_kg: f64,
    achieved_on: NaiveDate,
) -> Result<bool, AppError> {
    let current = max_lift(tx, athlete_id, lift).await?;
    let is_pr = current.is_none_or(|kg| weight_kg > kg + 0.001);
    dbq!(execute, tx tx, r#"insert into personal_records (athlete_id, lift, weight_kg, achieved_on)
           values ($1, $2, $3, $4)"#, athlete_id, lift, rules::round2(weight_kg), achieved_on)?;
    if is_pr && (lift == "snatch" || lift == "clean_and_jerk") {
        refresh_total(tx, athlete_id, achieved_on).await?;
    }
    Ok(is_pr)
}

async fn refresh_total(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    achieved_on: NaiveDate,
) -> Result<(), AppError> {
    let snatch = max_lift(tx, athlete_id, "snatch").await?;
    let clean = max_lift(tx, athlete_id, "clean_and_jerk").await?;
    let Some(total) = snatch.zip(clean).map(|(a, b)| rules::round2(a + b)) else {
        return Ok(());
    };
    let current = max_lift(tx, athlete_id, "total").await?;
    if current.is_some_and(|kg| total <= kg + 0.001) {
        return Ok(());
    }
    dbq!(execute, tx tx, r#"insert into personal_records (athlete_id, lift, weight_kg, achieved_on)
           values ($1, 'total', $2, $3)"#, athlete_id, total, achieved_on)?;
    Ok(())
}
