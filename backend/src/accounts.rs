use crate::auth::{self, hash_password, login_ok};
use crate::error::AppError;
use crate::pg::Tx;
use crate::rules::PlanVisibility;
use crate::state::{AppState, UserRow};
use crate::validate;
use chrono::NaiveDate;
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

/// Profil zawodnika zakładany razem z kontem, w jednej transakcji.
/// `coach_id: None` oznacza trenera = samo nowe konto.
pub struct AthleteSetup {
    pub coach_id: Option<Uuid>,
    pub group_id: Option<Uuid>,
    pub weight_category: Option<String>,
    pub plan_visibility: Option<String>,
    pub birth_date: Option<NaiveDate>,
    pub training_days: Option<String>,
}

struct PreparedAccount {
    login: String,
    display_name: String,
    hash: String,
    role: String,
    sex: Option<String>,
    must_change_password: bool,
    has_athlete_profile: bool,
    temp_password_enc: Option<String>,
}

fn prepare_account(account: NewAccount) -> Result<PreparedAccount, AppError> {
    let login = account.login.trim().to_lowercase();
    if !login_ok(&login) {
        return Err(AppError::validation(
            "Login: 3–40 znaków, litery, cyfry, kropka, myślnik lub podkreślenie".into(),
        ));
    }
    if !matches!(account.role.as_str(), "superadmin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola".into()));
    }
    let password = account.password.trim();
    if !auth::password_ok(password) {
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
    Ok(PreparedAccount {
        login,
        display_name,
        hash: hash_password(password)?,
        role: account.role,
        sex: account.sex,
        must_change_password: account.must_change_password,
        has_athlete_profile: account.has_athlete_profile,
        temp_password_enc: None,
    })
}

async fn insert_user_tx(tx: &mut Tx<'_>, account: &PreparedAccount) -> Result<UserRow, AppError> {
    let row = dbq!(
        fetch_one,
        tx tx,
        UserRow,
        r#"insert into users
           (login, password_hash, display_name, role, sex, must_change_password, has_athlete_profile,
            temp_password_enc)
           values ($1, $2, $3, $4, $5, $6, $7, $8)
           returning id, login, password_hash, display_name, role, sex,
                     must_change_password, blocked, session_version, has_athlete_profile"#,
        account.login,
        account.hash,
        account.display_name,
        account.role,
        account.sex,
        account.must_change_password,
        account.has_athlete_profile,
        account.temp_password_enc
    )?;
    Ok(row)
}

/// Tworzy konto, opcjonalny profil zawodnika i wpis audytu w jednej
/// transakcji. Błąd na którymkolwiek kroku nie zostawia osieroconego konta.
pub async fn create_account(
    state: &AppState,
    account: NewAccount,
    athlete: Option<AthleteSetup>,
    audit: Option<(Uuid, serde_json::Value)>,
) -> Result<UserRow, AppError> {
    let temp_plaintext = account
        .must_change_password
        .then(|| account.password.trim().to_string());
    let mut prepared = prepare_account(account)?;
    if let Some(plaintext) = temp_plaintext {
        // Hasło tymczasowe do podejrzenia przez superadmina — tylko szyfrogram.
        prepared.temp_password_enc =
            Some(crate::temp_password::encrypt(&state.config, &plaintext)?);
    }
    let mut tx = state.pool.begin().await?;
    let user = insert_user_tx(&mut tx, &prepared).await?;
    if let Some(setup) = athlete {
        ensure_athlete_tx(
            &mut tx,
            user.id,
            setup.coach_id.unwrap_or(user.id),
            setup.group_id,
            setup.weight_category,
            setup.plan_visibility,
        )
        .await?;
        save_profile_tx(
            &mut tx,
            user.id,
            setup.birth_date.map(Some),
            setup.training_days,
        )
        .await?;
    }
    if let Some((actor_id, details)) = audit {
        crate::access::audit_tx(&mut tx, actor_id, "create", "user", Some(user.id), details)
            .await?;
    }
    tx.commit().await?;
    Ok(user)
}

pub async fn set_password(
    state: &AppState,
    user_id: Uuid,
    password: &str,
    must_change: bool,
) -> Result<(), AppError> {
    let password = password.trim();
    if !auth::password_ok(password) {
        return Err(AppError::validation(
            "Hasło ma mieć 10–128 znaków, w tym literę i cyfrę".into(),
        ));
    }
    let hash = hash_password(password)?;
    // Reset (must_change) zapisuje nowy szyfrogram do podejrzenia;
    // ustawienie własnego hasła kasuje zapisane hasło tymczasowe.
    let temp_password_enc = if must_change {
        Some(crate::temp_password::encrypt(&state.config, password)?)
    } else {
        None
    };
    dbq!(
        execute,
        pool & state.pool,
        r#"update users
           set password_hash = $2,
               must_change_password = $3,
               temp_password_enc = $4,
               session_version = session_version + 1,
               updated_at = now()
           where id = $1"#,
        user_id,
        hash,
        must_change,
        temp_password_enc
    )?;
    auth::revoke_all(state, user_id).await?;
    Ok(())
}

pub async fn ensure_athlete_tx(
    tx: &mut Tx<'_>,
    user_id: Uuid,
    coach_id: Uuid,
    group_id: Option<Uuid>,
    weight_category: Option<String>,
    plan_visibility: Option<String>,
) -> Result<(), AppError> {
    let coach_role: Option<String> = dbq!(
        scalar_opt,
        tx tx,
        "select role from users where id = $1 and blocked = false and archived_at is null",
        coach_id
    )?;
    if !matches!(coach_role.as_deref(), Some("coach" | "superadmin")) {
        return Err(AppError::validation("Wybrany trener nie istnieje".into()));
    }
    if let Some(group_id) = group_id {
        let owner: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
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
        Some(value) if !value.trim().is_empty() => Some(validate::weight_category(&value)?),
        _ => None,
    };
    dbq!(
        execute,
        tx tx,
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
        tx tx,
        "update users set has_athlete_profile = true, updated_at = now() where id = $1",
        user_id
    )?;
    Ok(())
}

/// Data urodzenia i dni treningowe profilu. `None` = nie ruszaj pola.
/// Wartości muszą być zwalidowane przed wywołaniem.
pub async fn save_profile_tx(
    tx: &mut Tx<'_>,
    user_id: Uuid,
    birth_date: Option<Option<NaiveDate>>,
    training_days: Option<String>,
) -> Result<(), AppError> {
    if let Some(date) = birth_date {
        dbq!(
            execute,
            tx tx,
            "update athletes set birth_date = $2, updated_at = now() where user_id = $1",
            user_id,
            date
        )?;
    }
    if let Some(days) = training_days {
        dbq!(
            execute,
            tx tx,
            "update athletes set training_days = $2, updated_at = now() where user_id = $1",
            user_id,
            days
        )?;
    }
    Ok(())
}
