//! Zgłoszenia rekordów 2.0: zawodnik zgłasza, trener akceptuje/odrzuca,
//! dopiero akceptacja wpisuje rekord; dwubój bez zgłoszeń; ranking sort.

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

async fn login(app: &axum::Router, login: &str) -> String {
    let (status, session) = call(
        app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": "Test12345x"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    session["access_token"]
        .as_str()
        .expect("access")
        .to_string()
}

#[tokio::test]
async fn record_submission_acceptance_flow() {
    let dir = std::env::temp_dir().join(format!(
        "slavsztanga-record-submissions-{}",
        uuid::Uuid::new_v4()
    ));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("records.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let coach = login(&app, "test-trener").await;
    let athlete = login(&app, "test-zawodnik").await;
    let today = slavsztanga::rules::warsaw_now().date_naive();

    // Dwubój jest pochodny — zgłoszenia nie przyjmuje.
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/records/submissions",
        Some(&athlete),
        Some(json!({
            "lift": "total", "weight_kg": 182,
            "achieved_on": today.to_string()
        })),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{body}");

    // Zgłoszenie rwania: pending, rekordu jeszcze nie ma.
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/records/submissions",
        Some(&athlete),
        Some(json!({
            "lift": "snatch", "weight_kg": 84,
            "achieved_on": today.to_string(), "note": "trening"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let submission_id = created["submission"]["id"]
        .as_str()
        .expect("id zgłoszenia")
        .to_string();
    assert_eq!(created["submission"]["status"], "pending");

    // Duplikat oczekujący = konflikt.
    let (status, _) = call(
        &app,
        "POST",
        "/api/v1/records/submissions",
        Some(&athlete),
        Some(json!({
            "lift": "snatch", "weight_kg": 84,
            "achieved_on": today.to_string()
        })),
    )
    .await;
    assert_eq!(status, StatusCode::CONFLICT);

    // Zawodnik nie decyduje sam.
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/records/submissions/{submission_id}/decision"),
        Some(&athlete),
        Some(json!({"decision": "accepted"})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);

    // Trener widzi zgłoszenie na liście z katalogiem 9 bojów.
    let (status, list) = call(
        &app,
        "GET",
        "/api/v1/records/submissions?status=pending",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert_eq!(list["official_lifts"].as_array().expect("katalog").len(), 9);
    assert!(
        list["submissions"]
            .as_array()
            .expect("lista")
            .iter()
            .any(|row| row["id"] == submission_id)
    );

    // Akceptacja wpisuje rekord; druga decyzja = konflikt.
    let (status, decided) = call(
        &app,
        "POST",
        &format!("/api/v1/records/submissions/{submission_id}/decision"),
        Some(&coach),
        Some(json!({"decision": "accepted"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{decided}");
    assert_eq!(decided["submission"]["status"], "accepted");
    assert_eq!(decided["is_pr"], true);
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/records/submissions/{submission_id}/decision"),
        Some(&coach),
        Some(json!({"decision": "rejected"})),
    )
    .await;
    assert_eq!(status, StatusCode::CONFLICT);

    let (status, records) = call(&app, "GET", "/api/v1/records", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{records}");
    assert_eq!(records["current"]["snatch"], 84.0);

    // Ranking: sort total i sinclair, zły sort = 422.
    for sort in ["total", "sinclair"] {
        let (status, ranking) = call(
            &app,
            "GET",
            &format!("/api/v1/ranking?sort={sort}"),
            Some(&coach),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{ranking}");
        assert_eq!(ranking["sort"], sort);
        assert_eq!(ranking["sinclair_cycle"], json!([2025, 2028]));
    }
    let (status, _) = call(
        &app,
        "GET",
        "/api/v1/ranking?sort=nazwisko",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY);
}
