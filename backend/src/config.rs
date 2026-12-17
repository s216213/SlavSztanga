use anyhow::{Context, anyhow};

#[derive(Clone)]
pub struct Config {
    pub database_url: String,
    pub redis_url: Option<String>,
    pub bind: String,
    pub jwt_secret: String,
    pub temp_password_key: Option<String>,
    pub access_ttl_secs: i64,
    pub refresh_ttl_secs: i64,
    pub cors_origins: Vec<String>,
    pub cookie_secure: bool,
    pub trust_proxy: bool,
    pub login_limit: u32,
    pub superadmin_login: String,
    pub superadmin_password: String,
    pub superadmin_name: String,
    pub superadmin_sex: String,
    pub fcm_project_id: Option<String>,
    pub fcm_client_email: Option<String>,
    pub fcm_private_key: Option<String>,
    /// "production" (domyślnie) albo "staging" — staging ma osobną bazę
    /// i dane TEST; produkcja nigdy nie seeduje kont testowych.
    pub environment: String,
    pub seed_test_data: bool,
    pub seed_test_password: Option<String>,
    /// Web Push (VAPID, RFC 8292). Klucze base64url: publiczny to punkt
    /// P-256 (65 bajtów), prywatny to 32 bajty skalara. Generowanie:
    /// node scripts/generate-vapid.mjs. Puste = Web Push wyłączony.
    pub vapid_public_key: Option<String>,
    pub vapid_private_key: Option<String>,
    pub vapid_subject: String,
    /// Tokeny raportów zewnętrznych (backup / monitoring uptime).
    /// Puste = endpointy raportów wyłączone.
    pub backup_report_token: Option<String>,
    pub monitor_token: Option<String>,
}

impl Config {
    pub fn from_env() -> anyhow::Result<Self> {
        let _ = dotenvy::dotenv();
        if std::env::var("DATABASE_URL").is_err() {
            let _ = dotenvy::from_filename("../.env");
        }
        Self::from_vars()
    }

    fn from_vars() -> anyhow::Result<Self> {
        let jwt_secret = required("JWT_SECRET")?;
        if jwt_secret.len() < 32 {
            return Err(anyhow!("JWT_SECRET musi mieć co najmniej 32 znaki"));
        }
        let cors_raw =
            std::env::var("CORS_ORIGINS").unwrap_or_else(|_| "http://localhost:3000".into());
        let cors_origins = cors_raw
            .split(',')
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
            .collect::<Vec<_>>();
        let sex = std::env::var("SUPERADMIN_SEX").unwrap_or_else(|_| "male".into());
        if sex != "male" && sex != "female" {
            return Err(anyhow!("SUPERADMIN_SEX musi być male albo female"));
        }
        Ok(Self {
            database_url: std::env::var("DATABASE_URL")
                .ok()
                .filter(|value| !value.trim().is_empty())
                .unwrap_or_else(|| "sqlite:../.local/slavsztanga.sqlite?mode=rwc".into()),
            redis_url: optional("REDIS_URL"),
            bind: std::env::var("BIND").unwrap_or_else(|_| "0.0.0.0:8080".into()),
            jwt_secret,
            temp_password_key: optional("TEMP_PASSWORD_KEY"),
            access_ttl_secs: 15 * 60,
            refresh_ttl_secs: 30 * 24 * 60 * 60,
            cors_origins,
            cookie_secure: flag("COOKIE_SECURE"),
            trust_proxy: flag("TRUST_PROXY"),
            login_limit: 10,
            superadmin_login: std::env::var("SUPERADMIN_LOGIN")
                .unwrap_or_else(|_| "admin".into())
                .trim()
                .to_lowercase(),
            superadmin_password: std::env::var("SUPERADMIN_PASSWORD").unwrap_or_default(),
            superadmin_name: std::env::var("SUPERADMIN_NAME")
                .unwrap_or_else(|_| "Superadmin".into()),
            superadmin_sex: sex,
            fcm_project_id: optional("FCM_PROJECT_ID"),
            fcm_client_email: optional("FCM_CLIENT_EMAIL"),
            fcm_private_key: optional("FCM_PRIVATE_KEY"),
            environment: std::env::var("ENVIRONMENT")
                .unwrap_or_else(|_| "production".into())
                .trim()
                .to_lowercase(),
            seed_test_data: flag("SEED_TEST_DATA"),
            seed_test_password: optional("SEED_TEST_PASSWORD"),
            vapid_public_key: optional("VAPID_PUBLIC_KEY"),
            vapid_private_key: optional("VAPID_PRIVATE_KEY"),
            vapid_subject: std::env::var("VAPID_SUBJECT")
                .unwrap_or_else(|_| "mailto:admin@slav-sztanga.duckdns.org".into()),
            backup_report_token: optional("BACKUP_REPORT_TOKEN"),
            monitor_token: optional("MONITOR_TOKEN"),
        })
    }
}

impl Config {
    /// Konfiguracja do testów integracyjnych (SQLite w pliku tymczasowym).
    pub fn for_test(database_url: String) -> Self {
        Self {
            database_url,
            redis_url: None,
            bind: "127.0.0.1:0".into(),
            jwt_secret: "test-secret-test-secret-test-secret-1234".into(),
            temp_password_key: None,
            access_ttl_secs: 900,
            refresh_ttl_secs: 2_592_000,
            cors_origins: vec!["http://localhost:3000".into()],
            cookie_secure: false,
            trust_proxy: false,
            login_limit: 100,
            superadmin_login: "admin".into(),
            superadmin_password: "Admin12345x".into(),
            superadmin_name: "Właściciel TEST".into(),
            superadmin_sex: "male".into(),
            fcm_project_id: None,
            fcm_client_email: None,
            fcm_private_key: None,
            environment: "staging".into(),
            seed_test_data: true,
            seed_test_password: Some("Test12345x".into()),
            vapid_public_key: None,
            vapid_private_key: None,
            vapid_subject: "mailto:admin@example.org".into(),
            backup_report_token: Some("backup-test-token".into()),
            monitor_token: Some("monitor-test-token".into()),
        }
    }
}

fn required(key: &str) -> anyhow::Result<String> {
    std::env::var(key).with_context(|| format!("brak zmiennej {key}"))
}

fn optional(key: &str) -> Option<String> {
    std::env::var(key).ok().filter(|v| !v.trim().is_empty())
}

fn flag(key: &str) -> bool {
    matches!(
        std::env::var(key)
            .unwrap_or_default()
            .to_lowercase()
            .as_str(),
        "1" | "true" | "yes"
    )
}
