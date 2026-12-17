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
    pub birth_date: Option<chrono::NaiveDate>,
    pub training_days: String,
    pub club_id: Option<Uuid>,
    pub club_name: Option<String>,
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
                  a.birth_date, a.training_days, a.club_id, c.name as club_name
           from athletes a
           join users u on u.id = a.user_id
           left join groups g on g.id = a.group_id
           left join clubs c on c.id = a.club_id
           where a.user_id = $1"#,
        athlete_id
    )?;
    Ok(row)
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
    use super::ArchiveFilter;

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
