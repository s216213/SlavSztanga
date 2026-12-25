use std::time::Duration;

#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| "slavsztanga=info,tower_http=info".into()),
        )
        .init();
    let config = slavsztanga::config::Config::from_env()?;
    let (state, app) = slavsztanga::bootstrap(config).await?;
    let bind = state.config.bind.clone();
    let background = state.clone();
    tokio::spawn(async move {
        loop {
            if let Err(err) = slavsztanga::notify::reminder_tick(&background).await {
                tracing::error!(error = %err, "tick przypomnień");
            }
            if let Err(err) = slavsztanga::notify::tomorrow_tick(&background).await {
                tracing::error!(error = %err, "tick jutrzejszego planu");
            }
            if let Err(err) = slavsztanga::routes::events::event_reminder_tick(&background).await {
                tracing::error!(error = %err, "tick przypomnień o zawodach");
            }
            if let Err(err) = slavsztanga::notify::weekly_summary_tick(&background).await {
                tracing::error!(error = %err, "tick podsumowania tygodniowego");
            }
            if let Err(err) = slavsztanga::routes::schedule::auto_absence_tick(&background).await {
                tracing::error!(error = %err, "tick automatycznych nieobecności");
            }
            if let Err(err) = slavsztanga::routes::admin::archive_purge_tick(&background).await {
                tracing::error!(error = %err, "tick czyszczenia archiwum");
            }
            if let Err(err) = slavsztanga::routes::events::weigh_in_reminder_tick(&background).await
            {
                tracing::error!(error = %err, "tick przypomnień o ważeniu");
            }
            if let Err(err) =
                slavsztanga::routes::events::departure_reminder_tick(&background).await
            {
                tracing::error!(error = %err, "tick przypomnień o wyjeździe");
            }
            slavsztanga::platform::tick(&background).await;
            tokio::time::sleep(Duration::from_secs(30)).await;
        }
    });
    let listener = tokio::net::TcpListener::bind(&bind).await?;
    tracing::info!("SlavSztanga nasłuchuje na {bind}");
    axum::serve(
        listener,
        app.into_make_service_with_connect_info::<std::net::SocketAddr>(),
    )
    .await?;
    Ok(())
}
