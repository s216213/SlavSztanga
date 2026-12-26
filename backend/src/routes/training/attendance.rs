use super::*;

pub(super) async fn mark_attendance(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<AttendanceBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let date = validate::date(&body.date)?;
    if body.marks.len() > 200 {
        return Err(AppError::validation("Za dużo oznaczeń naraz".into()));
    }
    // Walidacja i uprawnienia przed zapisem; potem jedna transakcja.
    let mut prepared = Vec::with_capacity(body.marks.len());
    for mark in &body.marks {
        require_athlete(&state, &actor, mark.athlete_id).await?;
        // Sesja musi należeć do zawodnika; snapshot miejsca z przypisania.
        let location_type = match mark.assignment_id {
            Some(assignment_id) => {
                let row = dbq!(
                    fetch_optional,
                    pool & state.pool,
                    (Uuid, String),
                    "select athlete_id, location_type from plan_assignments where id = $1",
                    assignment_id
                )?;
                match row {
                    Some((owner, location)) if owner == mark.athlete_id => location,
                    _ => return Err(AppError::NotFound),
                }
            }
            None => "club".to_string(),
        };
        prepared.push((
            mark.athlete_id,
            mark.assignment_id,
            location_type,
            mark.present,
            mark.late.unwrap_or(false),
            mark.excused.unwrap_or(false),
            notes(mark.note.as_deref().unwrap_or(""))?,
        ));
    }
    let mut tx = state.pool.begin().await?;
    for (athlete_id, assignment_id, location_type, present, late, excused, note) in &prepared {
        let Some(present) = present else {
            // Nieoznaczona: kasujemy oznaczenie tego dnia/sesji (edycja wstecz).
            if let Some(assignment_id) = assignment_id {
                dbq!(execute, tx tx, "delete from attendance where athlete_id = $1 and assignment_id = $2", athlete_id, assignment_id)?;
            } else {
                dbq!(execute, tx tx, "delete from attendance where athlete_id = $1 and session_date = $2 and assignment_id is null", athlete_id, date)?;
            }
            continue;
        };
        // Dwa tryby upsertu: per sesja (assignment_id) albo dzienny (null).
        // Indeksy częściowe attendance_assignment_idx / attendance_day_idx.
        if assignment_id.is_some() {
            dbq!(
                execute,
                tx tx,
                r#"insert into attendance
                   (athlete_id, session_date, assignment_id, location_type,
                    present, marked_by, late, excused, note)
                   values ($1, $2, $3, $4, $5, $6, $7, $8, $9)
                   on conflict (athlete_id, assignment_id) where assignment_id is not null
                   do update
                   set present = excluded.present,
                       marked_by = excluded.marked_by,
                       late = excluded.late,
                       excused = excluded.excused,
                       auto = false,
                       note = excluded.note,
                       location_type = excluded.location_type,
                       session_date = excluded.session_date,
                       updated_at = now()"#,
                athlete_id,
                date,
                assignment_id,
                location_type,
                present,
                actor.id,
                late,
                excused,
                note
            )?;
        } else {
            dbq!(
                execute,
                tx tx,
                r#"insert into attendance
                   (athlete_id, session_date, assignment_id, location_type,
                    present, marked_by, late, excused, note)
                   values ($1, $2, null, $3, $4, $5, $6, $7, $8)
                   on conflict (athlete_id, session_date) where assignment_id is null
                   do update
                   set present = excluded.present,
                       marked_by = excluded.marked_by,
                       late = excluded.late,
                       excused = excluded.excused,
                       auto = false,
                       note = excluded.note,
                       updated_at = now()"#,
                athlete_id,
                date,
                location_type,
                present,
                actor.id,
                late,
                excused,
                note
            )?;
        }
        crate::access::audit_tx(
            &mut tx,
            actor.id,
            "mark",
            "attendance",
            Some(*athlete_id),
            json!({
                "date": date, "present": present, "late": late, "excused": excused,
                "assignment_id": assignment_id, "location_type": location_type,
            }),
        )
        .await?;
    }
    tx.commit().await?;
    for (athlete_id, ..) in &prepared {
        let _ = notify::evaluate(&state, *athlete_id).await;
    }
    Ok(Json(json!({"ok": true})))
}

pub(super) async fn my_attendance(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    let athlete_id = resolve_athlete(&state, &actor, None).await?;
    require_athlete(&state, &actor, athlete_id).await?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (
            NaiveDate,
            bool,
            bool,
            bool,
            String,
            Option<Uuid>,
            String,
            bool
        ),
        r#"select session_date, present, late, excused, note, assignment_id, location_type, auto
           from attendance where athlete_id = $1 order by session_date desc"#,
        athlete_id
    )?;
    let marks: Vec<(NaiveDate, bool, bool, bool)> = rows
        .iter()
        .map(|(date, present, late, excused, _, _, _, _)| (*date, *present, *late, *excused))
        .collect();
    let summary = rules::attendance_summary(rules::warsaw_now().date_naive(), &marks);
    Ok(Json(json!({
        "athlete_id": athlete_id,
        "streak": summary.streak,
        "full_week": summary.full_week,
        "summary": summary,
        "stats": summary,
        "marks": rows.into_iter().map(|(date, present, late, excused, note, assignment_id, location_type, auto)| json!({
            "date": date, "present": present, "late": late, "excused": excused, "auto": auto, "note": note,
            "assignment_id": assignment_id, "location_type": location_type,
            "location_label": sessions::location_label(&location_type),
        })).collect::<Vec<_>>(),
    })))
}

/// Tygodniowe podsumowania zalogowanego trenera (najnowsze 8). Superadmin
/// widzi własne podsumowania (zawodnicy z `coach_id` = on), nie cudze.
pub(super) async fn coach_weekly_summary(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    crate::access::require_staff(&actor)?;
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (NaiveDate, String, chrono::DateTime<chrono::Utc>),
        r#"select week_start, summary, created_at
           from weekly_summaries
           where coach_id = $1
           order by week_start desc
           limit 8"#,
        actor.id
    )?;
    Ok(Json(json!({
        "summaries": rows.into_iter().map(|(week_start, summary, created_at)| json!({
            "week_start": week_start,
            "summary": summary,
            "created_at": created_at,
        })).collect::<Vec<_>>(),
    })))
}

/// Endpointy trenerskie: staff (coach/superadmin) albo admin klubu
/// (club_admin może mieć rolę athlete, więc samo `require_staff` nie
/// wystarcza). Podgląd jako zawodnik nie działa w imieniu trenera.
pub(super) fn require_coach_staff(actor: &Actor) -> Result<(), AppError> {
    if actor.preview_as.is_none() && (actor.is_staff() || actor.is_club_admin_any()) {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

#[derive(Deserialize)]
pub(super) struct MutedBody {
    pub(super) muted: bool,
}

/// Wyciszenie/odciszenie zawodnika przez zalogowanego trenera.
/// `muted=true` dopisuje wiersz w `muted_athletes` (idempotentnie),
/// `false` kasuje go. Zawodnik musi być widoczny dla aktora
/// (cudzy wygląda jak brak zasobu).
pub(super) async fn set_muted_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(athlete_id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<MutedBody>,
) -> Result<Json<serde_json::Value>, AppError> {
    require_coach_staff(&actor)?;
    require_athlete(&state, &actor, athlete_id).await?;
    let mut tx = state.pool.begin().await?;
    if body.muted {
        dbq!(
            execute,
            tx tx,
            "insert into muted_athletes (coach_id, athlete_id) values ($1, $2) on conflict do nothing",
            actor.id,
            athlete_id
        )?;
    } else {
        dbq!(
            execute,
            tx tx,
            "delete from muted_athletes where coach_id = $1 and athlete_id = $2",
            actor.id,
            athlete_id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        if body.muted { "create" } else { "delete" },
        "muted_athlete",
        Some(athlete_id),
        json!({"muted": body.muted}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({"athlete_id": athlete_id, "muted": body.muted})))
}

/// Zawodnicy wyciszeni przez zalogowanego trenera.
pub(super) async fn list_muted_athletes(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_coach_staff(&actor)?;
    let athlete_ids: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select athlete_id from muted_athletes where coach_id = $1 order by created_at, athlete_id",
        actor.id
    )?;
    Ok(Json(json!({"athlete_ids": athlete_ids})))
}

/// Suma punktów Sinclaira drużyny trenera: zawodnicy z `coach_id` =
/// aktor, a dla admina klubu także zawodnicy jego klubu (superadmin
/// też tylko swoi + klub, nie cała platforma). W `rows` tylko
/// sklasyfikowani (rwanie + podrzut + masa ciała + płeć), malejąco
/// po Sinclairze; zapytania zbiorcze jak w `ranking()`.
pub(super) async fn team_sinclair(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<serde_json::Value>, AppError> {
    require_coach_staff(&actor)?;
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<String>),
        r#"select a.user_id, u.display_name, u.sex
           from athletes a
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and (u.hidden = false or a.user_id = $1)
             and (a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by u.display_name, a.user_id"#,
        actor.id
    )?;
    let pr_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           join users u on u.id = a.user_id
           where pr.archived_at is null and u.blocked = false and u.archived_at is null
             and pr.lift in ('snatch', 'clean_and_jerk')
             and (a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           group by pr.athlete_id, pr.lift"#,
        actor.id
    )?;
    let mut prs_by_athlete: HashMap<Uuid, HashMap<String, f64>> = HashMap::new();
    for (athlete_id, lift, weight) in pr_rows {
        if let Some(weight) = weight {
            prs_by_athlete
                .entry(athlete_id)
                .or_default()
                .insert(lift, weight);
        }
    }
    let body_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, f64),
        r#"select bw.athlete_id, bw.weight_kg
           from body_weight_entries bw
           join athletes a on a.user_id = bw.athlete_id
           join users u on u.id = a.user_id
           where u.blocked = false and u.archived_at is null
             and (a.coach_id = $1 or exists (select 1 from club_members cm where cm.user_id = $1 and cm.club_role = 'club_admin' and cm.club_id = a.club_id))
           order by bw.athlete_id, bw.recorded_on desc, bw.created_at desc"#,
        actor.id
    )?;
    let mut body_by_athlete: HashMap<Uuid, f64> = HashMap::new();
    for (athlete_id, weight) in body_rows {
        // Pierwszy wpis per zawodnik = najnowszy (sortowanie malejące).
        body_by_athlete.entry(athlete_id).or_insert(weight);
    }

    let athletes_count = athletes.len();
    let mut rows = Vec::new();
    for (athlete_id, display_name, sex) in athletes {
        let Some(prs) = prs_by_athlete.get(&athlete_id) else {
            continue;
        };
        let Some(total) = prs
            .get("snatch")
            .copied()
            .zip(prs.get("clean_and_jerk").copied())
            .map(|(a, b)| rules::round2(a + b))
        else {
            continue;
        };
        let Some(body_weight_kg) = body_by_athlete.get(&athlete_id).copied() else {
            continue;
        };
        let Some(sex) = sex.as_deref().and_then(Sex::parse) else {
            continue;
        };
        rows.push(json!({
            "athlete_id": athlete_id,
            "display_name": display_name,
            "sinclair": rules::sinclair_total(total, body_weight_kg, sex),
            "total": total,
            "body_weight_kg": body_weight_kg,
        }));
    }
    rows.sort_by(|a, b| {
        let left = a.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        let right = b.get("sinclair").and_then(|v| v.as_f64()).unwrap_or(-1.0);
        right
            .partial_cmp(&left)
            .unwrap_or(std::cmp::Ordering::Equal)
            .then_with(|| {
                a.get("display_name")
                    .and_then(|v| v.as_str())
                    .cmp(&b.get("display_name").and_then(|v| v.as_str()))
            })
    });
    let total_sinclair = rules::round2(
        rows.iter()
            .filter_map(|row| row.get("sinclair").and_then(|v| v.as_f64()))
            .sum(),
    );
    Ok(Json(json!({
        "total_sinclair": total_sinclair,
        "classified_count": rows.len(),
        "athletes_count": athletes_count,
        "rows": rows,
    })))
}
