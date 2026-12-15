use axum::body::Body;
use axum::http::{Request, StatusCode};
use http_body_util::BodyExt;
use serde_json::{Value, json};
use slavsztanga::rules::{self, Sex};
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

#[tokio::test]
async fn coach_plan_athlete_log_record_and_sinclair() {
    let Ok(url) = std::env::var("DATABASE_URL") else {
        return;
    };
    if !url.to_lowercase().contains("test") {
        return;
    }
    let (_state, app) =
        slavsztanga::bootstrap(slavsztanga::config::Config::from_env().expect("konfiguracja"))
            .await
            .expect("start");

    let (status, health) = call(&app, "GET", "/health", None, None).await;
    assert_eq!(status, StatusCode::OK, "{health}");
    assert_eq!(health["db"], "ok");

    let password = std::env::var("SUPERADMIN_PASSWORD").expect("SUPERADMIN_PASSWORD");
    let login = std::env::var("SUPERADMIN_LOGIN").unwrap_or_else(|_| "admin".into());
    let (status, session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": password})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    let admin = token_of(&session);
    let admin_id = session["user"]["id"]
        .as_str()
        .expect("admin id")
        .to_string();

    let (status, exercises) = call(&app, "GET", "/api/v1/exercises", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{exercises}");
    let list = exercises.as_array().expect("lista");
    let snatch = list
        .iter()
        .find(|row| row["name"] == "Rwanie")
        .expect("Rwanie")["id"]
        .as_str()
        .unwrap()
        .to_string();
    let clean = list
        .iter()
        .find(|row| row["name"] == "Zarzut + podrzut")
        .expect("Zarzut + podrzut")["id"]
        .as_str()
        .unwrap()
        .to_string();

    let stamp = uuid::Uuid::new_v4().simple().to_string();
    let athlete_login = format!("z{}", &stamp[..10]);
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({
            "login": athlete_login,
            "display_name": "Jan Testowy",
            "sex": "male",
            "weight_category": "81"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let temp = created["temporary_password"].as_str().unwrap().to_string();
    let athlete_id = created["user"]["id"].as_str().unwrap().to_string();

    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "Testowy dzień", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().unwrap();
    let (status, plan) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{plan_id}/items"),
        Some(&admin),
        Some(json!({"items": [
            {"exercise_id": snatch, "sets": 1, "reps": 1, "load_type": "percent", "load_value": 70, "rest_seconds": 90},
            {"exercise_id": clean, "sets": 1, "reps": 1, "load_type": "kg", "load_value": 50, "rest_seconds": 120}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");

    let today = rules::warsaw_now()
        .date_naive()
        .format("%Y-%m-%d")
        .to_string();
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{plan_id}/assign"),
        Some(&admin),
        Some(json!({"date": today, "athlete_ids": [athlete_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");
    assert!(assigned["assigned"].as_i64().unwrap_or(0) >= 1);

    let (status, athlete_session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": athlete_login, "password": temp})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete_session}");
    assert_eq!(athlete_session["must_change_password"], true);
    let first = token_of(&athlete_session);
    let (status, changed) = call(
        &app,
        "POST",
        "/api/v1/auth/change-password",
        Some(&first),
        Some(json!({"current_password": temp, "new_password": "NoweHaslo123"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{changed}");
    let athlete = token_of(&changed);

    let (status, hidden) = call(
        &app,
        "GET",
        &format!("/api/v1/records?athlete_id={admin_id}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{hidden}");

    let (status, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    assert!(schedule["empty_message"].is_null(), "{schedule}");
    let items = &schedule["sessions"][0]["items"];
    assert_eq!(items[1]["resolved_kg"], 50.0);
    assert!(items[0]["resolved_kg"].is_null());
    let assignment = schedule["sessions"][0]["assignment_id"].as_str().unwrap();

    let (status, logged) = call(
        &app,
        "POST",
        "/api/v1/logs",
        Some(&athlete),
        Some(json!({
            "date": today,
            "assignment_id": assignment,
            "wellbeing": 4,
            "notes": "test",
            "sets": [
                {"exercise_id": snatch, "set_index": 1, "reps": 1, "weight_kg": 60, "confirm_record": true},
                {"exercise_id": clean, "set_index": 1, "reps": 1, "weight_kg": 80, "confirm_record": true}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{logged}");
    let names = logged["achievements"]
        .as_array()
        .unwrap()
        .iter()
        .filter_map(|row| row["name"].as_str())
        .collect::<Vec<_>>();
    assert!(names.contains(&"Pierwszy trening"), "{logged}");
    assert!(names.contains(&"Pierwszy rekord"), "{logged}");

    let (status, again) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{again}");
    assert_eq!(again["sessions"][0]["items"][0]["resolved_kg"], 42.0);

    let (status, weight) = call(
        &app,
        "POST",
        "/api/v1/body-weight",
        Some(&athlete),
        Some(json!({"weight_kg": 81, "recorded_on": today})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{weight}");

    let (status, records) = call(&app, "GET", "/api/v1/records", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{records}");
    assert_eq!(records["current"]["snatch"], 60.0);
    assert_eq!(records["current"]["clean_and_jerk"], 80.0);
    assert_eq!(records["current"]["total"], 140.0);
    let expected = rules::sinclair_total(140.0, 81.0, Sex::Male);
    let actual = records["current"]["sinclair"].as_f64().expect("sinclair");
    assert!((actual - expected).abs() < 0.001, "{actual} != {expected}");
}
