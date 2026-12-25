//! Członkostwo zawodnika w wielu grupach (migracja 032).
//!
//! `athletes.group_id` zostaje grupą główną dla starszych aplikacji
//! (min 108005) i zawsze jest jednym z członkostw w `athlete_groups`.
//! Zapytania o przynależność sprawdzają obie drogi
//! (`a.group_id = X or exists (select 1 from athlete_groups ...)`),
//! więc wiersz utworzony starą ścieżką też jest widoczny, a `exists`
//! chroni przed duplikatami.

use crate::error::AppError;
use crate::pg::Tx;
use crate::state::Db;
use std::collections::HashMap;
use uuid::Uuid;

/// Maksymalna liczba grup jednego zawodnika (klub + wagowa + wiekowa
/// i zapas na podgrupy; chroni przed absurdalnymi payloadami).
pub const MAX_GROUPS_PER_ATHLETE: usize = 20;

/// Deduplikacja z grupą główną na pierwszym miejscu. Grupa główna
/// spoza listy jest dopisywana — główna zawsze jest członkostwem.
pub fn normalize(ids: &[Uuid], primary: Option<Uuid>) -> Vec<Uuid> {
    let mut out: Vec<Uuid> = Vec::new();
    if let Some(primary) = primary {
        out.push(primary);
    }
    for id in ids {
        if !out.contains(id) {
            out.push(*id);
        }
    }
    out
}

/// Każda grupa musi należeć do trenera zawodnika albo do klubu
/// zawodnika (grupa całego klubu innego trenera tego klubu);
/// grupa spoza klubu albo nieistniejąca = błąd walidacji, nie
/// ciche pominięcie.
pub async fn validate_groups_tx(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    coach_id: Uuid,
    ids: &[Uuid],
) -> Result<(), AppError> {
    if ids.len() > MAX_GROUPS_PER_ATHLETE {
        return Err(AppError::validation(format!(
            "Zawodnik może należeć do co najwyżej {MAX_GROUPS_PER_ATHLETE} grup"
        )));
    }
    let athlete_club: Option<Option<Uuid>> = dbq!(
        scalar_opt,
        tx tx,
        "select club_id from athletes where user_id = $1",
        athlete_id
    )?;
    let athlete_club = athlete_club.flatten();
    for group_id in ids {
        let row: Option<(Uuid, Option<Uuid>)> = dbq!(
            fetch_optional,
            tx tx,
            (Uuid, Option<Uuid>),
            "select coach_id, club_id from groups where id = $1",
            group_id
        )?;
        let allowed = match row {
            Some((owner, _)) if owner == coach_id => true,
            Some((_, Some(group_club))) => athlete_club == Some(group_club),
            _ => false,
        };
        if !allowed {
            return Err(AppError::validation(
                "Grupa nie należy do tego trenera ani klubu zawodnika".into(),
            ));
        }
    }
    Ok(())
}

/// Ustawia członkostwa dokładnie na podaną listę i synchronizuje
/// grupę główną (`primary`, a bez niej pierwsza z listy; pusta lista
/// = brak grupy). Zwraca znormalizowaną listę (główna pierwsza).
pub async fn set_groups_tx(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    coach_id: Uuid,
    ids: &[Uuid],
    primary: Option<Uuid>,
) -> Result<Vec<Uuid>, AppError> {
    let wanted = normalize(ids, primary);
    validate_groups_tx(tx, athlete_id, coach_id, &wanted).await?;
    dbq!(
        execute,
        tx tx,
        "delete from athlete_groups where athlete_id = $1",
        athlete_id
    )?;
    for group_id in &wanted {
        dbq!(
            execute,
            tx tx,
            "insert into athlete_groups (athlete_id, group_id) values ($1, $2) \
             on conflict (athlete_id, group_id) do nothing",
            athlete_id,
            group_id
        )?;
    }
    dbq!(
        execute,
        tx tx,
        "update athletes set group_id = $2, updated_at = now() where user_id = $1",
        athlete_id,
        wanted.first().copied()
    )?;
    Ok(wanted)
}

/// Dopisuje zawodnika do jednej grupy bez ruszania pozostałych
/// członkostw. Bez grupy głównej ta grupa staje się główną.
pub async fn add_group_tx(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    group_id: Uuid,
) -> Result<(), AppError> {
    dbq!(
        execute,
        tx tx,
        "insert into athlete_groups (athlete_id, group_id) values ($1, $2) \
         on conflict (athlete_id, group_id) do nothing",
        athlete_id,
        group_id
    )?;
    dbq!(
        execute,
        tx tx,
        "update athletes set group_id = $2, updated_at = now() \
         where user_id = $1 and group_id is null",
        athlete_id,
        group_id
    )?;
    Ok(())
}

/// Wypisuje zawodnika tylko z tej jednej grupy. Jeśli była główna,
/// główną zostaje kolejna grupa (alfabetycznie) albo żadna.
pub async fn remove_group_tx(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    group_id: Uuid,
) -> Result<(), AppError> {
    dbq!(
        execute,
        tx tx,
        "delete from athlete_groups where athlete_id = $1 and group_id = $2",
        athlete_id,
        group_id
    )?;
    let primary: Option<Option<Uuid>> = dbq!(
        scalar_opt,
        tx tx,
        "select group_id from athletes where user_id = $1",
        athlete_id
    )?;
    if primary.flatten() == Some(group_id) {
        let next: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
            r#"select ag.group_id from athlete_groups ag
               join groups g on g.id = ag.group_id
               where ag.athlete_id = $1 order by g.name limit 1"#,
            athlete_id
        )?;
        dbq!(
            execute,
            tx tx,
            "update athletes set group_id = $2, updated_at = now() where user_id = $1",
            athlete_id,
            next
        )?;
    }
    Ok(())
}

/// Po zmianie trenera zawodnika członkostwa w grupach poprzedniego
/// trenera znikają, chyba że grupa należy do klubu zawodnika
/// (grupa całego klubu zostaje).
pub async fn prune_foreign_tx(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    coach_id: Uuid,
) -> Result<(), AppError> {
    dbq!(
        execute,
        tx tx,
        r#"delete from athlete_groups
           where athlete_id = $1
             and group_id in (select g.id from groups g
                              join athletes a on a.user_id = $1
                              where g.coach_id <> $2
                                and (g.club_id is null or a.club_id is null
                                     or g.club_id <> a.club_id))"#,
        athlete_id,
        coach_id
    )?;
    Ok(())
}

/// Grupa główna zawsze jest członkostwem (ścieżki zapisujące tylko
/// `athletes.group_id`, np. stary klient albo seed).
pub async fn ensure_primary_tx(
    tx: &mut Tx<'_>,
    athlete_id: Uuid,
    primary: Option<Uuid>,
) -> Result<(), AppError> {
    if let Some(group_id) = primary {
        dbq!(
            execute,
            tx tx,
            "insert into athlete_groups (athlete_id, group_id) values ($1, $2) \
             on conflict (athlete_id, group_id) do nothing",
            athlete_id,
            group_id
        )?;
    }
    Ok(())
}

/// Wszystkie członkostwa w jednym zapytaniu (bez N+1 na listach):
/// zawodnik -> [(grupa, nazwa)], grupa główna pierwsza, reszta
/// alfabetycznie. Grupa główna bez wiersza w athlete_groups (stara
/// ścieżka zapisu) też się pojawia.
pub async fn load_map(pool: &Db) -> Result<HashMap<Uuid, Vec<(Uuid, String)>>, AppError> {
    let rows: Vec<(Uuid, Uuid, String, Option<Uuid>)> = dbq!(
        fetch_all,
        pool pool,
        (Uuid, Uuid, String, Option<Uuid>),
        r#"select ag.athlete_id, ag.group_id, g.name, a.group_id
           from athlete_groups ag
           join groups g on g.id = ag.group_id
           join athletes a on a.user_id = ag.athlete_id
           union
           select a.user_id, a.group_id, g.name, a.group_id
           from athletes a
           join groups g on g.id = a.group_id
           order by 1, 3"#
    )?;
    let mut map: HashMap<Uuid, Vec<(Uuid, String)>> = HashMap::new();
    for (athlete_id, group_id, name, primary) in rows {
        let entry = map.entry(athlete_id).or_default();
        if entry.iter().any(|(id, _)| *id == group_id) {
            continue;
        }
        if Some(group_id) == primary {
            entry.insert(0, (group_id, name));
        } else {
            entry.push((group_id, name));
        }
    }
    Ok(map)
}

/// Id grup jednego zawodnika (główna pierwsza).
pub async fn group_ids_of(pool: &Db, athlete_id: Uuid) -> Result<Vec<Uuid>, AppError> {
    let map = load_map(pool).await?;
    Ok(map
        .get(&athlete_id)
        .map(|groups| groups.iter().map(|(id, _)| *id).collect())
        .unwrap_or_default())
}

#[cfg(test)]
mod tests {
    use super::normalize;
    use uuid::Uuid;

    #[test]
    fn normalize_puts_primary_first_and_dedups() {
        let (a, b, c) = (Uuid::new_v4(), Uuid::new_v4(), Uuid::new_v4());
        assert_eq!(normalize(&[b, a, b], Some(a)), vec![a, b]);
        assert_eq!(normalize(&[b, c], Some(a)), vec![a, b, c]);
        assert_eq!(normalize(&[b, b], None), vec![b]);
        assert!(normalize(&[], None).is_empty());
    }
}
