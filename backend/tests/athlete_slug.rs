//! Slugi zawodników (migracja 021): generowanie z polskich znaków,
//! kolizja z sufiksem -2, rozwiązywanie slug i UUID w endpointach,
//! slug w liście/dashboardzie/search/rankingu, stabilność po zmianie
//! nazwy.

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

async fn login_admin(app: &axum::Router) -> String {
    let (status, session) = call(
        app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "admin", "password": "Admin12345x"})),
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
async fn athlete_slug_collision_and_resolution() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-slug-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("slug.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login_admin(&app).await;

    // Dwóch zawodników o tym samym imieniu z polskimi znakami.
    let mut ids = Vec::new();
    for login in ["test-slug-a", "test-slug-b"] {
        let (status, created) = call(
            &app,
            "POST",
            "/api/v1/athletes",
            Some(&admin),
            Some(json!({
                "login": login,
                "display_name": "Łukasz Żółwik",
                "sex": "male",
                "weight_category": "85",
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{created}");
        ids.push(
            created["user"]["id"]
                .as_str()
                .expect("id zawodnika")
                .to_string(),
        );
    }

    // Lista: slug + kolizja -2.
    let (status, list) = call(&app, "GET", "/api/v1/athletes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    let slugs: Vec<&str> = list
        .as_array()
        .expect("lista")
        .iter()
        .filter(|row| ids.iter().any(|id| row["user_id"] == id.as_str()))
        .map(|row| row["slug"].as_str().expect("slug na liście"))
        .collect();
    assert_eq!(slugs, vec!["lukasz-zolwik", "lukasz-zolwik-2"], "{list}");

    // Szczegół po slugu i po UUID daje tego samego zawodnika.
    for key in ["lukasz-zolwik-2", ids[1].as_str()] {
        let (status, detail) = call(
            &app,
            "GET",
            &format!("/api/v1/athletes/{key}"),
            Some(&admin),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{key}: {detail}");
        assert_eq!(detail["user_id"], ids[1].as_str(), "{detail}");
        assert_eq!(detail["slug"], "lukasz-zolwik-2", "{detail}");
    }
    let (status, missing) = call(
        &app,
        "GET",
        "/api/v1/athletes/nie-ma-takiego",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{missing}");

    // Podtrasy po slugu: form, plan-preview, achievements, raport.
    for uri in [
        "/api/v1/athletes/lukasz-zolwik/form",
        "/api/v1/athletes/lukasz-zolwik/plan-preview",
        "/api/v1/athletes/lukasz-zolwik/achievements",
        "/api/v1/athletes/lukasz-zolwik/monthly-report/summary",
    ] {
        let (status, body) = call(&app, "GET", uri, Some(&admin), None).await;
        assert_eq!(status, StatusCode::OK, "{uri}: {body}");
    }
    let (status, form) = call(
        &app,
        "GET",
        "/api/v1/athletes/lukasz-zolwik/form",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{form}");
    assert_eq!(form["slug"], "lukasz-zolwik", "{form}");

    // Zmiana nazwy nie zmienia sluga.
    let (status, patched) = call(
        &app,
        "PATCH",
        "/api/v1/athletes/lukasz-zolwik",
        Some(&admin),
        Some(json!({"display_name": "Łukasz Nowak"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["slug"], "lukasz-zolwik", "{patched}");
    assert_eq!(patched["display_name"], "Łukasz Nowak", "{patched}");

    // Dashboard, search i ranking niosą slug.
    let (status, dashboard) = call(&app, "GET", "/api/v1/dashboard", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{dashboard}");
    assert!(
        dashboard["athletes"]
            .as_array()
            .expect("athletes")
            .iter()
            .any(|row| row["slug"] == "lukasz-zolwik-2"),
        "{dashboard}"
    );
    let (status, search) = call(
        &app,
        "GET",
        "/api/v1/search?q=%C5%BB%C3%B3%C5%82wik",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{search}");
    assert!(
        search["athletes"]
            .as_array()
            .expect("athletes")
            .iter()
            .any(|row| row["slug"] == "lukasz-zolwik-2"),
        "{search}"
    );
    let (status, ranking) = call(&app, "GET", "/api/v1/ranking", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{ranking}");
    assert!(
        ranking["rows"]
            .as_array()
            .expect("rows")
            .iter()
            .any(|row| row["slug"] == "lukasz-zolwik"),
        "{ranking}"
    );

    // Reset hasła po slugu.
    let (status, reset) = call(
        &app,
        "POST",
        "/api/v1/athletes/lukasz-zolwik-2/reset-password",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reset}");
    assert!(reset["temporary_password"].is_string(), "{reset}");
}
