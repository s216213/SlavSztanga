use crate::config::Config;
use dashmap::DashMap;
use redis::aio::ConnectionManager;
use serde::Serialize;
use sqlx::postgres::PgPoolOptions;
use sqlx::sqlite::{SqliteConnectOptions, SqliteJournalMode, SqlitePoolOptions};
use std::str::FromStr;
use std::sync::Arc;
use std::time::{Duration, Instant};
use tokio::sync::{Mutex, broadcast};
use uuid::Uuid;

#[derive(Clone)]
pub enum Db {
    Pg(sqlx::PgPool),
    Sqlite(sqlx::SqlitePool),
}

impl Db {
    pub async fn begin(&self) -> Result<crate::pg::Tx<'_>, sqlx::Error> {
        match self {
            Self::Pg(pool) => Ok(crate::pg::Tx::Pg(pool.begin().await?)),
            Self::Sqlite(pool) => Ok(crate::pg::Tx::Sqlite(pool.begin().await?)),
        }
    }
}

#[derive(Clone)]
pub struct AppState {
    pub pool: Db,
    pub redis: Option<ConnectionManager>,
    pub config: Arc<Config>,
    pub ws: Arc<WsHub>,
    pub limiter: LoginLimiter,
    pub http: reqwest::Client,
    pub fcm_cache: Arc<Mutex<Option<(String, i64)>>>,
    /// Jednorazowe, krótkotrwałe tickety WebSocket (hash ticketu ->
    /// (użytkownik, wygaśnięcie)). Access token nie trafia do URL WS.
    pub ws_tickets: Arc<DashMap<String, (Uuid, Instant)>>,
    /// Symulacja daty Dev tools (offset tylko dla ręcznych zadań dev,
    /// w pamięci procesu; patrz flags::DevClock).
    pub dev_clock: Arc<Mutex<Option<crate::flags::DevClock>>>,
}

impl AppState {
    pub async fn new(pool: Db, config: Config) -> Self {
        let redis = connect_redis(config.redis_url.as_deref()).await;
        Self {
            pool,
            redis,
            config: Arc::new(config),
            ws: Arc::new(WsHub::new()),
            limiter: LoginLimiter::default(),
            http: reqwest::Client::builder()
                .timeout(Duration::from_secs(15))
                .build()
                .unwrap_or_else(|_| reqwest::Client::new()),
            fcm_cache: Arc::new(Mutex::new(None)),
            ws_tickets: Arc::new(DashMap::new()),
            dev_clock: Arc::new(Mutex::new(None)),
        }
    }
}

pub async fn connect(config: &Config) -> anyhow::Result<Db> {
    if config.database_url.starts_with("sqlite:") {
        ensure_sqlite_parent(&config.database_url)?;
        let options = SqliteConnectOptions::from_str(&config.database_url)?
            .create_if_missing(true)
            .foreign_keys(true)
            .journal_mode(SqliteJournalMode::Wal);
        let pool = SqlitePoolOptions::new()
            .max_connections(5)
            .connect_with(options)
            .await?;
        tracing::info!("baza dev: plik sqlite");
        return Ok(Db::Sqlite(pool));
    }
    let pool = PgPoolOptions::new()
        .max_connections(10)
        .connect(&config.database_url)
        .await?;
    Ok(Db::Pg(pool))
}

fn ensure_sqlite_parent(url: &str) -> anyhow::Result<()> {
    let rest = url
        .trim_start_matches("sqlite://")
        .trim_start_matches("sqlite:");
    let path = rest.split('?').next().unwrap_or(rest);
    if path.is_empty() || path == ":memory:" {
        return Ok(());
    }
    if let Some(parent) = std::path::Path::new(path).parent() {
        if !parent.as_os_str().is_empty() {
            std::fs::create_dir_all(parent)?;
        }
    }
    Ok(())
}

async fn connect_redis(url: Option<&str>) -> Option<ConnectionManager> {
    let url = url?;
    match redis::Client::open(url) {
        Ok(client) => match client.get_connection_manager().await {
            Ok(manager) => {
                tracing::info!("połączono z Redis");
                Some(manager)
            }
            Err(err) => {
                tracing::warn!(error = %err, "Redis niedostępny, cache wyłączony");
                None
            }
        },
        Err(err) => {
            tracing::warn!(error = %err, "niepoprawny REDIS_URL");
            None
        }
    }
}

#[derive(Clone)]
pub struct WsEvent {
    pub user_id: Uuid,
    pub payload: String,
}

pub struct WsHub {
    tx: broadcast::Sender<WsEvent>,
}

impl Default for WsHub {
    fn default() -> Self {
        Self::new()
    }
}

impl WsHub {
    pub fn new() -> Self {
        let (tx, _) = broadcast::channel(512);
        Self { tx }
    }

    pub fn subscribe(&self) -> broadcast::Receiver<WsEvent> {
        self.tx.subscribe()
    }

    pub fn send(&self, user_id: Uuid, payload: serde_json::Value) {
        let _ = self.tx.send(WsEvent {
            user_id,
            payload: payload.to_string(),
        });
    }
}

#[derive(Clone, Default)]
pub struct LoginLimiter {
    hits: Arc<std::sync::Mutex<std::collections::HashMap<String, Vec<Instant>>>>,
}

impl LoginLimiter {
    /// Atomowo sprawdza i zapisuje próbę dla konta i sieci: odrzucona
    /// próba nie zjada limitu drugiej kategorii, a mapa nie rośnie
    /// bez końca (wpisy po oknie są sprzątane, rozmiar jest ograniczony).
    /// Pojedynczy klucz (np. raporty awarii per IP).
    pub fn allow(&self, key: &str, limit: u32, window: Duration) -> bool {
        self.allow_pair(key, limit, key, limit, window)
    }

    pub fn allow_pair(
        &self,
        account: &str,
        account_limit: u32,
        network: &str,
        network_limit: u32,
        window: Duration,
    ) -> bool {
        let now = Instant::now();
        let mut hits = self
            .hits
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        if hits.len() > 10_000 {
            hits.retain(|_, stamps| {
                stamps.retain(|stamp| now.saturating_duration_since(*stamp) < window);
                !stamps.is_empty()
            });
            if hits.len() > 20_000 && !hits.contains_key(account) && !hits.contains_key(network) {
                return false;
            }
        }
        let fresh = |hits: &std::collections::HashMap<String, Vec<Instant>>, key: &str| {
            hits.get(key)
                .map(|stamps| {
                    stamps
                        .iter()
                        .filter(|stamp| now.saturating_duration_since(**stamp) < window)
                        .count()
                })
                .unwrap_or(0)
        };
        if fresh(&hits, account) >= usize::try_from(account_limit).unwrap_or(usize::MAX)
            || fresh(&hits, network) >= usize::try_from(network_limit).unwrap_or(usize::MAX)
        {
            return false;
        }
        for (index, key) in [account, network].into_iter().enumerate() {
            if index == 1 && account == network {
                continue;
            }
            let entry = hits.entry(key.to_string()).or_default();
            entry.retain(|stamp| now.saturating_duration_since(*stamp) < window);
            entry.push(now);
        }
        true
    }
}

#[derive(Debug, Clone, sqlx::FromRow)]
pub struct UserRow {
    pub id: Uuid,
    pub login: String,
    pub password_hash: String,
    pub display_name: String,
    pub role: String,
    /// Zestaw ról konta, np. "superadmin,coach,athlete" (migracja 039).
    pub roles: String,
    pub sex: Option<String>,
    pub must_change_password: bool,
    pub blocked: bool,
    pub session_version: i32,
    pub has_athlete_profile: bool,
    pub hidden: bool,
}

#[derive(Serialize)]
pub struct UserDto {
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
    pub hidden: bool,
}

impl From<&UserRow> for UserDto {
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
            hidden: row.hidden,
        }
    }
}

/// Kanoniczna kolejność ról konta (od najwyższej).
pub const ACCOUNT_ROLES: [&str; 3] = ["superadmin", "coach", "athlete"];

impl UserRow {
    /// Zestaw ról konta; pusta kolumna (stare dane) = rola główna
    /// plus athlete z profilu zawodnika.
    pub fn role_set(&self) -> Vec<String> {
        parse_roles(&self.roles, &self.role, self.has_athlete_profile)
    }
}

pub fn parse_roles(roles: &str, primary: &str, has_athlete_profile: bool) -> Vec<String> {
    let mut set: Vec<String> = ACCOUNT_ROLES
        .iter()
        .filter(|role| roles.split(',').any(|item| item.trim() == **role))
        .map(|role| role.to_string())
        .collect();
    if set.is_empty() {
        if ACCOUNT_ROLES.contains(&primary) {
            set.push(primary.to_string());
        }
        if has_athlete_profile && !set.iter().any(|role| role == "athlete") {
            set.push("athlete".to_string());
        }
    }
    if set.iter().any(|role| role == "superadmin") && !set.iter().any(|role| role == "coach") {
        // Superadmin działa też jak trener (apka trenera, tryb coach).
        set.insert(1, "coach".to_string());
    }
    set
}

/// Waliduje i normalizuje zestaw ról z API: znane role, bez duplikatów,
/// co najmniej jedna, superadmin zawsze z rolą coach.
pub fn normalize_roles(input: &[String]) -> Result<Vec<String>, crate::error::AppError> {
    for role in input {
        if !ACCOUNT_ROLES.contains(&role.as_str()) {
            return Err(crate::error::AppError::validation("Nieznana rola".into()));
        }
    }
    let set = parse_roles(&input.join(","), "", false);
    if set.is_empty() {
        return Err(crate::error::AppError::validation(
            "Konto musi mieć co najmniej jedną rolę".into(),
        ));
    }
    Ok(set)
}

pub fn primary_role(roles: &[String]) -> String {
    roles
        .first()
        .cloned()
        .unwrap_or_else(|| "athlete".to_string())
}

pub fn modes_for_roles(roles: &[String]) -> Vec<&'static str> {
    let mut modes = Vec::new();
    if roles.iter().any(|role| role == "superadmin") {
        modes.push("admin");
    }
    if roles
        .iter()
        .any(|role| role == "coach" || role == "superadmin")
    {
        modes.push("coach");
    }
    if roles.iter().any(|role| role == "athlete") {
        modes.push("athlete");
    }
    if modes.is_empty() {
        modes.push("athlete");
    }
    modes
}

pub fn modes_for(role: &str, has_athlete_profile: bool) -> Vec<&'static str> {
    modes_for_roles(&parse_roles("", role, has_athlete_profile))
}

pub async fn allow_login(
    state: &AppState,
    ip: &str,
    login: &str,
) -> Result<(), crate::error::AppError> {
    use crate::error::AppError;
    let per_account = state.config.login_limit.max(1);
    let per_network = per_account.saturating_mul(12).max(per_account);
    let account = format!("acct:{}", login_bucket(login));
    let network = format!("ip:{ip}");
    if let Some(redis) = &state.redis {
        let mut conn = redis.clone();
        match redis_pair(
            &mut conn,
            &format!("login_rl:{account}"),
            per_account,
            &format!("login_rl:{network}"),
            per_network,
        )
        .await
        {
            Ok(true) => return Ok(()),
            Ok(false) => return Err(AppError::RateLimited),
            Err(err) => {
                tracing::warn!(error = %err, "limit logowania spadł na pamięć");
            }
        }
    }
    let window = Duration::from_secs(60);
    if state
        .limiter
        .allow_pair(&account, per_account, &network, per_network, window)
    {
        Ok(())
    } else {
        Err(AppError::RateLimited)
    }
}

fn login_bucket(login: &str) -> String {
    let mut bucket = String::new();
    for ch in login.chars().take(80) {
        if ch.is_ascii_alphanumeric() || matches!(ch, '.' | '_' | '-') {
            bucket.push(ch.to_ascii_lowercase());
        }
    }
    if bucket.is_empty() {
        bucket.push('_');
    }
    bucket
}

async fn redis_pair(
    conn: &mut ConnectionManager,
    account_key: &str,
    account_limit: u32,
    network_key: &str,
    network_limit: u32,
) -> Result<bool, redis::RedisError> {
    // Atomowo (Lua): najpierw sprawdź oba liczniki, dopiero potem
    // zwiększ oba — odrzucona próba nie zjada limitu drugiej kategorii,
    // a klucz bez TTL jest niemożliwy.
    let script = redis::Script::new(
        "local a = tonumber(redis.call('GET', KEYS[1]) or '0') \
         local n = tonumber(redis.call('GET', KEYS[2]) or '0') \
         if a >= tonumber(ARGV[1]) or n >= tonumber(ARGV[2]) then return 0 end \
         for i = 1, 2 do \
           local count = redis.call('INCR', KEYS[i]) \
           if count == 1 or redis.call('TTL', KEYS[i]) == -1 then \
             redis.call('EXPIRE', KEYS[i], 60) \
           end \
         end \
         return 1",
    );
    let allowed: i64 = script
        .key(account_key)
        .key(network_key)
        .arg(account_limit)
        .arg(network_limit)
        .invoke_async(conn)
        .await?;
    Ok(allowed == 1)
}

pub async fn cache_get(state: &AppState, key: &str) -> Option<String> {
    let redis = state.redis.as_ref()?;
    let mut conn = redis.clone();
    redis::cmd("GET")
        .arg(key)
        .query_async(&mut conn)
        .await
        .ok()
        .flatten()
}

pub async fn cache_set(state: &AppState, key: &str, value: &str, ttl_secs: u64) {
    let Some(redis) = &state.redis else {
        return;
    };
    let mut conn = redis.clone();
    let _: Result<(), _> = redis::cmd("SET")
        .arg(key)
        .arg(value)
        .arg("EX")
        .arg(ttl_secs)
        .query_async(&mut conn)
        .await;
}

pub async fn catalog_version(state: &AppState) -> i64 {
    let Some(redis) = &state.redis else {
        return 0;
    };
    let mut conn = redis.clone();
    redis::cmd("GET")
        .arg("catalog:ver")
        .query_async::<Option<i64>>(&mut conn)
        .await
        .ok()
        .flatten()
        .unwrap_or(0)
}

pub async fn bump_catalog(state: &AppState) {
    let Some(redis) = &state.redis else {
        return;
    };
    let mut conn = redis.clone();
    let _: Result<i64, _> = redis::cmd("INCR")
        .arg("catalog:ver")
        .query_async(&mut conn)
        .await;
}

#[cfg(test)]
mod role_tests {
    use super::*;

    #[test]
    fn multi_role_modes_and_primary() {
        let roles = normalize_roles(&["athlete".into(), "superadmin".into()]).unwrap();
        assert_eq!(roles, vec!["superadmin", "coach", "athlete"]);
        assert_eq!(primary_role(&roles), "superadmin");
        assert_eq!(modes_for_roles(&roles), vec!["admin", "coach", "athlete"]);
        let coach_athlete = normalize_roles(&["athlete".into(), "coach".into()]).unwrap();
        assert_eq!(modes_for_roles(&coach_athlete), vec!["coach", "athlete"]);
        assert!(normalize_roles(&[]).is_err());
        assert!(normalize_roles(&["root".into()]).is_err());
    }
}
