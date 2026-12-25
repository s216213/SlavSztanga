//! Ukryte konto (migracja 023): przełącza tylko superadmin, konto
//! działa dla właściciela, ale znika innym z listy/rankingu/
//! dashboardu/search, a jego powiadomienia do innych nie dochodzą.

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

async fn login(app: &axum::Router, login: &str, password: &str) -> String {
    let (status, session) = call(
        app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": password})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    let token = session["access_token"]
        .as_str()
        .expect("access")
        .to_string();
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
        return changed["access_token"]
            .as_str()
            .expect("access")
            .to_string();
    }
    token
}

#[tokio::test]
async fn hidden_account_invisible_to_others_but_works() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-hidden-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("hidden.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;
    let coach = login(&app, "test-trener", "Test12345x").await;

    let (status, users) = call(
        &app,
        "GET",
        "/api/v1/admin/users?q=test-trener",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{users}");
    let coach_id = users["users"][0]["id"]
        .as_str()
        .expect("id trenera")
        .to_string();

    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({
            "login": "test-ukryty",
            "display_name": "TEST Ukryty",
            "sex": "male",
            "weight_category": "81",
            "coach_id": coach_id,
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let athlete_id = created["user"]["id"].as_str().expect("id").to_string();
    let temp_password = created["temporary_password"]
        .as_str()
        .expect("hasło tymczasowe")
        .to_string();

    // Przed ukryciem trener widzi zawodnika na liście.
    let (status, list) = call(&app, "GET", "/api/v1/athletes", Some(&coach), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert!(
        list.as_array()
            .unwrap()
            .iter()
            .any(|row| row["user_id"] == athlete_id.as_str()),
        "{list}"
    );

    // Przełącznik tylko dla superadmina.
    let (status, forbidden) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{athlete_id}"),
        Some(&coach),
        Some(json!({"hidden": true})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{forbidden}");
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{athlete_id}"),
        Some(&admin),
        Some(json!({"hidden": true})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["user"]["hidden"], true, "{patched}");

    // Panel admina widzi konto z flagą.
    let (status, users) = call(
        &app,
        "GET",
        "/api/v1/admin/users?q=test-ukryty",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{users}");
    assert_eq!(users["users"][0]["hidden"], true, "{users}");

    // Trener i superadmin nie widzą ukrytego na liście/rankingu/
    // dashboardzie/search.
    for token in [&coach, &admin] {
        let (status, list) = call(&app, "GET", "/api/v1/athletes", Some(token), None).await;
        assert_eq!(status, StatusCode::OK, "{list}");
        assert!(
            !list
                .as_array()
                .unwrap()
                .iter()
                .any(|row| row["user_id"] == athlete_id.as_str()),
            "{list}"
        );
        let (status, ranking) = call(&app, "GET", "/api/v1/ranking", Some(token), None).await;
        assert_eq!(status, StatusCode::OK, "{ranking}");
        assert!(
            !ranking["rows"]
                .as_array()
                .unwrap()
                .iter()
                .any(|row| row["athlete_id"] == athlete_id.as_str()),
            "{ranking}"
        );
        let (status, dashboard) = call(&app, "GET", "/api/v1/dashboard", Some(token), None).await;
        assert_eq!(status, StatusCode::OK, "{dashboard}");
        assert!(
            !dashboard["athletes"]
                .as_array()
                .unwrap()
                .iter()
                .any(|row| row["athlete_id"] == athlete_id.as_str()),
            "{dashboard}"
        );
        let (status, search) =
            call(&app, "GET", "/api/v1/search?q=Ukryty", Some(token), None).await;
        assert_eq!(status, StatusCode::OK, "{search}");
        assert!(
            !search["athletes"]
                .as_array()
                .unwrap()
                .iter()
                .any(|row| row["id"] == athlete_id.as_str()),
            "{search}"
        );
    }

    // Samo konto działa: logowanie i własny widok.
    let athlete = login(&app, "test-ukryty", &temp_password).await;
    let (status, me) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{me}");
    assert_eq!(me["display_name"], "TEST Ukryty", "{me}");

    // Powiadomienie OD ukrytego do trenera nie dochodzi.
    let (status, sent) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&athlete),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{sent}");
    let (status, coach_notes) = call(
        &app,
        "GET",
        "/api/v1/notifications?audience=coach",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{coach_notes}");
    assert!(
        !coach_notes["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["kind"] == "plan_request"
                && row["body"]
                    .as_str()
                    .is_some_and(|body| body.contains("TEST Ukryty"))),
        "{coach_notes}"
    );

    // Powiadomienie DO ukrytego działa.
    let (status, reminder) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&coach),
        Some(json!({"athlete_id": athlete_id, "body": "Pamiętaj o dzienniku"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reminder}");
    let (status, athlete_notes) = call(
        &app,
        "GET",
        "/api/v1/notifications?audience=athlete",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete_notes}");
    assert!(
        athlete_notes["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["kind"] == "reminder"),
        "{athlete_notes}"
    );

    // Odhaczenie przywraca widoczność.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{athlete_id}"),
        Some(&admin),
        Some(json!({"hidden": false})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["user"]["hidden"], false, "{patched}");
    let (status, list) = call(&app, "GET", "/api/v1/athletes", Some(&coach), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert!(
        list.as_array()
            .unwrap()
            .iter()
            .any(|row| row["user_id"] == athlete_id.as_str()),
        "{list}"
    );
}
