use crate::auth::{self, hash_password, login_ok};
use crate::error::AppError;
use crate::pg::Tx;
use crate::rules::PlanVisibility;
use crate::state::{AppState, UserRow};
use crate::validate;
use chrono::{Datelike, NaiveDate};
use uuid::Uuid;

pub struct NewAccount {
    pub login: String,
    pub display_name: String,
    pub password: String,
    pub role: String,
    /// Pełny zestaw ról (multi-role); pusty = tylko `role`
    /// (+ athlete, gdy has_athlete_profile).
    pub roles: Vec<String>,
    pub sex: Option<String>,
    pub must_change_password: bool,
    pub has_athlete_profile: bool,
    /// Klub, do którego konto trafia od razu (panel klubu); `None` =
    /// klub trenera z profilu zawodnika albo bez przynależności.
    pub club_id: Option<Uuid>,
    pub club_role: Option<String>,
}

/// Profil zawodnika zakładany razem z kontem, w jednej transakcji.
/// `coach_id: None` oznacza trenera = samo nowe konto.
pub struct AthleteSetup {
    pub coach_id: Option<Uuid>,
    /// Grupa główna (kompatybilność starszych aplikacji).
    pub group_id: Option<Uuid>,
    /// Wszystkie grupy zawodnika; pusta lista = tylko grupa główna.
    pub group_ids: Vec<Uuid>,
    pub weight_category: Option<String>,
    pub plan_visibility: Option<String>,
    pub birth_date: Option<NaiveDate>,
    pub training_days: Option<String>,
    pub club_id: Option<Uuid>,
}

struct PreparedAccount {
    login: String,
    display_name: String,
    hash: String,
    role: String,
    roles: String,
    sex: Option<String>,
    must_change_password: bool,
    has_athlete_profile: bool,
    temp_password_enc: Option<String>,
    temp_password_expires_at: Option<chrono::DateTime<chrono::Utc>>,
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
    // Zestaw ról: jawny z API albo rola główna + athlete z profilu.
    let mut role_set = if account.roles.is_empty() {
        let mut set = vec![account.role.clone()];
        if account.has_athlete_profile && account.role != "athlete" {
            set.push("athlete".to_string());
        }
        crate::state::normalize_roles(&set)?
    } else {
        crate::state::normalize_roles(&account.roles)?
    };
    if account.has_athlete_profile && !role_set.iter().any(|role| role == "athlete") {
        role_set.push("athlete".to_string());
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
        role: crate::state::primary_role(&role_set),
        roles: role_set.join(","),
        sex: account.sex,
        must_change_password: account.must_change_password,
        has_athlete_profile: role_set.iter().any(|role| role == "athlete"),
        temp_password_enc: None,
        temp_password_expires_at: None,
    })
}

async fn insert_user_tx(tx: &mut Tx<'_>, account: &PreparedAccount) -> Result<UserRow, AppError> {
    let row = dbq!(
        fetch_one,
        tx tx,
        UserRow,
        r#"insert into users
           (login, password_hash, display_name, role, roles, sex, must_change_password, has_athlete_profile,
            temp_password_enc, temp_password_expires_at)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
           returning id, login, password_hash, display_name, role, roles, sex,
                     must_change_password, blocked, session_version, has_athlete_profile, hidden"#,
        account.login,
        account.hash,
        account.display_name,
        account.role,
        account.roles,
        account.sex,
        account.must_change_password,
        account.has_athlete_profile,
        account.temp_password_enc,
        account.temp_password_expires_at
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
    let club_id = account.club_id;
    let club_role = account.club_role.clone();
    // Kategoria wagowa musi pasować do płci i grupy wiekowej (PZPC 2026);
    // ensure_athlete_tx nie zna jeszcze daty urodzenia nowego profilu.
    if let Some(setup) = &athlete {
        if let Some(category) = setup
            .weight_category
            .as_deref()
            .filter(|value| !value.trim().is_empty())
        {
            validate::weight_category_for(
                category,
                account.sex.as_deref(),
                setup.birth_date,
                crate::rules::warsaw_now().year(),
            )?;
        }
    }
    let mut prepared = prepare_account(account)?;
    if let Some(plaintext) = temp_plaintext {
        // Hasło tymczasowe do podejrzenia przez superadmina — tylko szyfrogram.
        prepared.temp_password_enc =
            Some(crate::temp_password::encrypt(&state.config, &plaintext)?);
        prepared.temp_password_expires_at = Some(temp_password_expiry());
    }
    let mut tx = state.pool.begin().await?;
    let user = insert_user_tx(&mut tx, &prepared).await?;
    if let Some(club_id) = club_id {
        let role = club_role.as_deref().unwrap_or(match user.role.as_str() {
            "superadmin" => "club_admin",
            "coach" => "coach",
            _ => "athlete",
        });
        ensure_member_tx(&mut tx, club_id, user.id, role).await?;
    }
    if let Some(setup) = athlete {
        let coach_id = setup.coach_id.unwrap_or(user.id);
        ensure_athlete_tx(
            &mut tx,
            user.id,
            coach_id,
            setup.group_id,
            setup.weight_category,
            setup.plan_visibility,
            setup.club_id.or(club_id),
        )
        .await?;
        if !setup.group_ids.is_empty() {
            crate::athlete_groups::set_groups_tx(
                &mut tx,
                user.id,
                coach_id,
                &setup.group_ids,
                setup.group_id,
            )
            .await?;
        }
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

/// Hasło tymczasowe żyje 7 dni od utworzenia/resetu.
pub fn temp_password_expiry() -> chrono::DateTime<chrono::Utc> {
    chrono::Utc::now() + chrono::Duration::days(7)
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
    let mut tx = state.pool.begin().await?;
    set_password_tx(
        &mut tx,
        state,
        user_id,
        &hash,
        must_change,
        temp_password_enc,
    )
    .await?;
    tx.commit().await?;
    Ok(())
}

/// Zmiana hasła + unieważnienie sesji w transakcji wywołującego
/// (audyt w tej samej transakcji: albo wszystko, albo nic).
pub async fn set_password_tx(
    tx: &mut Tx<'_>,
    _state: &AppState,
    user_id: Uuid,
    hash: &str,
    must_change: bool,
    temp_password_enc: Option<String>,
) -> Result<(), AppError> {
    let expires = must_change.then(temp_password_expiry);
    let updated = dbq!(
        execute,
        tx tx,
        r#"update users
           set password_hash = $2,
               must_change_password = $3,
               temp_password_enc = $4,
               temp_password_expires_at = $5,
               session_version = session_version + 1,
               updated_at = now()
           where id = $1"#,
        user_id,
        hash,
        must_change,
        temp_password_enc,
        expires
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    auth::revoke_all_tx(tx, user_id).await?;
    Ok(())
}

/// Jak set_password, ale w transakcji z audytem wywołującego.
pub async fn set_password_audited(
    state: &AppState,
    user_id: Uuid,
    password: &str,
    must_change: bool,
    actor_id: Uuid,
    action: &str,
) -> Result<(), AppError> {
    let password = password.trim();
    if !auth::password_ok(password) {
        return Err(AppError::validation(
            "Hasło ma mieć 10–128 znaków, w tym literę i cyfrę".into(),
        ));
    }
    let hash = hash_password(password)?;
    let temp_password_enc = if must_change {
        Some(crate::temp_password::encrypt(&state.config, password)?)
    } else {
        None
    };
    let mut tx = state.pool.begin().await?;
    set_password_tx(
        &mut tx,
        state,
        user_id,
        &hash,
        must_change,
        temp_password_enc,
    )
    .await?;
    crate::access::audit_tx(
        &mut tx,
        actor_id,
        action,
        "user",
        Some(user_id),
        serde_json::json!({}),
    )
    .await?;
    tx.commit().await?;
    Ok(())
}

/// Dopisuje przynależność do klubu (bez obniżania istniejącej roli:
/// admin klubu z profilem zawodnika zostaje adminem).
pub async fn ensure_member_tx(
    tx: &mut Tx<'_>,
    club_id: Uuid,
    user_id: Uuid,
    club_role: &str,
) -> Result<(), AppError> {
    if !matches!(club_role, "club_admin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola klubowa".into()));
    }
    dbq!(
        execute,
        tx tx,
        r#"insert into club_members (club_id, user_id, club_role) values ($1, $2, $3)
           on conflict (club_id, user_id) do nothing"#,
        club_id,
        user_id,
        club_role
    )?;
    Ok(())
}

/// Klub trenera: najpierw klub, w którym jest adminem/trenerem.
pub async fn coach_club_tx(tx: &mut Tx<'_>, coach_id: Uuid) -> Result<Option<Uuid>, AppError> {
    let club_id: Option<Uuid> = dbq!(
        scalar_opt,
        tx tx,
        r#"select club_id from club_members where user_id = $1
           order by case club_role when 'club_admin' then 0 when 'coach' then 1 else 2 end
           limit 1"#,
        coach_id
    )?;
    Ok(club_id)
}

pub async fn ensure_athlete_tx(
    tx: &mut Tx<'_>,
    user_id: Uuid,
    coach_id: Uuid,
    group_id: Option<Uuid>,
    weight_category: Option<String>,
    plan_visibility: Option<String>,
    club_id: Option<Uuid>,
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
        Some(value) if !value.trim().is_empty() => {
            // Płeć z konta i data urodzenia z profilu (jeśli już istnieje)
            // wyznaczają listę kategorii PZPC 2026.
            let sex: Option<Option<String>> = dbq!(
                scalar_opt,
                tx tx,
                "select sex from users where id = $1",
                user_id
            )?;
            let sex = sex.flatten();
            let birth_date: Option<Option<NaiveDate>> = dbq!(
                scalar_opt,
                tx tx,
                "select birth_date from athletes where user_id = $1",
                user_id
            )?;
            let birth_date = birth_date.flatten();
            Some(validate::weight_category_for(
                &value,
                sex.as_deref(),
                birth_date,
                crate::rules::warsaw_now().year(),
            )?)
        }
        _ => None,
    };
    // Klub zawodnika: jawnie podany, inaczej klub grupy, inaczej klub
    // trenera. Przy przeniesieniu do trenera z innego klubu klub
    // zawodnika idzie za trenerem, a przynależność dopisuje się niżej.
    let club_id = match club_id {
        Some(club_id) => Some(club_id),
        None => match group_id {
            Some(group_id) => {
                let group_club: Option<Uuid> = dbq!(
                    scalar_opt,
                    tx tx,
                    "select club_id from groups where id = $1",
                    group_id
                )?;
                match group_club {
                    Some(club_id) => Some(club_id),
                    None => coach_club_tx(tx, coach_id).await?,
                }
            }
            None => coach_club_tx(tx, coach_id).await?,
        },
    };
    dbq!(
        execute,
        tx tx,
        r#"insert into athletes (user_id, coach_id, group_id, weight_category, plan_visibility, club_id)
           values ($1, $2, $3, $4, $5, $6)
           on conflict (user_id) do update
           set coach_id = excluded.coach_id,
               group_id = excluded.group_id,
               weight_category = excluded.weight_category,
               plan_visibility = excluded.plan_visibility,
               club_id = coalesce(excluded.club_id, athletes.club_id),
               updated_at = now()"#,
        user_id,
        coach_id,
        group_id,
        category,
        visibility,
        club_id
    )?;
    if let Some(club_id) = club_id {
        ensure_member_tx(tx, club_id, user_id, "athlete").await?;
    }
    // Członkostwa: grupa główna zawsze jest członkostwem, a grupy
    // poprzedniego trenera znikają po przeniesieniu zawodnika.
    crate::athlete_groups::prune_foreign_tx(tx, user_id, coach_id).await?;
    crate::athlete_groups::ensure_primary_tx(tx, user_id, group_id).await?;
    crate::access::ensure_athlete_slug_tx(tx, user_id).await?;
    dbq!(
        execute,
        tx tx,
        r#"update users set has_athlete_profile = true,
             roles = case
               when roles = '' then 'athlete'
               when (',' || roles || ',') like '%,athlete,%' then roles
               else roles || ',athlete'
             end,
             updated_at = now() where id = $1"#,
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
