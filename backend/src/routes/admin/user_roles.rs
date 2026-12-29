//! Multi-role konta w panelu superadmina: docelowy zestaw ról
//! i synchronizacja roli głównej, profilu zawodnika oraz ról klubowych.

use super::*;

/// Docelowy zestaw ról: jawny `roles` (multi-role), inaczej legacy
/// pojedyncza `role` z zachowaniem profilu zawodnika, inaczej bieżący
/// zestaw z ewentualnym przełącznikiem has_athlete_profile.
pub(super) fn resolve_target_roles(
    user: &crate::state::UserRow,
    roles: &Option<Vec<String>>,
    role: &Option<String>,
    has_athlete_profile: Option<bool>,
) -> Result<Vec<String>, AppError> {
    let current_roles = user.role_set();
    if let Some(roles) = roles {
        crate::state::normalize_roles(roles)
    } else if let Some(role) = role {
        if !matches!(role.as_str(), "superadmin" | "coach" | "athlete") {
            return Err(AppError::validation("Nieznana rola".into()));
        }
        let mut set = vec![role.clone()];
        if has_athlete_profile.unwrap_or(user.has_athlete_profile) && role != "athlete" {
            set.push("athlete".to_string());
        }
        crate::state::normalize_roles(&set)
    } else if let Some(has_athlete) = has_athlete_profile {
        let mut set: Vec<String> = current_roles
            .iter()
            .filter(|role| has_athlete || *role != "athlete")
            .cloned()
            .collect();
        if has_athlete && !set.iter().any(|role| role == "athlete") {
            set.push("athlete".to_string());
        }
        crate::state::normalize_roles(&set)
    } else {
        Ok(current_roles)
    }
}

/// Zapisuje zestaw ról: rola główna, kolumna roles, profil zawodnika
/// oraz role klubowe pasujące do ról konta (bez personelu członkostwo
/// trenerskie spada do zawodnika, bez roli zawodnika członkostwo
/// zawodnicze znika; dane profilu zostają).
pub(super) async fn apply_roles_tx(
    tx: &mut crate::pg::Tx<'_>,
    id: Uuid,
    target_roles: &[String],
) -> Result<(), AppError> {
    let has_athlete = target_roles.iter().any(|role| role == "athlete");
    dbq!(
        execute,
        tx tx,
        r#"update users set role = $2, roles = $3, has_athlete_profile = $4,
             updated_at = now() where id = $1"#,
        id,
        crate::state::primary_role(target_roles),
        target_roles.join(","),
        has_athlete
    )?;
    if !target_roles
        .iter()
        .any(|role| role == "coach" || role == "superadmin")
    {
        dbq!(
            execute,
            tx tx,
            r#"update club_members set club_role = 'athlete'
               where user_id = $1 and club_role in ('club_admin', 'coach')"#,
            id
        )?;
    }
    if !has_athlete {
        dbq!(
            execute,
            tx tx,
            "delete from club_members where user_id = $1 and club_role = 'athlete'",
            id
        )?;
    }
    Ok(())
}
