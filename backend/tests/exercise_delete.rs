//! Słownik ćwiczeń: trwałe usuwanie tylko nieużywanego ćwiczenia,
//! używane (plan / baza procentu) daje 409 z sugestią archiwizacji,
//! a nazwa ma być unikalna wśród aktywnych.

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

async fn create_exercise(app: &axum::Router, admin: &str, name: &str, tag_ids: Value) -> String {
    let (status, created) = call(
        app,
        "POST",
        "/api/v1/exercises",
        Some(admin),
        Some(json!({
            "name": name,
            "category": "akcesoria",
            "tag_ids": tag_ids,
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    created["id"].as_str().expect("id ćwiczenia").to_string()
}

#[tokio::test]
async fn delete_unused_exercise_ok_used_conflict() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-catalog-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("catalog.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login_admin(&app).await;

    // Tag + nieużywane ćwiczenie: DELETE usuwa ćwiczenie i powiązania.
    let (status, tag) = call(
        &app,
        "POST",
        "/api/v1/tags",
        Some(&admin),
        Some(json!({"name": "TEST tag usuwania"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{tag}");
    let tag_id = tag["id"].as_str().expect("id tagu").to_string();
    let unused = create_exercise(
        &app,
        &admin,
        "TEST ćwiczenie do usunięcia",
        json!([tag_id, tag_id]),
    )
    .await;

    // Duplikat nazwy wśród aktywnych (też inna wielkość liter) = 409 po polsku.
    let (status, duplicate) = call(
        &app,
        "POST",
        "/api/v1/exercises",
        Some(&admin),
        Some(json!({
            "name": "test ćwiczenie do usunięcia",
            "category": "akcesoria",
            "tag_ids": [],
        })),
    )
    .await;
    assert_eq!(status, StatusCode::CONFLICT, "{duplicate}");
    assert!(
        duplicate["error"]
            .as_str()
            .is_some_and(|msg| msg.contains("już istnieje w słowniku")),
        "{duplicate}"
    );

    // Nieistniejący tag i zła kategoria = walidacja po polsku.
    let (status, bad_tag) = call(
        &app,
        "POST",
        "/api/v1/exercises",
        Some(&admin),
        Some(json!({
            "name": "TEST zły tag",
            "category": "akcesoria",
            "tag_ids": [uuid::Uuid::new_v4().to_string()],
        })),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{bad_tag}");
    let (status, bad_category) = call(
        &app,
        "POST",
        "/api/v1/exercises",
        Some(&admin),
        Some(json!({
            "name": "TEST zła kategoria",
            "category": "nieznana",
            "tag_ids": [],
        })),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{bad_category}");

    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/exercises/{unused}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    assert_eq!(deleted["ok"], true, "{deleted}");
    let (status, gone) = call(
        &app,
        "GET",
        &format!("/api/v1/exercises/{unused}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{gone}");

    // Ćwiczenie w planie + drugie jako baza procentu: DELETE = 409.
    let in_plan = create_exercise(&app, &admin, "TEST ćwiczenie w planie", json!([])).await;
    let (status, percent_base) = call(
        &app,
        "POST",
        "/api/v1/exercises",
        Some(&admin),
        Some(json!({
            "name": "TEST baza procentu",
            "category": "rwanie",
            "record_lift": "snatch",
            "tag_ids": [],
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{percent_base}");
    let percent_base = percent_base["id"]
        .as_str()
        .expect("id bazy procentu")
        .to_string();
    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "TEST plan usuwania", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().expect("id planu").to_string();
    let (status, items) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{plan_id}/items"),
        Some(&admin),
        Some(json!({"items": [{
            "exercise_id": in_plan,
            "sets": 3,
            "reps": 5,
            "load_type": "percent",
            "load_value": 80,
            "percent_exercise_id": percent_base,
        }]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{items}");

    for (id, expected) in [
        (&in_plan, "w planach: 1"),
        (&percent_base, "jako baza procentu w planach: 1"),
    ] {
        let (status, conflict) = call(
            &app,
            "DELETE",
            &format!("/api/v1/exercises/{id}"),
            Some(&admin),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::CONFLICT, "{conflict}");
        let message = conflict["error"].as_str().expect("komunikat 409");
        assert!(message.contains(expected), "{message}");
        assert!(message.contains("Zarchiwizuj"), "{message}");
        // Ćwiczenie nadal istnieje.
        let (status, still) = call(
            &app,
            "GET",
            &format!("/api/v1/exercises/{id}"),
            Some(&admin),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{still}");
    }
}
