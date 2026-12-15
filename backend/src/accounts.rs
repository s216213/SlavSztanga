use crate::auth::{self, hash_password, login_ok};
use crate::error::AppError;
use crate::rules::PlanVisibility;
use crate::state::{AppState, UserRow};
use crate::validate;
use uuid::Uuid;

pub struct NewAccount {
    pub login: String,
    pub display_name: String,
    pub password: String,
    pub role: String,
    pub sex: Option<String>,
    pub must_change_password: bool,
    pub has_athlete_profile: bool,
}

pub async fn create_user(state: &AppState, account: NewAccount) -> Result<UserRow, AppError> {
    let login = account.login.trim().to_lowercase();
    if !login_ok(&login) {
        return Err(AppError::validation(
            "Login: 3–40 znaków, litery, cyfry, kropka, myślnik lub podkreślenie".into(),
        ));
    }
    if !matches!(account.role.as_str(), "superadmin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola".into()));
    }
    if !auth::password_ok(&account.password) {
        return Err(AppError::validation(
            "Hasło ma mieć 10–128 znaków, w tym literę i cyfrę".into(),
        ));
    }
    let display_name = validate::trimmed(&account.display_name, 2, 80, "Imię i nazwisko")?;
    if let Some(sex) = &account.sex {
        if sex != "male" && sex != "female" {
            return Err(AppError::validation("Płeć: male albo female".into()));
        }
    }
    let hash = hash_password(&account.password)?;
    let row = dbq!(
        fetch_one,
        pool & state.pool,
        UserRow,
        r#"insert into users
           (login, password_hash, display_name, role, sex, must_change_password, has_athlete_profile)
           values ($1, $2, $3, $4, $5, $6, $7)
           returning id, login, password_hash, display_name, role, sex,
                     must_change_password, blocked, session_version, has_athlete_profile"#,
        login,
        hash,
        display_name,
        account.role,
        account.sex,
        account.must_change_password,
        account.has_athlete_profile
    )?;
    Ok(row)
}

pub async fn set_password(
    state: &AppState,
    user_id: Uuid,
    password: &str,
    must_change: bool,
) -> Result<(), AppError> {
    if !auth::password_ok(password) {
        return Err(AppError::validation(
            "Hasło ma mieć 10–128 znaków, w tym literę i cyfrę".into(),
        ));
    }
    let hash = hash_password(password)?;
    dbq!(
        execute,
        pool & state.pool,
        r#"update users
           set password_hash = $2,
               must_change_password = $3,
               session_version = session_version + 1,
               updated_at = now()
           where id = $1"#,
        user_id,
        hash,
        must_change
    )?;
    auth::revoke_all(state, user_id).await?;
    Ok(())
}

pub async fn ensure_athlete(
    state: &AppState,
    user_id: Uuid,
    coach_id: Uuid,
    group_id: Option<Uuid>,
    weight_category: Option<String>,
    plan_visibility: Option<String>,
) -> Result<(), AppError> {
    let coach_role: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select role from users where id = $1 and blocked = false",
        coach_id
    )?;
    if !matches!(coach_role.as_deref(), Some("coach" | "superadmin")) {
        return Err(AppError::validation("Wybrany trener nie istnieje".into()));
    }
    if let Some(group_id) = group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select coach_id from groups where id = $1",
            group_id
        )?;
        if owner != Some(coach_id) {
            return Err(AppError::validation(
                "Grupa nie należy do tego trenera".into(),
            ));
        }
    }
    let visibility = match plan_visibility.as_deref() {
        None => PlanVisibility::TodayAndTomorrowAfter18.as_str().to_string(),
        Some(value) => PlanVisibility::parse(value)
            .ok_or_else(|| AppError::validation("Nieznana widoczność planu".into()))?
            .as_str()
            .to_string(),
    };
    let category = match weight_category {
        Some(value) if !value.trim().is_empty() => {
            Some(validate::trimmed(&value, 1, 16, "Kategoria wagowa")?)
        }
        _ => None,
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into athletes (user_id, coach_id, group_id, weight_category, plan_visibility)
           values ($1, $2, $3, $4, $5)
           on conflict (user_id) do update
           set coach_id = excluded.coach_id,
               group_id = excluded.group_id,
               weight_category = excluded.weight_category,
               plan_visibility = excluded.plan_visibility,
               updated_at = now()"#,
        user_id,
        coach_id,
        group_id,
        category,
        visibility
    )?;
    dbq!(
        execute,
        pool & state.pool,
        "update users set has_athlete_profile = true, updated_at = now() where id = $1",
        user_id
    )?;
    Ok(())
}
