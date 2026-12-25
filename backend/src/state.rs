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
    hits: Arc<DashMap<String, Vec<Instant>>>,
}

impl LoginLimiter {
    pub fn allow(&self, key: &str, limit: u32, window: Duration) -> bool {
        let now = Instant::now();
        let mut entry = self.hits.entry(key.to_string()).or_default();
        entry.retain(|stamp| now.saturating_duration_since(*stamp) < window);
        if entry.len() >= usize::try_from(limit).unwrap_or(usize::MAX) {
            return false;
        }
        entry.push(now);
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
            sex: row.sex.clone(),
            has_athlete_profile: row.has_athlete_profile,
            must_change_password: row.must_change_password,
            blocked: row.blocked,
            hidden: row.hidden,
        }
    }
}

pub fn modes_for(role: &str, has_athlete_profile: bool) -> Vec<&'static str> {
    match role {
        "superadmin" if has_athlete_profile => vec!["admin", "coach", "athlete"],
        "superadmin" => vec!["admin", "coach"],
        "coach" if has_athlete_profile => vec!["coach", "athlete"],
        "coach" => vec!["coach"],
        _ => vec!["athlete"],
    }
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
        match (
            redis_slot(&mut conn, &format!("login_rl:{account}"), per_account).await,
            redis_slot(&mut conn, &format!("login_rl:{network}"), per_network).await,
        ) {
            (Ok(true), Ok(true)) => return Ok(()),
            (Ok(_), Ok(_)) => return Err(AppError::RateLimited),
            (Err(err), _) | (_, Err(err)) => {
                tracing::warn!(error = %err, "limit logowania spadł na pamięć");
            }
        }
    }
    let window = Duration::from_secs(60);
    if state.limiter.allow(&account, per_account, window)
        && state.limiter.allow(&network, per_network, window)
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

async fn redis_slot(
    conn: &mut ConnectionManager,
    key: &str,
    limit: u32,
) -> Result<bool, redis::RedisError> {
    // Atomowo (Lua): INCR i ustawienie TTL w jednym kroku — klucz bez TTL
    // jest niemożliwy, nawet gdy połączenie padnie w trakcie. TTL ustawiamy
    // przy pierwszym trafieniu (okno stałe, nie przesuwane każdym żądaniem)
    // oraz naprawczo, gdyby klucz jakimś cudem nie miał TTL (-1).
    let script = redis::Script::new(
        "local count = redis.call('INCR', KEYS[1]) \
         if count == 1 or redis.call('TTL', KEYS[1]) == -1 then \
           redis.call('EXPIRE', KEYS[1], 60) \
         end \
         return count",
    );
    let count: i64 = script.key(key).invoke_async(conn).await?;
    Ok(count <= i64::from(limit))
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
