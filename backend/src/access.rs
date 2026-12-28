use crate::auth::Actor;
use crate::error::AppError;
use crate::state::AppState;
use serde::Serialize;
use uuid::Uuid;

#[derive(Debug, Clone, sqlx::FromRow, Serialize)]
pub struct AthleteRow {
    pub user_id: Uuid,
    pub coach_id: Uuid,
    pub group_id: Option<Uuid>,
    pub weight_category: Option<String>,
    pub plan_visibility: String,
    pub display_name: String,
    pub login: String,
    pub sex: Option<String>,
    pub group_name: Option<String>,
    /// Wszystkie grupy zawodnika (główna pierwsza); group_id/group_name
    /// to grupa główna dla starszych aplikacji.
    #[sqlx(skip)]
    pub group_ids: Vec<Uuid>,
    #[sqlx(skip)]
    pub group_names: Vec<String>,
    pub birth_date: Option<chrono::NaiveDate>,
    pub training_days: String,
    pub club_id: Option<Uuid>,
    pub club_name: Option<String>,
    /// Czytelny identyfikator do adresów /athletes/<slug> (migracja 021).
    /// Generowany raz z display_name; zmiana nazwy go nie zmienia.
    pub slug: Option<String>,
    pub hidden: bool,
    #[serde(skip)]
    pub blocked: bool,
    #[serde(skip)]
    pub archived: bool,
}

/// Slug z imienia i nazwiska: małe litery, polskie znaki bez ogonków,
/// wszystko poza [a-z0-9] zamieniane na pojedyncze myślniki.
/// Pusty wynik (sama interpunkcja) daje "zawodnik".
pub fn slugify(display_name: &str) -> String {
    let mut slug = String::new();
    for ch in display_name.chars() {
        let mapped = match ch {
            'ą' | 'Ą' => Some('a'),
            'ć' | 'Ć' => Some('c'),
            'ę' | 'Ę' => Some('e'),
            'ł' | 'Ł' => Some('l'),
            'ń' | 'Ń' => Some('n'),
            'ó' | 'Ó' => Some('o'),
            'ś' | 'Ś' => Some('s'),
            'ź' | 'Ź' | 'ż' | 'Ż' => Some('z'),
            other if other.is_ascii_alphanumeric() => Some(other.to_ascii_lowercase()),
            _ => None,
        };
        match mapped {
            Some(ch) => slug.push(ch),
            None if !slug.is_empty() && !slug.ends_with('-') => slug.push('-'),
            None => {}
        }
    }
    let slug = slug.trim_matches('-').to_string();
    if slug.is_empty() {
        "zawodnik".to_string()
    } else {
        slug
    }
}

fn slug_candidate(base: &str, attempt: u32) -> String {
    if attempt <= 1 {
        base.to_string()
    } else {
        format!("{base}-{attempt}")
    }
}

/// Nadaje slug zawodnikowi, jeśli go jeszcze nie ma (kolizja = sufiks
/// -2, -3...). Istniejący slug zwraca bez zmian. `None`, gdy nie ma
/// profilu zawodnika.
pub async fn ensure_athlete_slug(
    state: &AppState,
    user_id: Uuid,
) -> Result<Option<String>, AppError> {
    for _ in 0..3 {
        let row: Option<(Option<String>, String)> = dbq!(
            fetch_optional,
            pool & state.pool,
            (Option<String>, String),
            r#"select a.slug, u.display_name from athletes a
               join users u on u.id = a.user_id
               where a.user_id = $1"#,
            user_id
        )?;
        let Some((slug, display_name)) = row else {
            return Ok(None);
        };
        if let Some(slug) = slug {
            return Ok(Some(slug));
        }
        let base = slugify(&display_name);
        for attempt in 1..=1000_u32 {
            let candidate = slug_candidate(&base, attempt);
            let taken: Option<Uuid> = dbq!(
                scalar_opt,
                pool & state.pool,
                "select user_id from athletes where slug = $1 and user_id <> $2",
                &candidate,
                user_id
            )?;
            if taken.is_some() {
                continue;
            }
            match dbq!(
                execute,
                pool & state.pool,
                "update athletes set slug = $2 where user_id = $1 and slug is null",
                user_id,
                &candidate
            ) {
                Ok(updated) if updated.rows_affected() > 0 => return Ok(Some(candidate)),
                // Równoległe nadanie sluga: odczytaj istniejący.
                Ok(_) => break,
                Err(err) => match AppError::from(err) {
                    AppError::Conflict(_) => continue,
                    err => return Err(err),
                },
            }
        }
    }
    let slug: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select slug from athletes where user_id = $1",
        user_id
    )?;
    Ok(slug)
}

/// Jak `ensure_athlete_slug`, ale w transakcji tworzenia/edycji konta.
pub async fn ensure_athlete_slug_tx(
    tx: &mut crate::pg::Tx<'_>,
    user_id: Uuid,
) -> Result<(), AppError> {
    let row: Option<(Option<String>, String)> = dbq!(
        fetch_optional,
        tx tx,
        (Option<String>, String),
        r#"select a.slug, u.display_name from athletes a
           join users u on u.id = a.user_id
           where a.user_id = $1"#,
        user_id
    )?;
    let Some((slug, display_name)) = row else {
        return Ok(());
    };
    if slug.is_some() {
        return Ok(());
    }
    let base = slugify(&display_name);
    for attempt in 1..=1000_u32 {
        let candidate = slug_candidate(&base, attempt);
        let taken: Option<Uuid> = dbq!(
            scalar_opt,
            tx tx,
            "select user_id from athletes where slug = $1 and user_id <> $2",
            &candidate,
            user_id
        )?;
        if taken.is_some() {
            continue;
        }
        dbq!(
            execute,
            tx tx,
            "update athletes set slug = $2 where user_id = $1 and slug is null",
            user_id,
            &candidate
        )?;
        return Ok(());
    }
    Ok(())
}

/// Backfill slugów istniejących zawodników (start backendu).
/// Kolejność deterministyczna: display_name, potem user_id — przy
/// kolizji nazw niższy sufiks dostaje wcześniejszy w tej kolejności.
pub async fn backfill_athlete_slugs(state: &AppState) -> Result<(), AppError> {
    let missing: Vec<Uuid> = dbq!(
        scalar_all,
        pool & state.pool,
        r#"select a.user_id from athletes a
           join users u on u.id = a.user_id
           where a.slug is null
           order by u.display_name, a.user_id"#
    )?;
    for user_id in missing {
        ensure_athlete_slug(state, user_id).await?;
    }
    Ok(())
}

/// Parametr ścieżki /athletes/{id}: slug albo stary UUID.
pub async fn resolve_athlete_id(state: &AppState, raw: &str) -> Result<Uuid, AppError> {
    if let Ok(id) = Uuid::parse_str(raw.trim()) {
        return Ok(id);
    }
    let id: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select user_id from athletes where slug = $1",
        raw.trim()
    )?;
    id.ok_or(AppError::NotFound)
}

/// Uzupełnia group_ids/group_names wierszy zawodników jednym
/// zapytaniem zbiorczym (główna grupa pierwsza).
pub async fn fill_athlete_groups(
    state: &AppState,
    rows: &mut [AthleteRow],
) -> Result<(), AppError> {
    if rows.is_empty() {
        return Ok(());
    }
    let map = crate::athlete_groups::load_map(&state.pool).await?;
    for row in rows {
        if let Some(groups) = map.get(&row.user_id) {
            row.group_ids = groups.iter().map(|(id, _)| *id).collect();
            row.group_names = groups.iter().map(|(_, name)| name.clone()).collect();
        } else if let Some(primary) = row.group_id {
            row.group_ids = vec![primary];
            row.group_names = row.group_name.clone().into_iter().collect();
        }
    }
    Ok(())
}

pub async fn load_athlete(
    state: &AppState,
    athlete_id: Uuid,
) -> Result<Option<AthleteRow>, AppError> {
    let row = dbq!(
        fetch_optional,
        pool & state.pool,
        AthleteRow,
        r#"select a.user_id, a.coach_id, a.group_id, a.weight_category, a.plan_visibility,
                  u.display_name, u.login, u.sex, g.name as group_name,
                  a.birth_date, a.training_days, a.club_id, c.name as club_name, a.slug, u.hidden,
                  u.blocked, u.archived_at is not null as archived
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           left join clubs c on c.id = a.club_id
           where a.user_id = $1"#,
        athlete_id
    )?;
    let Some(mut row) = row else {
        return Ok(None);
    };
    if row.slug.is_none() {
        row.slug = ensure_athlete_slug(state, athlete_id).await?;
    }
    fill_athlete_groups(state, std::slice::from_mut(&mut row)).await?;
    Ok(Some(row))
}

pub async fn require_athlete(
    state: &AppState,
    actor: &Actor,
    athlete_id: Uuid,
) -> Result<AthleteRow, AppError> {
    let Some(row) = load_athlete(state, athlete_id).await? else {
        return Err(AppError::NotFound);
    };
    if can_see_athlete(actor, &row) {
        Ok(row)
    } else {
        Err(AppError::NotFound)
    }
}

pub fn can_see_athlete(actor: &Actor, row: &AthleteRow) -> bool {
    // Podgląd jako zawodnik widzi wyłącznie tego jednego zawodnika,
    // niezależnie od roli oglądającego.
    if let Some(preview) = actor.preview_as {
        return row.user_id == preview;
    }
    if actor.is_superadmin() {
        return true;
    }
    // Zablokowany/zarchiwizowany zawodnik nie dostaje planów ani
    // powiadomień przez endpointy oparte o require_athlete; obsługuje
    // go tylko superadmin (panel użytkowników: odblokowanie/przywrócenie).
    if row.blocked || row.archived {
        return false;
    }
    if row.hidden {
        return actor.id == row.user_id;
    }
    if actor.role == "coach" && row.coach_id == actor.id {
        return true;
    }
    // Admin klubu widzi wszystkich zawodników swojego klubu;
    // zwykły trener tylko swoich (coach_id powyżej).
    if actor.is_club_admin(row.club_id) {
        return true;
    }
    actor.id == row.user_id
}

pub fn require_staff(actor: &Actor) -> Result<(), AppError> {
    if actor.is_staff() {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

pub async fn audit(
    state: &AppState,
    actor_id: Uuid,
    action: &str,
    entity: &str,
    entity_id: Option<Uuid>,
    details: serde_json::Value,
) -> Result<(), AppError> {
    dbq!(
        execute,
        pool & state.pool,
        r#"insert into audit_log (actor_id, action, entity, entity_id, details)
           values ($1, $2, $3, $4, $5)"#,
        actor_id,
        action,
        entity,
        entity_id,
        sqlx::types::Json(details)
    )?;
    Ok(())
}

/// Wpis audytu w tej samej transakcji co zmiana — albo jedno i drugie,
/// albo nic.
pub async fn audit_tx(
    tx: &mut crate::pg::Tx<'_>,
    actor_id: Uuid,
    action: &str,
    entity: &str,
    entity_id: Option<Uuid>,
    details: serde_json::Value,
) -> Result<(), AppError> {
    dbq!(
        execute,
        tx tx,
        r#"insert into audit_log (actor_id, action, entity, entity_id, details)
           values ($1, $2, $3, $4, $5)"#,
        actor_id,
        action,
        entity,
        entity_id,
        sqlx::types::Json(details)
    )?;
    Ok(())
}

/// Spójny filtr archiwum dla wszystkich list.
///
/// Obsługiwane parametry (te same wszędzie):
/// - brak parametrów albo `archived=false` — tylko aktywne,
/// - `archived=true` — tylko zarchiwizowane,
/// - `include_archived=true` — aktywne i zarchiwizowane.
///
/// Gdy podano oba, `archived` ma pierwszeństwo.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ArchiveFilter {
    pub show_active: bool,
    pub show_archived: bool,
}

impl ArchiveFilter {
    pub fn resolve(archived: Option<bool>, include_archived: Option<bool>) -> Self {
        match archived {
            Some(true) => Self {
                show_active: false,
                show_archived: true,
            },
            Some(false) => Self {
                show_active: true,
                show_archived: false,
            },
            None if include_archived.unwrap_or(false) => Self {
                show_active: true,
                show_archived: true,
            },
            None => Self {
                show_active: true,
                show_archived: false,
            },
        }
    }

    /// Klucz do cache: "active" | "archived" | "all".
    pub fn key(self) -> &'static str {
        match (self.show_active, self.show_archived) {
            (true, true) => "all",
            (false, true) => "archived",
            _ => "active",
        }
    }
}

#[cfg(test)]
mod tests {
    use super::{ArchiveFilter, slugify};

    #[test]
    fn slugify_polish_names() {
        assert_eq!(slugify("Jakub Gawron"), "jakub-gawron");
        assert_eq!(slugify("Łukasz Żółwik"), "lukasz-zolwik");
        assert_eq!(slugify("Anna-Maria Ćwikła"), "anna-maria-cwikla");
        assert_eq!(slugify("  Jan   Kowalski  "), "jan-kowalski");
        assert_eq!(slugify("Źródło Ń"), "zrodlo-n");
        assert_eq!(slugify("Jan Kowalski 2"), "jan-kowalski-2");
        assert_eq!(slugify("!!!"), "zawodnik");
    }

    #[test]
    fn archive_filter_params_are_consistent() {
        assert_eq!(
            ArchiveFilter::resolve(None, None),
            ArchiveFilter {
                show_active: true,
                show_archived: false
            }
        );
        assert_eq!(ArchiveFilter::resolve(Some(true), None).key(), "archived");
        assert_eq!(
            ArchiveFilter::resolve(Some(false), Some(true)).key(),
            "active"
        );
        assert_eq!(ArchiveFilter::resolve(None, Some(true)).key(), "all");
        assert_eq!(
            ArchiveFilter::resolve(Some(true), Some(true)).key(),
            "archived"
        );
    }
}
