use super::*;

/// POST /admin/dev/jobs/{job} — ręczne uruchomienie zadania ticka
/// z wynikiem liczbowym. Zadania: auto-absence, archive-purge,
/// weekly-summary, weigh-in-reminders, backup.
///
/// Czas zadania = prawdziwy czas + offset symulacji daty, jeśli
/// ustawiona (`simulated: true` w odpowiedzi). Produkcyjne ticki
/// w tle zawsze chodzą na prawdziwym czasie. Flagi funkcji
/// obowiązują tak samo jak w tickach (wyłączona funkcja = raport
/// `enabled: false`, bez skutków ubocznych).
pub(super) async fn run_job(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(job): Path<String>,
) -> Result<Json<Value>, AppError> {
    require_superadmin(&actor)?;
    let (now, simulated, offset_seconds) = dev_now(&state).await;
    let result = match job.as_str() {
        "auto-absence" => crate::routes::schedule::auto_absence_run_at(&state, now).await?,
        "archive-purge" => {
            crate::routes::admin::archive_purge_run_at(&state, now, actor.id).await?
        }
        "weekly-summary" => crate::notify::weekly_summary_run_at(&state, now, true).await?,
        "weigh-in-reminders" => {
            crate::routes::events::weigh_in_reminder_run_at(&state, now).await?
        }
        "backup" => backup_job(&state, actor.id).await?,
        _ => return Err(AppError::NotFound),
    };
    crate::access::audit(
        &state,
        actor.id,
        "dev_job",
        "dev_tools",
        None,
        json!({
            "job": job,
            "simulated": simulated,
            "offset_seconds": offset_seconds,
            "result": result,
        }),
    )
    .await?;
    Ok(Json(json!({
        "job": job,
        "simulated": simulated,
        "offset_seconds": offset_seconds,
        "effective_now": now.to_rfc3339(),
        "result": result,
    })))
}

/// Zadanie backup: backend nie wykonuje backupu sam (robi to skrypt
/// na serwerze i raportuje przez /system/backup-report), więc ręczne
/// zadanie zapisuje żądanie backupu i zwraca świeżość ostatniego
/// zaraportowanego backupu.
async fn backup_job(state: &AppState, actor_id: Uuid) -> Result<Value, AppError> {
    let requested_at = chrono::Utc::now();
    crate::platform::state_set(
        state,
        "backup_requested",
        json!({ "at": requested_at.timestamp(), "by": actor_id }),
    )
    .await;
    crate::platform::app_log(
        state,
        "info",
        "backup",
        "Ręczne żądanie backupu z Dev tools (wykonuje skrypt na serwerze)",
        json!({ "actor_id": actor_id }),
    )
    .await;
    #[derive(sqlx::FromRow)]
    struct BackupRow {
        status: String,
        destination: String,
        object_key: String,
        size_bytes: i64,
        created_at: chrono::DateTime<chrono::Utc>,
    }
    let last = dbq!(
        fetch_optional,
        pool & state.pool,
        BackupRow,
        r#"select status, destination, object_key, size_bytes, created_at
           from backup_runs order by created_at desc limit 1"#
    )?;
    let last_ok_at: Option<chrono::DateTime<chrono::Utc>> = dbq!(
        scalar_null,
        pool & state.pool,
        "select max(created_at) from backup_runs where status = 'ok'"
    )?;
    let fresh = last_ok_at
        .is_some_and(|at| requested_at.signed_duration_since(at) < chrono::Duration::hours(26));
    let report = json!({
        "requested": true,
        "requested_at": requested_at,
        "backup_report_configured": state.config.backup_report_token.is_some(),
        "last_backup": last.map(|row| json!({
            "status": row.status,
            "destination": row.destination,
            "object_key": row.object_key,
            "size_bytes": row.size_bytes,
            "created_at": row.created_at,
        })),
        "last_ok_at": last_ok_at,
        "fresh": fresh,
        "note": "Backup wykonuje skrypt na serwerze; żądanie zapisano, wynik pojawi się w raportach backupu.",
    });
    crate::platform::record_tick(state, "backup", report.clone()).await;
    Ok(report)
}
