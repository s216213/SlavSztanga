use super::*;

pub(super) async fn reset_password(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let user = auth::load_user_by_id(&state, id)
        .await
        .map_err(|_| AppError::NotFound)?;
    let password = generate_password();
    accounts::set_password_audited(&state, id, &password, true, actor.id, "reset_password").await?;
    Ok(Json(
        json!({"temporary_password": password, "login": user.login}),
    ))
}

/// Podejrzenie hasła tymczasowego — tylko superadmin, tylko do pierwszego
/// logowania użytkownika. Każde podejrzenie ląduje w audycie.
pub(super) async fn temporary_password(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        (
            bool,
            Option<String>,
            String,
            Option<chrono::DateTime<chrono::Utc>>
        ),
        "select must_change_password, temp_password_enc, login, temp_password_expires_at from users where id = $1",
        id
    )?
    .ok_or(AppError::NotFound)?;
    let (must_change, stored, login, expires_at) = row;
    if !must_change {
        return Err(AppError::validation(
            "Użytkownik ustawił już własne hasło — hasło tymczasowe nie istnieje".into(),
        ));
    }
    if expires_at.is_none_or(|at| at <= chrono::Utc::now()) {
        return Err(AppError::validation(
            "Hasło tymczasowe wygasło — zresetuj hasło, żeby wydać nowe".into(),
        ));
    }
    let Some(stored) = stored else {
        return Err(AppError::validation(
            "Brak zapisanego hasła tymczasowego dla tego konta (utworzone przed tą funkcją?) — zresetuj hasło".into(),
        ));
    };
    let password = crate::temp_password::decrypt(&state.config, &stored)?;
    crate::access::audit(
        &state,
        actor.id,
        "view_temporary_password",
        "user",
        Some(id),
        json!({"login": login}),
    )
    .await?;
    Ok(Json(
        json!({"temporary_password": password, "login": login, "expires_at": expires_at}),
    ))
}

pub(super) async fn archive_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    if id == actor.id {
        return Err(AppError::validation(
            "Nie można zarchiwizować własnego konta".into(),
        ));
    }
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        r#"update users
           set archived_at = now(), session_version = session_version + 1, updated_at = now()
           where id = $1 and archived_at is null"#,
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    auth::revoke_all_tx(&mut tx, id).await?;
    crate::access::audit_tx(&mut tx, actor.id, "archive", "user", Some(id), json!({})).await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

pub(super) async fn restore_user(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    let mut tx = state.pool.begin().await?;
    let updated = dbq!(
        execute,
        tx tx,
        "update users set archived_at = null, updated_at = now() where id = $1 and archived_at is not null",
        id
    )?;
    if updated.rows_affected() == 0 {
        return Err(AppError::NotFound);
    }
    crate::access::audit_tx(&mut tx, actor.id, "restore", "user", Some(id), json!({})).await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

#[derive(Deserialize)]
pub(super) struct AuditQuery {
    pub(super) limit: Option<i64>,
    pub(super) offset: Option<i64>,
}

/// Trwałe usunięcie zarchiwizowanej pozycji (tylko superadmin).
/// Działa wyłącznie na wierszach z archived_at — aktywnych danych
/// nie da się tak skasować. Powiązania sprząta kaskadowo, a operacja
/// trafia do audytu. Rodzaje: user, plan, assignment, exercise, tag,
/// achievement, record.
pub(super) async fn delete_archived(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((kind, id)): Path<(String, Uuid)>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_admin(&actor)?;
    let (table, entity) = match kind.as_str() {
        "user" => ("users", "user"),
        "plan" => ("plans", "plan"),
        "assignment" => ("plan_assignments", "assignment"),
        "exercise" => ("exercises", "exercise"),
        "tag" => ("tags", "tag"),
        "achievement" => ("achievements", "achievement"),
        "record" => ("personal_records", "record"),
        _ => return Err(AppError::NotFound),
    };
    let mut tx = state.pool.begin().await?;
    // Tylko zarchiwizowane pozycje; aktywne zostają nietknięte.
    let archived: Option<bool> = match table {
        "users" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from users where id = $1", id)?
        }
        "plans" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from plans where id = $1", id)?
        }
        "plan_assignments" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from plan_assignments where id = $1", id)?
        }
        "exercises" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from exercises where id = $1", id)?
        }
        "tags" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from tags where id = $1", id)?
        }
        "achievements" => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from achievements where id = $1", id)?
        }
        _ => {
            dbq!(scalar_opt, tx tx, "select archived_at is not null from personal_records where id = $1", id)?
        }
    };
    match archived {
        None => {
            return Err(AppError::validation(
                "Ta pozycja już nie istnieje w archiwum — odśwież listę".into(),
            ));
        }
        Some(false) => {
            return Err(AppError::validation(
                "Najpierw zarchiwizuj pozycję, dopiero potem można ją usunąć na stałe".into(),
            ));
        }
        Some(true) => {}
    }
    if !delete_archived_tx(&mut tx, table, id).await? {
        return Err(AppError::validation(
            "Konto jest trenerem innych zawodników — najpierw usuń lub przenieś ich konta".into(),
        ));
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "delete_permanent",
        entity,
        Some(id),
        json!({"kind": kind}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"ok": true})))
}

/// Kasuje jedną zarchiwizowaną pozycję w transakcji (sprzątanie
/// powiązań FK restrict jak dotychczas). `false` = konto trenera
/// innych zawodników, pominięte.
pub(super) async fn delete_archived_tx(
    tx: &mut crate::pg::Tx<'_>,
    table: &str,
    id: Uuid,
) -> Result<bool, AppError> {
    match table {
        "users" => {
            // Konto TEST mogło oznaczać obecność i pisać komentarze.
            dbq!(execute, tx tx, "delete from attendance where marked_by = $1", id)?;
            dbq!(execute, tx tx, "delete from workout_comments where author_id = $1", id)?;
            let coached: i64 = dbq!(
                scalar_one,
                tx tx,
                "select count(*) from athletes where coach_id = $1 and user_id <> $1",
                id
            )?;
            if coached > 0 {
                return Ok(false);
            }
            dbq!(execute, tx tx, "delete from users where id = $1", id)?;
        }
        "plans" => {
            dbq!(execute, tx tx, "delete from week_template_days where plan_id = $1", id)?;
            dbq!(execute, tx tx, "delete from plans where id = $1", id)?;
        }
        "plan_assignments" => {
            dbq!(execute, tx tx, "delete from plan_assignments where id = $1", id)?;
        }
        "exercises" => {
            dbq!(execute, tx tx, "delete from plan_items where exercise_id = $1 or percent_exercise_id = $1", id)?;
            dbq!(execute, tx tx, "delete from log_sets where exercise_id = $1", id)?;
            dbq!(execute, tx tx, "delete from progression_proposals where exercise_id = $1", id)?;
            dbq!(execute, tx tx, "delete from exercise_tags where exercise_id = $1", id)?;
            dbq!(execute, tx tx, "delete from exercises where id = $1", id)?;
        }
        "tags" => {
            dbq!(execute, tx tx, "delete from tags where id = $1", id)?;
        }
        "achievements" => {
            dbq!(execute, tx tx, "delete from achievements where id = $1", id)?;
        }
        _ => {
            dbq!(execute, tx tx, "delete from personal_records where id = $1", id)?;
        }
    }
    Ok(true)
}

/// Rodzaje Archiwum w kolejności kasowania (powiązania przed kontami).
pub(super) const ARCHIVE_KINDS: [(&str, &str); 7] = [
    ("assignment", "plan_assignments"),
    ("record", "personal_records"),
    ("exercise", "exercises"),
    ("tag", "tags"),
    ("achievement", "achievements"),
    ("plan", "plans"),
    ("user", "users"),
];

/// Trwałe usunięcie zarchiwizowanych pozycji tych samych typów co
/// DELETE /admin/archive/{kind}/{id}: wszystkich albo tylko starszych
/// niż `cutoff`. Aktywne nietknięte. Pozycja blokowana (konto trenera
/// innych zawodników, błąd FK) jest pomijana i liczona w `skipped`,
/// nie wywraca całego czyszczenia. Audyt: jeden wpis z liczbami.
pub async fn purge_archived(
    state: &AppState,
    cutoff: Option<chrono::DateTime<chrono::Utc>>,
    actor_id: Option<Uuid>,
    automatic: bool,
) -> Result<Value, AppError> {
    let mut deleted = serde_json::Map::new();
    let mut skipped = serde_json::Map::new();
    let mut total = 0_i64;
    for (kind, table) in ARCHIVE_KINDS {
        let ids: Vec<Uuid> = match table {
            "users" => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from users where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
            "plans" => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from plans where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
            "plan_assignments" => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from plan_assignments where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
            "exercises" => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from exercises where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
            "tags" => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from tags where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
            "achievements" => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from achievements where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
            _ => dbq!(
                scalar_all,
                pool & state.pool,
                "select id from personal_records where archived_at is not null and ($1::timestamptz is null or archived_at < $1)",
                cutoff
            )?,
        };
        let mut kind_deleted = 0_i64;
        let mut kind_skipped = 0_i64;
        for id in ids {
            let mut tx = state.pool.begin().await?;
            match delete_archived_tx(&mut tx, table, id).await {
                Ok(true) => match tx.commit().await {
                    Ok(()) => kind_deleted += 1,
                    Err(err) => {
                        tracing::warn!(error = %err, kind, %id, "purge archiwum: commit");
                        kind_skipped += 1;
                    }
                },
                Ok(false) => kind_skipped += 1,
                Err(err) => {
                    tracing::warn!(error = %err, kind, %id, "purge archiwum: pominięto pozycję");
                    kind_skipped += 1;
                }
            }
        }
        total += kind_deleted;
        deleted.insert(kind.into(), json!(kind_deleted));
        skipped.insert(kind.into(), json!(kind_skipped));
    }
    let result = json!({
        "deleted": deleted,
        "skipped": skipped,
        "total": total,
    });
    if total > 0 {
        dbq!(
            execute,
            pool & state.pool,
            r#"insert into audit_log (actor_id, action, entity, entity_id, details)
               values ($1, 'archive_purge', 'archive', null, $2)"#,
            actor_id,
            sqlx::types::Json(json!({
                "automatic": automatic,
                "older_than_days": cutoff.map(|_| 30),
                "deleted": result["deleted"],
                "skipped": result["skipped"],
                "total": total,
            }))
        )?;
    }
    Ok(result)
}

/// POST /admin/archive/purge-all (tylko superadmin): usuwa od razu
/// WSZYSTKIE zarchiwizowane pozycje, zwraca liczby per typ.
pub(super) async fn purge_all_archived(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    require_admin(&actor)?;
    Ok(Json(
        purge_archived(&state, None, Some(actor.id), false).await?,
    ))
}

pub(super) static LAST_ARCHIVE_PURGE_DAY: std::sync::Mutex<Option<chrono::NaiveDate>> =
    std::sync::Mutex::new(None);

/// Tick dobowy: zarchiwizowane starsze niż 30 dni znikają same.
/// Dedup: warunek wieku (usunięte nie wracają) + bramka dnia w procesie.
pub async fn archive_purge_tick(state: &AppState) -> Result<(), AppError> {
    let today = crate::rules::warsaw_now().date_naive();
    {
        let mut last = LAST_ARCHIVE_PURGE_DAY
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        if *last == Some(today) {
            return Ok(());
        }
        *last = Some(today);
    }
    let cutoff = chrono::Utc::now() - chrono::Duration::days(30);
    let report = purge_archived(state, Some(cutoff), None, true).await?;
    crate::platform::record_tick(state, "archive_purge", report).await;
    Ok(())
}

/// Ręczne zadanie dev: jak tick dobowy (tylko zarchiwizowane starsze
/// niż 30 dni względem podanego „teraz”), ale bez bramki dnia.
/// Zwraca liczby usuniętych/pominiętych per typ.
pub async fn archive_purge_run_at(
    state: &AppState,
    now: chrono::DateTime<chrono_tz::Tz>,
    actor_id: Uuid,
) -> Result<Value, AppError> {
    let cutoff = now.with_timezone(&chrono::Utc) - chrono::Duration::days(30);
    let report = purge_archived(state, Some(cutoff), Some(actor_id), false).await?;
    crate::platform::record_tick(state, "archive_purge", report.clone()).await;
    Ok(report)
}
