//! Panel klubu (1.3.0): uprawnienia trenerów i admina klubu na świeżej
//! bazie SQLite. Trener A nie widzi zawodników/grup trenera B, nie
//! przypisze im planu ani nie wyśle powiadomienia; admin klubu widzi
//! cały klub; superadmin wszystko; zawodnik nie widzi panelu klubu.

use axum::body::Body;
use axum::http::{Request, StatusCode};
use http_body_util::BodyExt;
use serde_json::{Value, json};
use tower::ServiceExt;

async fn call(
    app: &axum::Router,
    method: &str,
    uri: &str,
    token: Option<&str>,
    body: Option<Value>,
) -> (StatusCode, Value) {
    let mut builder = Request::builder().method(method).uri(uri);
    if let Some(token) = token {
        builder = builder.header("authorization", format!("Bearer {token}"));
    }
    let request = match body {
        Some(value) => builder
            .header("content-type", "application/json")
            .body(Body::from(serde_json::to_vec(&value).expect("json")))
            .expect("żądanie"),
        None => builder.body(Body::empty()).expect("żądanie"),
    };
    let response = app.clone().oneshot(request).await.expect("odpowiedź");
    let status = response.status();
    let bytes = response
        .into_body()
        .collect()
        .await
        .expect("ciało")
        .to_bytes();
    let parsed = if bytes.is_empty() {
        Value::Null
    } else {
        serde_json::from_slice(&bytes)
            .unwrap_or(Value::String(String::from_utf8_lossy(&bytes).into()))
    };
    (status, parsed)
}

fn token_of(body: &Value) -> String {
    body["access_token"].as_str().expect("access").to_string()
}

/// Logowanie kontem z hasłem tymczasowym + wymuszona zmiana hasła.
async fn login_fresh(app: &axum::Router, login: &str, temp_password: &str) -> (String, String) {
    let (status, session) = call(
        app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": temp_password})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    let user_id = session["user"]["id"].as_str().unwrap().to_string();
    let token = token_of(&session);
    if session["must_change_password"] == true {
        let (status, changed) = call(
            app,
            "POST",
            "/api/v1/auth/change-password",
            Some(&token),
            Some(json!({"new_password": "NoweHaslo123x"})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{changed}");
        return (token_of(&changed), user_id);
    }
    (token, user_id)
}

fn ids(rows: &Value, key: &str) -> Vec<String> {
    rows.as_array()
        .map(|list| {
            list.iter()
                .filter_map(|row| row[key].as_str().map(str::to_string))
                .collect()
        })
        .unwrap_or_default()
}

#[tokio::test]
async fn club_panel_permissions_coach_admin_superadmin() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-club-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("club.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");

    // Superadmin: klub CKS Slavia istnieje po migracji/seedzie, jest jego adminem.
    let (admin, _admin_id) = login_fresh(&app, "admin", "Admin12345x").await;
    let (status, clubs) = call(&app, "GET", "/api/v1/clubs", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{clubs}");
    let club = &clubs["clubs"][0];
    assert_eq!(club["name"], "CKS Slavia Ruda Śląska", "{clubs}");
    assert_eq!(club["my_role"], "club_admin", "{clubs}");
    let club_id = club["id"].as_str().unwrap().to_string();

    // Admin klubu tworzy konta trenerów A i B (hasła tymczasowe).
    let mut coach_tokens = Vec::new();
    let mut coach_ids = Vec::new();
    for (login, name) in [("trener-a", "Trener A"), ("trener-b", "Trener B")] {
        let (status, created) = call(
            &app,
            "POST",
            &format!("/api/v1/clubs/{club_id}/coaches"),
            Some(&admin),
            Some(json!({"login": login, "display_name": name, "sex": "male"})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{created}");
        let temp = created["temporary_password"].as_str().unwrap().to_string();
        let (token, id) = login_fresh(&app, login, &temp).await;
        coach_tokens.push(token);
        coach_ids.push(id);
    }
    let (coach_a, coach_b) = (coach_tokens[0].clone(), coach_tokens[1].clone());
    let (coach_a_id, coach_b_id) = (coach_ids[0].clone(), coach_ids[1].clone());

    // Każdy trener zakłada swojego zawodnika i swoją grupę.
    let mut athlete_ids = Vec::new();
    let mut athlete_temps = Vec::new();
    let mut group_ids = Vec::new();
    for (token, login, name, group) in [
        (&coach_a, "zaw-a", "Zawodnik A", "Grupa A"),
        (&coach_b, "zaw-b", "Zawodnik B", "Grupa B"),
    ] {
        let (status, created) = call(
            &app,
            "POST",
            "/api/v1/athletes",
            Some(token),
            Some(json!({"login": login, "display_name": name, "sex": "male"})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{created}");
        athlete_ids.push(created["user"]["id"].as_str().unwrap().to_string());
        athlete_temps.push(created["temporary_password"].as_str().unwrap().to_string());
        let (status, created_group) = call(
            &app,
            "POST",
            "/api/v1/groups",
            Some(token),
            Some(json!({"name": group})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{created_group}");
        group_ids.push(created_group["id"].as_str().unwrap().to_string());
    }
    let (athlete_a, athlete_b) = (athlete_ids[0].clone(), athlete_ids[1].clone());
    let (group_a, group_b) = (group_ids[0].clone(), group_ids[1].clone());

    // Trener A widzi tylko swoich zawodników i swoje grupy.
    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&coach_a), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let seen = ids(&athletes, "user_id");
    assert!(seen.contains(&athlete_a), "{athletes}");
    assert!(
        !seen.contains(&athlete_b),
        "trener A widzi zawodnika B: {athletes}"
    );
    let (status, groups) = call(&app, "GET", "/api/v1/groups", Some(&coach_a), None).await;
    assert_eq!(status, StatusCode::OK, "{groups}");
    let seen_groups = ids(&groups, "id");
    assert!(seen_groups.contains(&group_a), "{groups}");
    assert!(
        !seen_groups.contains(&group_b),
        "trener A widzi grupę B: {groups}"
    );

    // Bezpośredni dostęp do zawodnika B: 404 (nie zdradzamy istnienia).
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_b}"),
        Some(&coach_a),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND);

    // Trener A nie przypisze planu zawodnikowi B.
    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&coach_a),
        Some(json!({"name": "Plan A", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().unwrap().to_string();
    let today = slavsztanga::rules::warsaw_now()
        .date_naive()
        .format("%Y-%m-%d")
        .to_string();
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{plan_id}/assign"),
        Some(&coach_a),
        Some(json!({"date": today, "athlete_ids": [athlete_b]})),
    )
    .await;
    assert_ne!(status, StatusCode::OK, "przypisanie cudzemu: {assigned}");
    // Swojemu — tak.
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{plan_id}/assign"),
        Some(&coach_a),
        Some(json!({"date": today, "athlete_ids": [athlete_a]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");

    // Trener A nie wyśle powiadomienia zawodnikowi B ani grupie B.
    let (status, reminder) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&coach_a),
        Some(json!({"athlete_id": athlete_b, "body": "Hej"})),
    )
    .await;
    assert_ne!(status, StatusCode::OK, "powiadomienie cudzemu: {reminder}");
    let (status, reminder) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&coach_a),
        Some(json!({"group_id": group_b, "body": "Hej"})),
    )
    .await;
    assert_ne!(
        status,
        StatusCode::OK,
        "powiadomienie cudzej grupie: {reminder}"
    );
    // Ogłoszenie trenera A trafia tylko do jego zawodników.
    let (status, announcement) = call(
        &app,
        "POST",
        "/api/v1/messages/announcement",
        Some(&coach_a),
        Some(json!({"title": "Ogłoszenie A", "body": "Tylko grupa A"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{announcement}");
    assert_eq!(announcement["recipients"], 1, "{announcement}");

    // Trener A nie dopisze zawodnika B do swojej grupy.
    let (status, members) = call(
        &app,
        "PUT",
        &format!("/api/v1/groups/{group_a}/members"),
        Some(&coach_a),
        Some(json!({"athlete_ids": [athlete_a, athlete_b]})),
    )
    .await;
    assert_ne!(status, StatusCode::OK, "cudzy zawodnik w grupie: {members}");

    // Panel klubu dla trenera A: trenerzy widoczni, zawodnicy/grupy tylko
    // własne, bez prawa zarządzania klubem.
    let (status, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/clubs/{club_id}"),
        Some(&coach_a),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{detail}");
    assert_eq!(detail["can_manage"], false, "{detail}");
    let detail_athletes = ids(&detail["athletes"], "user_id");
    assert!(detail_athletes.contains(&athlete_a), "{detail}");
    assert!(!detail_athletes.contains(&athlete_b), "{detail}");
    let detail_coaches = ids(&detail["coaches"], "user_id");
    assert!(detail_coaches.contains(&coach_a_id), "{detail}");
    assert!(detail_coaches.contains(&coach_b_id), "{detail}");
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/clubs/{club_id}/coaches"),
        Some(&coach_a),
        Some(json!({"login": "trener-x", "display_name": "Trener X"})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);
    let (status, _) = call(
        &app,
        "PATCH",
        &format!("/api/v1/clubs/{club_id}"),
        Some(&coach_a),
        Some(json!({"city": "Inne Miasto"})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);

    // Zawodnik nie widzi panelu klubu.
    let (athlete_b_token, _) = login_fresh(&app, "zaw-b", &athlete_temps[1]).await;
    let (status, clubs) = call(&app, "GET", "/api/v1/clubs", Some(&athlete_b_token), None).await;
    assert_eq!(status, StatusCode::OK, "{clubs}");
    assert_eq!(clubs["clubs"].as_array().unwrap().len(), 0, "{clubs}");
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/clubs/{club_id}"),
        Some(&athlete_b_token),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);

    // Admin klubu (nie superadmin): widzi cały klub i zarządza nim.
    let (status, created) = call(
        &app,
        "POST",
        &format!("/api/v1/clubs/{club_id}/coaches"),
        Some(&admin),
        Some(json!({
            "login": "admin-klubu", "display_name": "Admin Klubu",
            "sex": "female", "club_role": "club_admin"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let temp = created["temporary_password"].as_str().unwrap().to_string();
    let (club_admin, _club_admin_id) = login_fresh(&app, "admin-klubu", &temp).await;

    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&club_admin), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let seen = ids(&athletes, "user_id");
    assert!(
        seen.contains(&athlete_a) && seen.contains(&athlete_b),
        "{athletes}"
    );
    let (status, groups) = call(&app, "GET", "/api/v1/groups", Some(&club_admin), None).await;
    assert_eq!(status, StatusCode::OK, "{groups}");
    let seen_groups = ids(&groups, "id");
    assert!(
        seen_groups.contains(&group_a) && seen_groups.contains(&group_b),
        "{groups}"
    );
    let (status, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/clubs/{club_id}"),
        Some(&club_admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{detail}");
    assert_eq!(detail["can_manage"], true, "{detail}");

    // Admin klubu przypisuje plan i wysyła powiadomienie zawodnikowi B,
    // tworzy kolejnego trenera i przenosi zawodnika B do trenera A.
    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&club_admin),
        Some(json!({"name": "Plan admina klubu", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let admin_plan = plan["id"].as_str().unwrap().to_string();
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{admin_plan}/assign"),
        Some(&club_admin),
        Some(json!({"date": today, "athlete_ids": [athlete_b]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");
    let (status, reminder) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&club_admin),
        Some(json!({"athlete_id": athlete_b, "body": "Od admina klubu"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reminder}");
    let (status, created) = call(
        &app,
        "POST",
        &format!("/api/v1/clubs/{club_id}/coaches"),
        Some(&club_admin),
        Some(json!({"login": "trener-c", "display_name": "Trener C"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/athletes/{athlete_b}"),
        Some(&club_admin),
        Some(json!({"coach_id": coach_a_id})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["coach_id"], coach_a_id, "{patched}");
    // Z powrotem do B, żeby dalsze asercje zakresu miały sens.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/athletes/{athlete_b}"),
        Some(&club_admin),
        Some(json!({"coach_id": coach_b_id})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");

    // Trenera z zawodnikami nie da się usunąć z klubu.
    let (status, removed) = call(
        &app,
        "DELETE",
        &format!("/api/v1/clubs/{club_id}/members/{coach_b_id}"),
        Some(&club_admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{removed}");

    // Drugi klub + przełączanie kontekstu: trener A dopisany do klubu 2
    // widzi oba kluby w /me i na liście.
    let (status, created_club) = call(
        &app,
        "POST",
        "/api/v1/clubs",
        Some(&admin),
        Some(json!({"name": "KS Testowy", "city": "Katowice"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created_club}");
    let club2_id = created_club["club"]["id"].as_str().unwrap().to_string();
    let (status, added) = call(
        &app,
        "POST",
        &format!("/api/v1/clubs/{club2_id}/members"),
        Some(&admin),
        Some(json!({"login": "trener-a", "club_role": "coach"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{added}");
    let (status, me) = call(&app, "GET", "/api/v1/me", Some(&coach_a), None).await;
    assert_eq!(status, StatusCode::OK, "{me}");
    assert_eq!(me["clubs"].as_array().unwrap().len(), 2, "{me}");
    let (status, detail2) = call(
        &app,
        "GET",
        &format!("/api/v1/clubs/{club2_id}"),
        Some(&coach_a),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{detail2}");
    assert_eq!(
        detail2["athletes"].as_array().unwrap().len(),
        0,
        "{detail2}"
    );

    // Ostatniego admina klubu nie da się usunąć ani zdegradować.
    let (status, me_admin) = call(&app, "GET", "/api/v1/me", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{me_admin}");
    let admin_id = me_admin["user"]["id"].as_str().unwrap().to_string();
    let (status, removed) = call(
        &app,
        "DELETE",
        &format!("/api/v1/clubs/{club2_id}/members/{admin_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{removed}");

    // Audyt: działania klubowe są zapisane (superadmin widzi audyt).
    let (status, audit) = call(&app, "GET", "/api/v1/admin/audit", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{audit}");
    let audit_text = audit.to_string();
    assert!(audit_text.contains("club"), "{audit}");

    // Trener B nadal widzi tylko swojego zawodnika (bez regresji zakresu).
    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&coach_b), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let seen = ids(&athletes, "user_id");
    assert!(
        seen.contains(&athlete_b) && !seen.contains(&athlete_a),
        "{athletes}"
    );
}
