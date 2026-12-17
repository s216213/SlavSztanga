//! Panel klubu (1.3.0): kluby, trenerzy, grupy i zawodnicy pod jednym
//! klubem, role klubowe (admin klubu / trener / zawodnik) i uprawnienia.
//!
//! Zasady:
//! - superadmin widzi i zarządza wszystkim,
//! - admin klubu widzi cały swój klub i zarządza nim (trenerzy, grupy,
//!   zawodnicy, role klubowe, dane klubu),
//! - trener widzi tylko swoich zawodników i swoje grupy (zakres
//!   egzekwują też pozostałe endpointy przez `coach_id` i `can_see_athlete`),
//! - zawodnik nie ma dostępu do panelu klubu.

use crate::accounts::{self, AthleteSetup, NewAccount};
use crate::auth::{self, Actor};
use crate::error::AppError;
use crate::extract::{Ready, ValidatedJson};
use crate::state::{AppState, UserDto};
use crate::validate;
use axum::{
    Json, Router,
    extract::{Path, State},
    routing::{get, patch, post},
};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/clubs", get(list_clubs).post(create_club))
        .route("/clubs/{id}", get(club_detail).patch(patch_club))
        .route("/clubs/{id}/coaches", post(create_coach))
        .route("/clubs/{id}/athletes", post(create_club_athlete))
        .route("/clubs/{id}/members", post(add_member))
        .route(
            "/clubs/{id}/members/{user_id}",
            patch(patch_member).delete(remove_member),
        )
}

#[derive(sqlx::FromRow)]
struct ClubRow {
    id: Uuid,
    name: String,
    city: String,
    address: String,
    description: String,
}

async fn load_club(state: &AppState, id: Uuid) -> Result<ClubRow, AppError> {
    dbq!(
        fetch_optional,
        pool & state.pool,
        ClubRow,
        r#"select id, name, city, address, description from clubs
           where id = $1 and archived_at is null"#,
        id
    )?
    .ok_or(AppError::NotFound)
}

/// Dostęp do panelu klubu: członek klubu albo superadmin. Zawodnik
/// (rola klubowa athlete bez roli personelu) panelu nie widzi.
fn require_club_view(actor: &Actor, club_id: Uuid) -> Result<(), AppError> {
    if actor.is_superadmin() {
        return Ok(());
    }
    match actor.club_role(club_id) {
        Some("club_admin" | "coach") if actor.is_staff() => Ok(()),
        _ => Err(AppError::Forbidden),
    }
}

fn require_club_admin(actor: &Actor, club_id: Uuid) -> Result<(), AppError> {
    if actor.is_superadmin() || actor.is_club_admin(Some(club_id)) {
        Ok(())
    } else {
        Err(AppError::Forbidden)
    }
}

fn club_json(club: &ClubRow, my_role: Option<&str>) -> Value {
    json!({
        "id": club.id,
        "name": club.name,
        "city": club.city,
        "address": club.address,
        "description": club.description,
        "my_role": my_role,
    })
}

async fn club_counts(state: &AppState, club_id: Uuid) -> Result<Value, AppError> {
    let (coaches, athletes, groups): (i64, i64, i64) = dbq!(
        fetch_one,
        pool & state.pool,
        (i64, i64, i64),
        r#"select
             (select count(*) from club_members cm join users u on u.id = cm.user_id
              where cm.club_id = $1 and cm.club_role in ('club_admin', 'coach')
                and u.archived_at is null),
             (select count(*) from athletes a join users u on u.id = a.user_id
              where a.club_id = $1 and u.archived_at is null and u.blocked = false),
             (select count(*) from groups where club_id = $1)"#,
        club_id
    )?;
    Ok(json!({"coaches": coaches, "athletes": athletes, "groups": groups}))
}

async fn list_clubs(
    State(state): State<AppState>,
    Ready(actor): Ready,
) -> Result<Json<Value>, AppError> {
    // Superadmin widzi wszystkie kluby, personel tylko swoje.
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        ClubRow,
        r#"select id, name, city, address, description from clubs
           where archived_at is null
             and ($1::bool or id in (select club_id from club_members where user_id = $2))
           order by name"#,
        actor.is_superadmin(),
        actor.id
    )?;
    let mut out = Vec::new();
    for club in rows {
        // Zawodnik bez roli personelu nie widzi panelu klubu.
        if !actor.is_superadmin() && !actor.is_staff() {
            continue;
        }
        let mut value = club_json(&club, actor.club_role(club.id));
        if let Some(object) = value.as_object_mut() {
            object.insert("counts".into(), club_counts(&state, club.id).await?);
        }
        out.push(value);
    }
    Ok(Json(json!({ "clubs": out })))
}

#[derive(Deserialize)]
struct NewClub {
    name: String,
    city: Option<String>,
    address: Option<String>,
    description: Option<String>,
    /// Istniejące konto personelu, które od razu zostaje adminem klubu.
    admin_user_id: Option<Uuid>,
}

async fn create_club(
    State(state): State<AppState>,
    Ready(actor): Ready,
    ValidatedJson(body): ValidatedJson<NewClub>,
) -> Result<Json<Value>, AppError> {
    if !actor.is_superadmin() {
        return Err(AppError::Forbidden);
    }
    let name = validate::trimmed(&body.name, 2, 120, "Nazwa klubu")?;
    let city = optional_text(body.city, 80, "Miasto")?;
    let address = optional_text(body.address, 160, "Adres")?;
    let description = optional_text(body.description, 500, "Opis klubu")?;
    if let Some(admin_id) = body.admin_user_id {
        let role: Option<String> = dbq!(
            scalar_opt,
            pool & state.pool,
            "select role from users where id = $1 and archived_at is null",
            admin_id
        )?;
        if !matches!(role.as_deref(), Some("coach" | "superadmin")) {
            return Err(AppError::validation(
                "Adminem klubu może być tylko trener albo superadmin".into(),
            ));
        }
    }
    let mut tx = state.pool.begin().await?;
    let id: Uuid = dbq!(
        scalar_one,
        tx tx,
        r#"insert into clubs (name, city, address, description)
           values ($1, $2, $3, $4) returning id"#,
        name,
        city,
        address,
        description
    )?;
    // Zakładający superadmin też jest adminem nowego klubu.
    accounts::ensure_member_tx(&mut tx, id, actor.id, "club_admin").await?;
    if let Some(admin_id) = body.admin_user_id {
        accounts::ensure_member_tx(&mut tx, id, admin_id, "club_admin").await?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "create",
        "club",
        Some(id),
        json!({"name": name, "club_id": id}),
    )
    .await?;
    tx.commit().await?;
    let club = load_club(&state, id).await?;
    Ok(Json(
        json!({ "club": club_json(&club, Some("club_admin")) }),
    ))
}

fn optional_text(value: Option<String>, max: usize, label: &str) -> Result<String, AppError> {
    match value {
        None => Ok(String::new()),
        Some(raw) if raw.trim().is_empty() => Ok(String::new()),
        Some(raw) => validate::trimmed(&raw, 1, max, label),
    }
}

async fn club_detail(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
) -> Result<Json<Value>, AppError> {
    let club = load_club(&state, id).await?;
    require_club_view(&actor, id)?;
    let admin = actor.is_superadmin() || actor.is_club_admin(Some(id));

    // Trenerzy klubu (personel) z liczbą zawodników i grup.
    let coaches = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, String, String, String, String, bool, i64, i64),
        r#"select u.id, u.login, u.display_name, u.role, cm.club_role, u.blocked,
                  (select count(*) from athletes a join users au on au.id = a.user_id
                   where a.coach_id = u.id and a.club_id = $1
                     and au.archived_at is null and au.blocked = false),
                  (select count(*) from groups g where g.coach_id = u.id and g.club_id = $1)
           from club_members cm
           join users u on u.id = cm.user_id
           where cm.club_id = $1 and cm.club_role in ('club_admin', 'coach')
             and u.archived_at is null
           order by case cm.club_role when 'club_admin' then 0 else 1 end, u.display_name"#,
        id
    )?;

    // Grupy: admin klubu wszystkie, trener tylko swoje.
    let groups = dbq!(
        fetch_all,
        pool & state.pool,
        (Uuid, Uuid, String, String, i64),
        r#"select g.id, g.coach_id, g.name, u.display_name,
                  (select count(*) from athletes a where a.group_id = g.id)
           from groups g
           join users u on u.id = g.coach_id
           where g.club_id = $1 and ($2::bool or g.coach_id = $3)
           order by g.name"#,
        id,
        admin,
        actor.id
    )?;

    // Zawodnicy: admin klubu wszystkich, trener tylko swoich.
    let athletes = dbq!(
        fetch_all,
        pool & state.pool,
        (
            Uuid,
            String,
            String,
            Uuid,
            String,
            Option<Uuid>,
            Option<String>,
            Option<String>
        ),
        r#"select a.user_id, u.login, u.display_name, a.coach_id, cu.display_name,
                  a.group_id, g.name, a.weight_category
           from athletes a
           join users u on u.id = a.user_id
           join users cu on cu.id = a.coach_id
           left join groups g on g.id = a.group_id
           where a.club_id = $1 and ($2::bool or a.coach_id = $3)
             and u.archived_at is null and u.blocked = false
           order by u.display_name"#,
        id,
        admin,
        actor.id
    )?;

    Ok(Json(json!({
        "club": club_json(&club, actor.club_role(id)),
        "counts": club_counts(&state, id).await?,
        "can_manage": admin,
        "coaches": coaches.into_iter().map(|(user_id, login, display_name, role, club_role, blocked, athlete_count, group_count)| json!({
            "user_id": user_id, "login": login, "display_name": display_name,
            "role": role, "club_role": club_role, "blocked": blocked,
            "athlete_count": athlete_count, "group_count": group_count,
        })).collect::<Vec<_>>(),
        "groups": groups.into_iter().map(|(group_id, coach_id, name, coach_name, athlete_count)| json!({
            "id": group_id, "coach_id": coach_id, "name": name,
            "coach_name": coach_name, "athlete_count": athlete_count, "club_id": id,
        })).collect::<Vec<_>>(),
        "athletes": athletes.into_iter().map(|(user_id, login, display_name, coach_id, coach_name, group_id, group_name, weight_category)| json!({
            "user_id": user_id, "login": login, "display_name": display_name,
            "coach_id": coach_id, "coach_name": coach_name,
            "group_id": group_id, "group_name": group_name,
            "weight_category": weight_category, "club_id": id,
        })).collect::<Vec<_>>(),
    })))
}

#[derive(Deserialize)]
struct PatchClub {
    name: Option<String>,
    city: Option<String>,
    address: Option<String>,
    description: Option<String>,
}

async fn patch_club(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<PatchClub>,
) -> Result<Json<Value>, AppError> {
    let club = load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    let name = match body.name {
        Some(raw) => validate::trimmed(&raw, 2, 120, "Nazwa klubu")?,
        None => club.name.clone(),
    };
    let city = match body.city {
        Some(raw) => optional_text(Some(raw), 80, "Miasto")?,
        None => club.city.clone(),
    };
    let address = match body.address {
        Some(raw) => optional_text(Some(raw), 160, "Adres")?,
        None => club.address.clone(),
    };
    let description = match body.description {
        Some(raw) => optional_text(Some(raw), 500, "Opis klubu")?,
        None => club.description.clone(),
    };
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"update clubs set name = $2, city = $3, address = $4, description = $5,
               updated_at = now()
           where id = $1"#,
        id,
        name,
        city,
        address,
        description
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update",
        "club",
        Some(id),
        json!({"club_id": id, "name": name}),
    )
    .await?;
    tx.commit().await?;
    let club = load_club(&state, id).await?;
    Ok(Json(
        json!({ "club": club_json(&club, actor.club_role(id)) }),
    ))
}

#[derive(Deserialize)]
struct NewCoach {
    login: String,
    display_name: String,
    sex: Option<String>,
    password: Option<String>,
    /// `coach` (domyślnie) albo `club_admin`.
    club_role: Option<String>,
    /// Trener z własnym profilem zawodnika (trenuje też sam).
    has_athlete_profile: Option<bool>,
}

/// Tworzenie konta trenerskiego przez admina klubu (hasło tymczasowe
/// do przekazania trenerowi; wymuszona zmiana przy pierwszym logowaniu).
async fn create_coach(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<NewCoach>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    let club_role = body.club_role.as_deref().unwrap_or("coach");
    if !matches!(club_role, "coach" | "club_admin") {
        return Err(AppError::validation(
            "Rola klubowa trenera to coach albo club_admin".into(),
        ));
    }
    let password = body.password.unwrap_or_else(auth::generate_password);
    let has_athlete = body.has_athlete_profile.unwrap_or(false);
    let athlete = has_athlete.then_some(AthleteSetup {
        coach_id: None,
        group_id: None,
        weight_category: None,
        plan_visibility: None,
        birth_date: None,
        training_days: None,
        club_id: Some(id),
    });
    let user = accounts::create_account(
        &state,
        NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "coach".into(),
            sex: body.sex,
            must_change_password: true,
            has_athlete_profile: has_athlete,
            club_id: Some(id),
            club_role: Some(club_role.to_string()),
        },
        athlete,
        Some((
            actor.id,
            json!({"role": "coach", "club_id": id, "club_role": club_role}),
        )),
    )
    .await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "temporary_password": password,
        "club_id": id,
        "club_role": club_role,
    })))
}

#[derive(Deserialize)]
struct NewClubAthlete {
    login: String,
    display_name: String,
    sex: String,
    coach_id: Uuid,
    group_id: Option<Uuid>,
    weight_category: Option<String>,
    password: Option<String>,
}

/// Zawodnik zakładany przez admina klubu pod wskazanego trenera klubu.
async fn create_club_athlete(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<NewClubAthlete>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    require_club_coach(&state, id, body.coach_id).await?;
    let password = body.password.unwrap_or_else(auth::generate_password);
    let user = accounts::create_account(
        &state,
        NewAccount {
            login: body.login,
            display_name: body.display_name,
            password: password.clone(),
            role: "athlete".into(),
            sex: Some(body.sex),
            must_change_password: true,
            has_athlete_profile: true,
            club_id: Some(id),
            club_role: Some("athlete".into()),
        },
        Some(AthleteSetup {
            coach_id: Some(body.coach_id),
            group_id: body.group_id,
            weight_category: body.weight_category,
            plan_visibility: None,
            birth_date: None,
            training_days: None,
            club_id: Some(id),
        }),
        Some((
            actor.id,
            json!({"role": "athlete", "club_id": id, "coach_id": body.coach_id}),
        )),
    )
    .await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "temporary_password": password,
        "club_id": id,
    })))
}

async fn require_club_coach(
    state: &AppState,
    club_id: Uuid,
    coach_id: Uuid,
) -> Result<(), AppError> {
    let found: Option<Uuid> = dbq!(
        scalar_opt,
        pool & state.pool,
        r#"select cm.user_id from club_members cm
           join users u on u.id = cm.user_id
           where cm.club_id = $1 and cm.user_id = $2
             and cm.club_role in ('club_admin', 'coach')
             and u.archived_at is null and u.blocked = false"#,
        club_id,
        coach_id
    )?;
    if found.is_some() {
        Ok(())
    } else {
        Err(AppError::validation(
            "Wybrany trener nie należy do tego klubu".into(),
        ))
    }
}

#[derive(Deserialize)]
struct AddMember {
    /// Istniejące konto: po id albo po loginie (zaproszenie do klubu).
    user_id: Option<Uuid>,
    login: Option<String>,
    club_role: String,
}

async fn add_member(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path(id): Path<Uuid>,
    ValidatedJson(body): ValidatedJson<AddMember>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    if !matches!(body.club_role.as_str(), "club_admin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola klubowa".into()));
    }
    let user = match (body.user_id, body.login.as_deref()) {
        (Some(user_id), _) => auth::load_user_by_id(&state, user_id)
            .await
            .map_err(|_| AppError::validation("Nie ma takiego konta".into()))?,
        (None, Some(login)) => auth::load_user_by_login(&state, &login.trim().to_lowercase())
            .await?
            .ok_or_else(|| AppError::validation("Nie ma konta o takim loginie".into()))?,
        (None, None) => {
            return Err(AppError::validation(
                "Podaj login albo id istniejącego konta".into(),
            ));
        }
    };
    check_role_compatible(&user.role, user.has_athlete_profile, &body.club_role)?;
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        r#"insert into club_members (club_id, user_id, club_role) values ($1, $2, $3)
           on conflict (club_id, user_id) do update set club_role = excluded.club_role"#,
        id,
        user.id,
        body.club_role
    )?;
    if body.club_role == "athlete" {
        dbq!(
            execute,
            tx tx,
            "update athletes set club_id = $2, updated_at = now() where user_id = $1",
            user.id,
            id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "add_member",
        "club",
        Some(id),
        json!({"club_id": id, "user_id": user.id, "club_role": body.club_role}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({
        "user": UserDto::from(&user),
        "club_id": id,
        "club_role": body.club_role,
    })))
}

fn check_role_compatible(
    user_role: &str,
    has_athlete_profile: bool,
    club_role: &str,
) -> Result<(), AppError> {
    match club_role {
        "club_admin" | "coach" if !matches!(user_role, "coach" | "superadmin") => Err(
            AppError::validation("Trenerem klubu może być tylko konto trenera".into()),
        ),
        "athlete" if !has_athlete_profile => Err(AppError::validation(
            "Zawodnikiem klubu może być tylko konto z profilem zawodnika".into(),
        )),
        _ => Ok(()),
    }
}

#[derive(Deserialize)]
struct PatchMember {
    club_role: String,
}

async fn patch_member(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, user_id)): Path<(Uuid, Uuid)>,
    ValidatedJson(body): ValidatedJson<PatchMember>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    if !matches!(body.club_role.as_str(), "club_admin" | "coach" | "athlete") {
        return Err(AppError::validation("Nieznana rola klubowa".into()));
    }
    let user = auth::load_user_by_id(&state, user_id)
        .await
        .map_err(|_| AppError::NotFound)?;
    check_role_compatible(&user.role, user.has_athlete_profile, &body.club_role)?;
    let current: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select club_role from club_members where club_id = $1 and user_id = $2",
        id,
        user_id
    )?;
    let Some(current) = current else {
        return Err(AppError::NotFound);
    };
    if current == "club_admin" && body.club_role != "club_admin" {
        require_not_last_admin(&state, id).await?;
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "update club_members set club_role = $3 where club_id = $1 and user_id = $2",
        id,
        user_id,
        body.club_role
    )?;
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "update_member",
        "club",
        Some(id),
        json!({"club_id": id, "user_id": user_id, "from": current, "club_role": body.club_role}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({ "ok": true, "club_role": body.club_role })))
}

async fn require_not_last_admin(state: &AppState, club_id: Uuid) -> Result<(), AppError> {
    let admins: i64 = dbq!(
        scalar_one,
        pool & state.pool,
        "select count(*) from club_members where club_id = $1 and club_role = 'club_admin'",
        club_id
    )?;
    if admins <= 1 {
        return Err(AppError::validation(
            "Klub musi mieć co najmniej jednego admina klubu".into(),
        ));
    }
    Ok(())
}

async fn remove_member(
    State(state): State<AppState>,
    Ready(actor): Ready,
    Path((id, user_id)): Path<(Uuid, Uuid)>,
) -> Result<Json<Value>, AppError> {
    load_club(&state, id).await?;
    require_club_admin(&actor, id)?;
    let current: Option<String> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select club_role from club_members where club_id = $1 and user_id = $2",
        id,
        user_id
    )?;
    let Some(current) = current else {
        return Err(AppError::NotFound);
    };
    if current == "club_admin" {
        require_not_last_admin(&state, id).await?;
    }
    if matches!(current.as_str(), "club_admin" | "coach") {
        // Trenera z zawodnikami w klubie najpierw trzeba odciążyć —
        // inaczej zawodnicy zostaliby bez trenera w klubie.
        let athletes: i64 = dbq!(
            scalar_one,
            pool & state.pool,
            r#"select count(*) from athletes
               where coach_id = $2 and club_id = $1 and user_id <> $2"#,
            id,
            user_id
        )?;
        if athletes > 0 {
            return Err(AppError::validation(format!(
                "Trener ma {athletes} zawodników w tym klubie — najpierw przenieś ich do innego trenera"
            )));
        }
    }
    let mut tx = state.pool.begin().await?;
    dbq!(
        execute,
        tx tx,
        "delete from club_members where club_id = $1 and user_id = $2",
        id,
        user_id
    )?;
    if current == "athlete" {
        dbq!(
            execute,
            tx tx,
            "update athletes set club_id = null, updated_at = now() where user_id = $1 and club_id = $2",
            user_id,
            id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor.id,
        "remove_member",
        "club",
        Some(id),
        json!({"club_id": id, "user_id": user_id, "club_role": current}),
    )
    .await?;
    tx.commit().await?;
    Ok(Json(json!({ "ok": true })))
}
