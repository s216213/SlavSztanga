//! Tryb offline pełny (1.4.0): idempotencja i konflikty kolejki zapisu
//! na świeżej bazie SQLite. Wpisy zawodnika per ćwiczenie scalają się
//! w jeden trening, ponowna wysyłka nie dubluje, zniknięte przypisanie
//! daje kod assignment_gone, a edycja planu na starej wersji dostaje 409
//! (serwer wygrywa) przy idempotentnym tworzeniu/przypisywaniu planu.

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
    let token = session["access_token"].as_str().unwrap().to_string();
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
        return (
            changed["access_token"].as_str().unwrap().to_string(),
            user_id,
        );
    }
    (token, user_id)
}

#[tokio::test]
async fn offline_queue_idempotency_merge_and_conflicts() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-offline-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("offline.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let (admin, _admin_id) = login_fresh(&app, "admin", "Admin12345x").await;
    let today = slavsztanga::rules::warsaw_now()
        .date_naive()
        .format("%Y-%m-%d")
        .to_string();

    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({"login": "zaw-off", "display_name": "Zawodnik Offline", "sex": "male"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let athlete_id = created["user"]["id"].as_str().unwrap().to_string();
    let athlete_temp = created["temporary_password"].as_str().unwrap().to_string();
    let (athlete, _) = login_fresh(&app, "zaw-off", &athlete_temp).await;

    let (status, exercises) = call(&app, "GET", "/api/v1/exercises", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{exercises}");
    let exercise_id = |name: &str| {
        exercises
            .as_array()
            .unwrap()
            .iter()
            .find(|row| row["name"] == name)
            .unwrap_or_else(|| panic!("brak ćwiczenia {name}: {exercises}"))["id"]
            .as_str()
            .unwrap()
            .to_string()
    };
    let snatch = exercise_id("Rwanie");
    let clean = exercise_id("Zarzut + podrzut");

    // Tworzenie planu z kolejki offline: ten sam client_id = ten sam plan.
    let plan_client = uuid::Uuid::new_v4().to_string();
    let mut plan_id = String::new();
    let mut plan_updated = String::new();
    for _ in 0..2 {
        let (status, plan) = call(
            &app,
            "POST",
            "/api/v1/plans",
            Some(&admin),
            Some(json!({"name": "Plan offline", "kind": "day", "client_id": plan_client})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{plan}");
        let id = plan["id"].as_str().unwrap().to_string();
        if plan_id.is_empty() {
            plan_id = id;
            plan_updated = plan["updated_at"].as_str().unwrap().to_string();
        } else {
            assert_eq!(id, plan_id, "duplikat planu z kolejki: {plan}");
        }
    }
    let (status, plans) = call(&app, "GET", "/api/v1/plans", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{plans}");
    assert_eq!(
        plans
            .as_array()
            .unwrap()
            .iter()
            .filter(|row| row["name"] == "Plan offline")
            .count(),
        1,
        "{plans}"
    );

    // Konflikt edycji: stara wersja bazowa = 409 (serwer wygrywa),
    // świeża wersja przechodzi.
    let stale = (chrono::DateTime::parse_from_rfc3339(&plan_updated).unwrap()
        - chrono::Duration::minutes(5))
    .to_rfc3339();
    let (status, conflict) = call(
        &app,
        "PATCH",
        &format!("/api/v1/plans/{plan_id}"),
        Some(&admin),
        Some(json!({"name": "Plan offline v2", "base_updated_at": stale})),
    )
    .await;
    assert_eq!(status, StatusCode::CONFLICT, "{conflict}");
    assert_eq!(conflict["code"], "conflict", "{conflict}");
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/plans/{plan_id}"),
        Some(&admin),
        Some(json!({"name": "Plan offline v2", "base_updated_at": plan_updated})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    let fresh_updated = patched["updated_at"].as_str().unwrap().to_string();
    let (status, items) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{plan_id}/items"),
        Some(&admin),
        Some(json!({
            "base_updated_at": fresh_updated,
            "items": [
                {"exercise_id": snatch, "sets": 3, "reps": 2, "load_type": "kg", "load_value": 60},
                {"exercise_id": clean, "sets": 3, "reps": 2, "load_type": "kg", "load_value": 80}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{items}");

    // Przypisanie z kolejki: ponowna wysyłka nie dubluje ani nie powiadamia.
    let assign_client = uuid::Uuid::new_v4().to_string();
    for attempt in 0..2 {
        let (status, assigned) = call(
            &app,
            "POST",
            &format!("/api/v1/plans/{plan_id}/assign"),
            Some(&admin),
            Some(json!({
                "date": today,
                "athlete_ids": [athlete_id],
                "client_id": assign_client
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{assigned}");
        if attempt == 0 {
            assert_eq!(assigned["assigned"], 1, "{assigned}");
        } else {
            assert_eq!(assigned["assigned"], 0, "{assigned}");
            assert_eq!(assigned["duplicate"], true, "{assigned}");
        }
    }

    let (status, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    assert_eq!(
        schedule["sessions"].as_array().unwrap().len(),
        1,
        "{schedule}"
    );
    let assignment = schedule["sessions"][0]["assignment_id"]
        .as_str()
        .unwrap()
        .to_string();

    // Kolejka zawodnika: dwa wpisy per ćwiczenie scalają się w jeden
    // trening (zapis drugiego ćwiczenia nie kasuje pierwszego).
    let log_a = uuid::Uuid::new_v4().to_string();
    let log_b = uuid::Uuid::new_v4().to_string();
    let sync_body = json!({"logs": [
        {"client_id": log_a, "date": today, "assignment_id": assignment, "wellbeing": 4,
         "sets": [{"exercise_id": snatch, "set_index": 1, "reps": 2, "weight_kg": 60}]},
        {"client_id": log_b, "date": today, "assignment_id": assignment, "wellbeing": 4,
         "sets": [{"exercise_id": clean, "set_index": 1, "reps": 2, "weight_kg": 80}]}
    ]});
    let (status, synced) = call(
        &app,
        "POST",
        "/api/v1/sync",
        Some(&athlete),
        Some(sync_body),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{synced}");
    let results = synced["results"].as_array().unwrap();
    assert!(results.iter().all(|row| row["status"] == "ok"), "{synced}");
    assert_eq!(results[0]["log_id"], results[1]["log_id"], "{synced}");

    // Ponowna wysyłka tego samego wpisu z poprawionym ciężarem:
    // aktualizuje, nie dubluje; serie drugiego ćwiczenia zostają.
    let (status, resynced) = call(
        &app,
        "POST",
        "/api/v1/sync",
        Some(&athlete),
        Some(json!({"logs": [
            {"client_id": log_a, "date": today, "assignment_id": assignment, "wellbeing": 5,
             "sets": [{"exercise_id": snatch, "set_index": 1, "reps": 2, "weight_kg": 62.5}]}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{resynced}");
    assert_eq!(resynced["results"][0]["status"], "ok", "{resynced}");
    let (status, logs) = call(&app, "GET", "/api/v1/logs", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{logs}");
    let logs = logs.as_array().unwrap();
    assert_eq!(logs.len(), 1, "{logs:?}");
    let sets = logs[0]["sets"].as_array().unwrap();
    assert_eq!(sets.len(), 2, "{logs:?}");
    assert!(sets.iter().any(|set| set["weight_kg"] == 62.5), "{logs:?}");
    assert!(sets.iter().any(|set| set["weight_kg"] == 80.0), "{logs:?}");

    // Zniknięte przypisanie: kod assignment_gone, reszta kolejki idzie
    // dalej, a wpis dosłany jako trening wolny zapisuje się normalnie.
    let gone = uuid::Uuid::new_v4().to_string();
    let free = uuid::Uuid::new_v4().to_string();
    let (status, synced) = call(
        &app,
        "POST",
        "/api/v1/sync",
        Some(&athlete),
        Some(json!({"logs": [
            {"client_id": gone, "date": today,
             "assignment_id": uuid::Uuid::new_v4().to_string(),
             "sets": [{"exercise_id": snatch, "set_index": 1, "reps": 1, "weight_kg": 50}]},
            {"client_id": free, "date": today, "title": "Trening wolny offline",
             "sets": [{"exercise_id": snatch, "set_index": 1, "reps": 1, "weight_kg": 50}]}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{synced}");
    assert_eq!(synced["results"][0]["status"], "error", "{synced}");
    assert_eq!(synced["results"][0]["code"], "assignment_gone", "{synced}");
    assert_eq!(synced["results"][1]["status"], "ok", "{synced}");
}
