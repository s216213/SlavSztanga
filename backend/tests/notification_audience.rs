//! Rozdzielenie powiadomień na role (migracja 019): konto
//! zawodnik+trener (self-coach) ma osobną skrzynkę zawodnika
//! i trenera. Prośba o plan do samego siebie ląduje u trenera,
//! przypisany sobie plan u zawodnika; lista filtruje po audience
//! (i aliasach role/app), unread liczy się per rola, a mark-all
//! i delete-read da się ograniczyć do jednej skrzynki.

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
async fn login_fresh(app: &axum::Router, login: &str, password: &str) -> (String, String) {
    let (status, session) = call(
        app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": password})),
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

async fn notifications(app: &axum::Router, token: &str, query: &str) -> Value {
    let (status, body) = call(
        app,
        "GET",
        &format!("/api/v1/notifications{query}"),
        Some(token),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    body
}

fn rows(body: &Value) -> &Vec<Value> {
    body["notifications"].as_array().expect("notifications")
}

#[tokio::test]
async fn self_coach_notifications_split_by_audience() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-audience-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("audience.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");

    // Konto trener+zawodnik bez wskazanego trenera = self-coach.
    let (admin, _admin_id) = login_fresh(&app, "admin", "Admin12345x").await;
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/admin/users",
        Some(&admin),
        Some(json!({
            "login": "test-selfcoach",
            "display_name": "TEST Self Coach",
            "password": "Test12345x",
            "role": "coach",
            "sex": "male",
            "has_athlete_profile": true
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let (me, my_id) = login_fresh(&app, "test-selfcoach", "Test12345x").await;

    // Prośba o plan do samego siebie: skrzynka trenera.
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&me),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["self_coach"], true, "{body}");
    assert_ne!(
        body["notification_id"], "00000000-0000-0000-0000-000000000000",
        "{body}"
    );

    let athlete = notifications(&app, &me, "?audience=athlete").await;
    assert!(rows(&athlete).is_empty(), "{athlete}");
    assert_eq!(
        athlete["unread"],
        json!({"athlete": 0, "coach": 1, "total": 1}),
        "{athlete}"
    );
    let coach = notifications(&app, &me, "?audience=coach").await;
    assert_eq!(rows(&coach).len(), 1, "{coach}");
    assert_eq!(rows(&coach)[0]["kind"], "plan_request", "{coach}");
    assert_eq!(rows(&coach)[0]["audience"], "coach", "{coach}");
    // Aliasy role/app wskazują tę samą skrzynkę.
    assert_eq!(
        rows(&notifications(&app, &me, "?app=trainer").await).len(),
        1
    );
    assert!(rows(&notifications(&app, &me, "?role=athlete").await).is_empty());

    // Plan przypisany samemu sobie: skrzynka zawodnika.
    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&me),
        Some(json!({"name": "TEST Dzień", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().expect("plan id").to_string();
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{plan_id}/assign"),
        Some(&me),
        Some(json!({"date": "2027-01-04", "athlete_ids": [my_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");
    assert_eq!(assigned["assigned"], 1, "{assigned}");

    let all = notifications(&app, &me, "").await;
    assert_eq!(rows(&all).len(), 2, "{all}");
    assert_eq!(
        all["unread"],
        json!({"athlete": 1, "coach": 1, "total": 2}),
        "{all}"
    );
    let athlete = notifications(&app, &me, "?audience=athlete").await;
    assert_eq!(rows(&athlete).len(), 1, "{athlete}");
    assert_eq!(rows(&athlete)[0]["kind"], "plan", "{athlete}");
    assert_eq!(rows(&athlete)[0]["audience"], "athlete", "{athlete}");

    // Zła wartość filtra to błąd walidacji, nie pusta lista.
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/notifications?audience=admin",
        Some(&me),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{body}");
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/notifications/read",
        Some(&me),
        Some(json!({"audience": "admin"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{body}");

    // Mark-all tylko skrzynki zawodnika; trener dalej ma unread.
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/notifications/read",
        Some(&me),
        Some(json!({"audience": "athlete"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    let all = notifications(&app, &me, "").await;
    assert_eq!(
        all["unread"],
        json!({"athlete": 0, "coach": 1, "total": 1}),
        "{all}"
    );

    // Delete-read per rola: query trenera nic nie kasuje (nieprzeczytane),
    // body zawodnika kasuje przeczytany plan, trener zostaje.
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/notifications/delete-read?audience=coach",
        Some(&me),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["deleted"], 0, "{body}");
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/notifications/delete-read",
        Some(&me),
        Some(json!({"audience": "athlete"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["deleted"], 1, "{body}");
    assert!(rows(&notifications(&app, &me, "?audience=athlete").await).is_empty());
    assert_eq!(
        rows(&notifications(&app, &me, "?audience=coach").await).len(),
        1
    );

    // Bez parametru jak dawniej: mark-all i delete-read wszystkiego
    // (delete-read także bez body).
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/notifications/read",
        Some(&me),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    let all = notifications(&app, &me, "").await;
    assert_eq!(
        all["unread"],
        json!({"athlete": 0, "coach": 0, "total": 0}),
        "{all}"
    );
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/notifications/delete-read",
        Some(&me),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["deleted"], 1, "{body}");
    assert!(rows(&notifications(&app, &me, "").await).is_empty());
}
