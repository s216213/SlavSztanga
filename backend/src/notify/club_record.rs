use super::*;

/// Czy wynik Sinclaira jest najlepszy w klubie. Brak innego wyniku
/// (jedyny sklasyfikowany zawodnik klubu) też jest prowadzeniem;
/// remis nie jest pobiciem rekordu.
pub(super) fn is_club_leader(sinclair: f64, best_other: Option<f64>) -> bool {
    best_other.is_none_or(|other| sinclair > other + 1e-9)
}

/// Klucz deduplikacji powiadomień o rekordzie klubu: punkty Sinclaira
/// zaokrąglone do setnych (kolumna `sinclair_x100`).
pub(super) fn sinclair_x100(sinclair: f64) -> i64 {
    (sinclair * 100.0).round() as i64
}

pub(super) fn fmt_points(value: f64) -> String {
    format!("{value:.2}").replace('.', ",")
}

/// Sprawdza, czy zawodnik ma najlepszy wynik Sinclaira w swoim klubie
/// (dwubój z najlepszego rwania i podrzutu, najnowsza masa ciała, płeć).
/// Jeśli tak i ten wynik nie był jeszcze ogłaszany (dedup w
/// `club_sinclair_notifications`), wysyła powiadomienie `club_record`
/// do wszystkich członków klubu (skrzynka + FCM przez
/// `notify_user_from` z nadawcą-zawodnikiem, więc członkowie, którzy go
/// wyciszyli, nie dostają powiadomienia; sam zawodnik dostaje je zawsze).
///
/// Wywoływane po zapisie rekordu rwania/podrzutu; błąd sprawdzenia nie
/// może wywalać zapisu rekordu, więc wywołujący loguje błąd i idzie dalej.
pub async fn club_record_check(state: &AppState, athlete_id: Uuid) -> Result<(), AppError> {
    // Flaga club_record_notification wyłącza ogłoszenia w całości
    // (bez wpisu dedup, więc po włączeniu rekord ogłosi się przy
    // kolejnym zapisie rekordu).
    if !crate::flags::flag_bool(state, "club_record_notification").await {
        return Ok(());
    }
    let Some((club_id, display_name, _sex, hidden)) = dbq!(
        fetch_optional,
        pool & state.pool,
        (Option<Uuid>, String, Option<String>, bool),
        r#"select a.club_id, u.display_name, u.sex, u.hidden
           from athletes a
           join users u on u.id = a.user_id
           where a.user_id = $1"#,
        athlete_id
    )?
    else {
        return Ok(());
    };
    if hidden {
        return Ok(());
    }
    let Some(club_id) = club_id else {
        return Ok(());
    };

    // Wszyscy zawodnicy klubu + ich najlepsze rwanie/podrzut i najnowsza
    // masa w trzech zapytaniach zbiorczych (jak ranking), bez N+1.
    let club_athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Option<String>),
        r#"select a.user_id, u.sex
           from athletes a
           join users u on u.id = a.user_id
           where a.club_id = $1 and u.hidden = false"#,
        club_id
    )?;
    let pr_rows = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, Option<f64>),
        r#"select pr.athlete_id, pr.lift, max(pr.weight_kg)
           from personal_records pr
           join athletes a on a.user_id = pr.athlete_id
           where a.club_id = $1 and pr.archived_at is null
             and pr.lift in ('snatch', 'clean_and_jerk')
           group by pr.athlete_id, pr.lift"#,
        club_id
    )?;
    let mut prs_by_athlete: HashMap<Uuid, HashMap<String, f64>> = HashMap::new();
    for (owner, lift, weight) in pr_rows {
        if let Some(weight) = weight {
            prs_by_athlete
                .entry(owner)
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
           where a.club_id = $1
           order by bw.athlete_id, bw.recorded_on desc, bw.created_at desc"#,
        club_id
    )?;
    let mut body_by_athlete: HashMap<Uuid, f64> = HashMap::new();
    for (owner, weight) in body_rows {
        // Pierwszy wpis per zawodnik = najnowszy (sortowanie malejące).
        body_by_athlete.entry(owner).or_insert(weight);
    }

    let sinclair_of = |owner: Uuid, sex: Option<&str>| -> Option<f64> {
        let prs = prs_by_athlete.get(&owner)?;
        let total = rules::round2(prs.get("snatch")? + prs.get("clean_and_jerk")?);
        let body = body_by_athlete.get(&owner).copied()?;
        let sex = sex.and_then(Sex::parse)?;
        Some(rules::sinclair_total(total, body, sex))
    };

    let Some(sinclair) = club_athletes
        .iter()
        .find(|(owner, _)| *owner == athlete_id)
        .and_then(|(_, sex)| sinclair_of(athlete_id, sex.as_deref()))
    else {
        // Brak rwania, podrzutu, masy albo płci — Sinclair niepoliczalny.
        return Ok(());
    };
    let best_other = club_athletes
        .iter()
        .filter(|(owner, _)| *owner != athlete_id)
        .filter_map(|(owner, sex)| sinclair_of(*owner, sex.as_deref()))
        .fold(None::<f64>, |best, value| {
            Some(best.map_or(value, |current| current.max(value)))
        });
    if !is_club_leader(sinclair, best_other) {
        return Ok(());
    }

    // Dedup przed wysyłką: ten sam wynik ogłaszamy tylko raz, nawet gdy
    // kolejne zapisy rekordu znów przejdą przez to sprawdzenie.
    let inserted = dbq!(
        execute,
        pool & state.pool,
        r#"insert into club_sinclair_notifications (club_id, athlete_id, sinclair_x100)
           values ($1, $2, $3)
           on conflict do nothing"#,
        club_id,
        athlete_id,
        sinclair_x100(sinclair)
    )?;
    if inserted.rows_affected() == 0 {
        return Ok(());
    }

    let recipients: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        "select user_id from club_members where club_id = $1 order by user_id",
        club_id
    )?;
    let title = "Nowy rekord klubu";
    let body = format!(
        "{display_name} ma najlepszy wynik Sinclaira w klubie: {} pkt.",
        fmt_points(sinclair)
    );
    for user_id in recipients {
        // Sam zawodnik dostaje powiadomienie normalnie; pozostali
        // członkowie klubu tylko, jeśli nie wyciszyli tego zawodnika.
        let sender = (user_id != athlete_id).then_some(athlete_id);
        // Błąd jednego odbiorcy nie blokuje powiadomień do reszty klubu.
        if let Err(err) = notify_user_from(
            state,
            user_id,
            "club_record",
            title,
            &body,
            Some(EntityRef::athlete(athlete_id)),
            sender,
        )
        .await
        {
            tracing::warn!(
                error = %err,
                user_id = %user_id,
                "powiadomienie o rekordzie klubu nie wyszło"
            );
        }
    }
    Ok(())
}

/// Poniedziałek poprzedniego tygodnia, jeśli tick ma działać: poniedziałek
/// od 7:00 czasu warszawskiego. W pozostałe dni/godziny `None`.
pub(super) fn previous_week_start(now: chrono::DateTime<chrono_tz::Tz>) -> Option<NaiveDate> {
    if now.weekday() != Weekday::Mon || now.hour() < 7 {
        return None;
    }
    Some(now.date_naive() - Duration::days(7))
}
