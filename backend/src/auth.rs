use crate::error::AppError;
use crate::state::{AppState, UserRow};
use argon2::{
    Argon2,
    password_hash::{PasswordHasher, PasswordVerifier},
};
use chrono::{Duration, Utc};
use jsonwebtoken::{Algorithm, DecodingKey, EncodingKey, Header, Validation, decode, encode};
use rand::RngExt;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use uuid::Uuid;

/// Przynależność do klubu z rolą klubową (panel klubu 1.3.0).
#[derive(Clone, Debug, Serialize, sqlx::FromRow)]
pub struct ClubMembership {
    pub club_id: Uuid,
    pub club_name: String,
    pub club_role: String,
}

#[derive(Clone, Debug)]
pub struct Actor {
    pub id: Uuid,
    pub login: String,
    pub display_name: String,
    pub role: String,
    /// Wszystkie role konta (multi-role); `role` to rola główna.
    pub roles: Vec<String>,
    pub sex: Option<String>,
    pub has_athlete_profile: bool,
    pub must_change_password: bool,
    pub blocked: bool,
    pub session_version: i32,
    /// Ukryte konto: działa normalnie, ale nie widnieje dla innych.
    pub hidden: bool,
    /// Konto, które personel ogląda w trybie tylko do odczytu.
    pub preview_as: Option<Uuid>,
    /// Kluby aktora z rolami klubowymi (club_admin / coach / athlete).
    pub clubs: Vec<ClubMembership>,
    /// Trenerzy klubów, w których aktor jest adminem klubu — ich
    /// zawodnicy, grupy i plany są dla niego widoczne i zarządzalne.
    pub managed_coach_ids: Vec<Uuid>,
}

impl Actor {
    /// Podgląd jako zawodnik (x-view-as) celowo NIE jest personelem:
    /// staff GET-y (użytkownicy, eksport, hasło tymczasowe) nie mogą
    /// przeciekać przez nagłówek podglądu.
    pub fn has_role(&self, role: &str) -> bool {
        self.roles.iter().any(|item| item == role)
    }

    pub fn is_superadmin(&self) -> bool {
        self.preview_as.is_none() && self.has_role("superadmin")
    }

    pub fn is_staff(&self) -> bool {
        self.preview_as.is_none() && (self.has_role("superadmin") || self.has_role("coach"))
    }

    pub fn is_club_admin(&self, club_id: Option<Uuid>) -> bool {
        if self.preview_as.is_some() {
            return false;
        }
        match club_id {
            Some(club_id) => self
                .clubs
                .iter()
                .any(|club| club.club_id == club_id && club.club_role == "club_admin"),
            None => false,
        }
    }

    pub fn is_club_admin_any(&self) -> bool {
        self.preview_as.is_none() && self.clubs.iter().any(|club| club.club_role == "club_admin")
    }

    pub fn club_role(&self, club_id: Uuid) -> Option<&str> {
        if self.preview_as.is_some() {
            return None;
        }
        self.clubs
            .iter()
            .find(|club| club.club_id == club_id)
            .map(|club| club.club_role.as_str())
    }

    /// Czy aktor zarządza zasobami danego trenera: superadmin wszystko,
    /// trener swoje, admin klubu zasoby trenerów swojego klubu.
    pub fn can_manage_coach(&self, coach_id: Uuid) -> bool {
        self.preview_as.is_none()
            && (self.is_superadmin()
                || coach_id == self.id
                || self.managed_coach_ids.contains(&coach_id))
    }

    /// Pierwszy klub aktora (kontekst domyślny przy tworzeniu grup/kont).
    pub fn primary_club_id(&self) -> Option<Uuid> {
        self.clubs.first().map(|club| club.club_id)
    }

    /// Konto, którego dotyczą endpointy „moich" danych: w podglądzie
    /// oglądany zawodnik, poza nim sam aktor.
    pub fn effective_id(&self) -> Uuid {
        self.preview_as.unwrap_or(self.id)
    }
}

impl From<&UserRow> for Actor {
    fn from(row: &UserRow) -> Self {
        Self {
            id: row.id,
            login: row.login.clone(),
            display_name: row.display_name.clone(),
            role: row.role.clone(),
            roles: row.role_set(),
            sex: row.sex.clone(),
            has_athlete_profile: row.has_athlete_profile,
            must_change_password: row.must_change_password,
            blocked: row.blocked,
            session_version: row.session_version,
            hidden: row.hidden,
            preview_as: None,
            clubs: Vec::new(),
            managed_coach_ids: Vec::new(),
        }
    }
}

#[derive(Serialize, Deserialize)]
struct Claims {
    sub: Uuid,
    ver: i32,
    exp: i64,
    iat: i64,
}

pub fn password_ok(password: &str) -> bool {
    let count = password.chars().count();
    (10..=128).contains(&count)
        && password.chars().any(|c| c.is_ascii_alphabetic())
        && password.chars().any(|c| c.is_ascii_digit())
}

pub fn generate_password() -> String {
    let alphabet = b"ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    let mut rng = rand::rng();
    loop {
        let password: String = (0..12)
            .map(|_| {
                let idx = rng.random_range(0..alphabet.len());
                alphabet[idx] as char
            })
            .collect();
        if password_ok(&password) {
            return password;
        }
    }
}

pub fn hash_password(password: &str) -> Result<String, AppError> {
    // Domyślne parametry crate `argon2` to Argon2id (OWASP).
    let hash = Argon2::default()
        .hash_password(password.as_bytes())
        .map_err(|err| AppError::internal(anyhow::anyhow!("{err}")))?;
    Ok(hash.to_string())
}

pub fn verify_password(password: &str, encoded: &str) -> bool {
    Argon2::default()
        .verify_password(password.as_bytes(), encoded)
        .is_ok()
}

/// Weryfikacja na atrapie hasha dla nieistniejącego loginu — czas odpowiedzi
/// logowania nie zdradza, czy konto istnieje (timing oracle). Wynik zawsze
/// odrzucamy; liczy się wyłącznie koszt Argon2 zbliżony do prawdziwej weryfikacji.
pub fn verify_password_dummy(password: &str) {
    use std::sync::OnceLock;
    static DUMMY_HASH: OnceLock<String> = OnceLock::new();
    let hash = DUMMY_HASH
        .get_or_init(|| hash_password("slavsztanga-dummy-login-timing").unwrap_or_default());
    let _ = verify_password(password, hash);
}

pub fn token_hash(token: &str) -> String {
    hex::encode(Sha256::digest(token.as_bytes()))
}

fn random_token() -> String {
    let mut bytes = [0_u8; 32];
    rand::rng().fill(&mut bytes);
    hex::encode(bytes)
}

pub fn issue_access(state: &AppState, user: &UserRow) -> Result<String, AppError> {
    let now = Utc::now();
    let claims = Claims {
        sub: user.id,
        ver: user.session_version,
        iat: now.timestamp(),
        exp: (now + Duration::seconds(state.config.access_ttl_secs)).timestamp(),
    };
    encode(
        &Header::new(Algorithm::HS256),
        &claims,
        &EncodingKey::from_secret(state.config.jwt_secret.as_bytes())
            .map_err(|err| AppError::internal(anyhow::anyhow!("{err}")))?,
    )
    .map_err(AppError::internal)
}

pub async fn issue_refresh(
    state: &AppState,
    user_id: Uuid,
    family_id: Uuid,
) -> Result<String, AppError> {
    let token = random_token();
    let expires = Utc::now() + Duration::seconds(state.config.refresh_ttl_secs);
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into refresh_tokens (user_id, token_hash, family_id, expires_at)
           values ($1, $2, $3, $4)"#,
        user_id,
        token_hash(&token),
        family_id,
        expires
    )?;
    Ok(token)
}

pub async fn authenticate(state: &AppState, token: &str) -> Result<Actor, AppError> {
    let mut validation = Validation::new(Algorithm::HS256);
    validation.validate_exp = true;
    let data = decode::<Claims>(
        token,
        &DecodingKey::from_secret(state.config.jwt_secret.as_bytes())
            .map_err(|_| AppError::Unauthorized)?,
        &validation,
    )
    .map_err(|_| AppError::Unauthorized)?;
    let user = load_user_by_id(state, data.claims.sub).await?;
    if user.blocked
        || user.session_version != data.claims.ver
        || user_archived(state, user.id).await?
    {
        return Err(AppError::Unauthorized);
    }
    let mut actor = Actor::from(&user);
    actor.clubs = load_clubs(state, user.id).await?;
    if actor.is_club_admin_any() {
        actor.managed_coach_ids = dbq!(
            scalar_all,
            pool & state.pool,
            r#"select distinct cm.user_id from club_members mine
               join club_members cm on cm.club_id = mine.club_id
               where mine.user_id = $1 and mine.club_role = 'club_admin'
                 and cm.club_role in ('club_admin', 'coach')"#,
            user.id
        )?;
    }
    Ok(actor)
}

pub async fn load_clubs(state: &AppState, user_id: Uuid) -> Result<Vec<ClubMembership>, AppError> {
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ClubMembership,
        r#"select cm.club_id, c.name as club_name, cm.club_role
           from club_members cm
           join clubs c on c.id = cm.club_id
           where cm.user_id = $1 and c.archived_at is null
           order by c.name"#,
        user_id
    )?;
    Ok(rows)
}

pub async fn load_user_by_id(state: &AppState, id: Uuid) -> Result<UserRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        UserRow,
        r#"select id, login, password_hash, display_name, role, roles, sex,
                  must_change_password, blocked, session_version, has_athlete_profile, hidden
           from users where id = $1"#,
        id
    )?
    .ok_or(AppError::Unauthorized)
}

pub async fn user_archived(state: &AppState, id: Uuid) -> Result<bool, AppError> {
    // Kolumna bywa NULL. Skalar daty nie dekoduje NULL (SQLite: „invalid datetime”),
    // więc pytamy o flagę, nie o znacznik czasu.
    let archived: Option<bool> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select archived_at is not null from users where id = $1",
        id
    )?;
    Ok(archived.unwrap_or(false))
}

/// Czy hasło tymczasowe konta wygasło (brak daty = wygasłe; admin
/// resetuje hasło, żeby wydać nowe z pełną ważnością).
pub async fn temp_password_expired(state: &AppState, user_id: Uuid) -> Result<bool, AppError> {
    let expires: Option<Option<chrono::DateTime<Utc>>> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select temp_password_expires_at from users where id = $1",
        user_id
    )?;
    Ok(match expires.flatten() {
        Some(at) => at <= Utc::now(),
        None => true,
    })
}

pub async fn load_user_by_login(
    state: &AppState,
    login: &str,
) -> Result<Option<UserRow>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        UserRow,
        r#"select id, login, password_hash, display_name, role, roles, sex,
                  must_change_password, blocked, session_version, has_athlete_profile, hidden
           from users where login = $1"#,
        login
    )?;
    Ok(row)
}

pub async fn rotate_refresh(
    state: &AppState,
    raw: &str,
) -> Result<(UserRow, String, String), AppError> {
    let hash = token_hash(raw);
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        RefreshRow,
        r#"select id, user_id, family_id, expires_at, revoked_at, replaced_by
           from refresh_tokens where token_hash = $1"#,
        &hash
    )?
    .ok_or(AppError::Unauthorized)?;

    if let Some(revoked_at) = row.revoked_at {
        // Okres karencji rotacji: równoległe zapytania aplikacji mobilnej
        // po restarcie (np. po aktualizacji) potrafią wysłać ten sam,
        // przed chwilą zrotowany token. To nie kradzież — odrzucamy tylko
        // to jedno zapytanie, bez unieważniania całej rodziny sesji,
        // bo inaczej użytkownik był wylogowywany po każdej aktualizacji.
        if !is_recent_rotation(revoked_at, row.replaced_by, Utc::now()) {
            dbq!(
                execute,
                pool & state.pool,
                r#"update refresh_tokens set revoked_at = now()
                   where family_id = $1 and revoked_at is null"#,
                row.family_id
            )?;
        }
        return Err(AppError::Unauthorized);
    }
    if row.expires_at < Utc::now() {
        return Err(AppError::Unauthorized);
    }

    let user = dbq!(
        fetch_optional,
        pool & state.pool,
        UserRow,
        r#"select id, login, password_hash, display_name, role, roles, sex,
                  must_change_password, blocked, session_version, has_athlete_profile, hidden
           from users where id = $1"#,
        row.user_id
    )?
    .ok_or(AppError::Unauthorized)?;
    if user.blocked || user_archived(state, user.id).await? {
        return Err(AppError::Unauthorized);
    }

    let new_token = random_token();
    let new_id = Uuid::new_v4();
    let expires = Utc::now() + Duration::seconds(state.config.refresh_ttl_secs);
    let mut tx = state.pool.begin().await?;
    // Atomowe przejęcie tokenu: równoległa rotacja tego samego tokenu
    // przegrywa i dostaje 401, zamiast tworzyć drugą ważną sesję.
    let claimed = dbq!(execute, tx tx, r#"update refresh_tokens set revoked_at = now(), replaced_by = $2 where id = $1 and revoked_at is null"#, row.id, new_id)?;
    if claimed.rows_affected() == 0 {
        return Err(AppError::Unauthorized);
    }
    dbq!(execute, tx tx, r#"insert into refresh_tokens (id, user_id, token_hash, family_id, expires_at)
           values ($1, $2, $3, $4, $5)"#, new_id, user.id, token_hash(&new_token), row.family_id, expires)?;
    tx.commit().await?;
    let access = issue_access(state, &user)?;
    Ok((user, access, new_token))
}

pub async fn revoke_refresh(state: &AppState, raw: &str) -> Result<(), AppError> {
    dbq!(
        execute,
        pool & state.pool,
        r#"update refresh_tokens set revoked_at = now()
           where token_hash = $1 and revoked_at is null"#,
        token_hash(raw)
    )?;
    Ok(())
}

pub async fn revoke_all(state: &AppState, user_id: Uuid) -> Result<(), AppError> {
    dbq!(
        execute,
        pool & state.pool,
        r#"update refresh_tokens set revoked_at = now()
           where user_id = $1 and revoked_at is null"#,
        user_id
    )?;
    Ok(())
}

/// Unieważnienie sesji w tej samej transakcji co zmiana konta i audyt.
pub async fn revoke_all_tx(tx: &mut crate::pg::Tx<'_>, user_id: Uuid) -> Result<(), AppError> {
    dbq!(
        execute,
        tx tx,
        r#"update refresh_tokens set revoked_at = now()
           where user_id = $1 and revoked_at is null"#,
        user_id
    )?;
    Ok(())
}

pub fn refresh_cookie(token: &str, ttl: i64, secure: bool) -> String {
    let secure_attr = if secure { "; Secure" } else { "" };
    format!(
        "refresh_token={token}; HttpOnly; Path=/api/v1/auth; SameSite=Lax; Max-Age={ttl}{secure_attr}"
    )
}

pub fn clear_refresh_cookie(secure: bool) -> String {
    let secure_attr = if secure { "; Secure" } else { "" };
    format!("refresh_token=; HttpOnly; Path=/api/v1/auth; SameSite=Lax; Max-Age=0{secure_attr}")
}

pub fn read_cookie<'a>(header: &'a str, name: &str) -> Option<&'a str> {
    header.split(';').find_map(|part| {
        let part = part.trim();
        let (key, value) = part.split_once('=')?;
        (key == name).then_some(value)
    })
}

#[derive(sqlx::FromRow)]
struct RefreshRow {
    id: Uuid,
    user_id: Uuid,
    family_id: Uuid,
    expires_at: chrono::DateTime<Utc>,
    revoked_at: Option<chrono::DateTime<Utc>>,
    replaced_by: Option<Uuid>,
}

/// Czy unieważniony token to świeża rotacja (zastąpiony nowym tokenem
/// w okresie karencji), a nie ponowne użycie skradzionego tokenu.
fn is_recent_rotation(
    revoked_at: chrono::DateTime<Utc>,
    replaced_by: Option<Uuid>,
    now: chrono::DateTime<Utc>,
) -> bool {
    const GRACE_SECS: i64 = 120;
    replaced_by.is_some() && (now - revoked_at).num_seconds() <= GRACE_SECS
}

pub fn login_ok(login: &str) -> bool {
    let bytes = login.as_bytes();
    (3..=40).contains(&bytes.len())
        && bytes
            .iter()
            .all(|c| c.is_ascii_alphanumeric() || matches!(c, b'.' | b'_' | b'-'))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn recent_rotation_gets_grace() {
        let now = Utc::now();
        assert!(is_recent_rotation(
            now - Duration::seconds(5),
            Some(Uuid::new_v4()),
            now
        ));
    }

    #[test]
    fn old_reuse_is_not_grace() {
        let now = Utc::now();
        assert!(!is_recent_rotation(
            now - Duration::seconds(3600),
            Some(Uuid::new_v4()),
            now
        ));
    }

    #[test]
    fn revoked_without_replacement_is_not_grace() {
        let now = Utc::now();
        assert!(!is_recent_rotation(now, None, now));
    }
}
