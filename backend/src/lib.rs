#[macro_use]
pub mod pg;
pub mod access;
pub mod accounts;
pub mod athlete_groups;
pub mod auth;
pub mod club_spec;
pub mod config;
pub mod error;
pub mod extract;
pub mod flags;
#[path = "notify/mod.rs"]
pub mod notify;
pub mod platform;
pub mod programs;
pub mod records;
#[path = "report/mod.rs"]
pub mod report;
pub mod report_font;
pub mod routes;
#[path = "rules/mod.rs"]
pub mod rules;
#[path = "seed/mod.rs"]
pub mod seed;
pub mod sessions;
pub mod stage2;
pub mod state;
pub mod temp_password;
pub mod validate;

use crate::config::Config;
use crate::state::AppState;

pub async fn bootstrap(config: Config) -> anyhow::Result<(AppState, axum::Router)> {
    let pool = state::connect(&config).await?;
    // Raz na wersję pliku. Zastosowane migracje są w _sqlx_migrations i nie lecą drugi raz.
    // Pliki dopisują kolumny i tabele; nie kasują treningów, kont ani planów.
    match &pool {
        state::Db::Pg(pool) => {
            sqlx::migrate!("./migrations").run(pool).await?;
        }
        state::Db::Sqlite(pool) => {
            sqlx::migrate!("./migrations_sqlite").run(pool).await?;
        }
    }
    tracing::info!("schemat bazy jest aktualny");
    seed::run(&pool, &config).await?;
    let app_state = AppState::new(pool, config).await;
    if let Err(err) = access::backfill_athlete_slugs(&app_state).await {
        // Leniwe nadanie przy odczycie pokryje braki; start nie może paść.
        tracing::warn!(error = %err, "backfill slugów zawodników nieudany");
    }
    platform::startup_check(&app_state).await;
    let router = routes::router(app_state.clone());
    Ok((app_state, router))
}
