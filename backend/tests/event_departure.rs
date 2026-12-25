//! Zawody całodniowe (bez godzin) i godzina wyjazdu (migracja 028):
//! normalizacja starts_at do północy, pozostałe typy z godzinami,
//! wyjazd ustawiany najwcześniej tydzień przed, push do zgłoszonych.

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
    session["access_token"]
        .as_str()
        .expect("access")
        .to_string()
}

#[tokio::test]
async fn competition_all_day_and_departure_push() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-departure-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("departure.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let coach = login(&app, "test-trener", "Test12345x").await;
    let athlete = login(&app, "test-zawodnik", "Test12345x").await;

    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&coach), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let athlete_id = athletes
        .as_array()
        .expect("lista")
        .iter()
        .find(|row| row["login"] == "test-zawodnik")
        .expect("zawodnik")["user_id"]
        .as_str()
        .expect("id")
        .to_string();

    let today = slavsztanga::rules::warsaw_now().date_naive();
    let soon = today + chrono::Duration::days(3);
    let far = today + chrono::Duration::days(30);

    // Zawody za 3 dni z godziną w żądaniu: zapisane jako cały dzień.
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&coach),
        Some(json!({
            "name": "Mistrzostwa testowe",
            "kind": "competition",
            "starts_at": format!("{}T10:00:00+01:00", soon.format("%Y-%m-%d")),
            "ends_at": (soon + chrono::Duration::days(1)).format("%Y-%m-%d").to_string(),
            "location": "Ruda Śląska",
            "status": "published",
            "visibility": "selected",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let event = &created["event"];
    let event_id = event["id"].as_str().expect("id wydarzenia").to_string();
    // Kilkudniowe zawody: data do = północ ostatniego dnia.
    let ends = chrono::DateTime::parse_from_rfc3339(event["ends_at"].as_str().expect("koniec"))
        .expect("rfc3339")
        .with_timezone(&chrono_tz::Europe::Warsaw);
    assert_eq!(ends.date_naive(), soon + chrono::Duration::days(1));
    assert_eq!(ends.format("%H:%M").to_string(), "00:00");
    let starts = chrono::DateTime::parse_from_rfc3339(event["starts_at"].as_str().expect("start"))
        .expect("rfc3339")
        .with_timezone(&chrono_tz::Europe::Warsaw);
    assert_eq!(starts.date_naive(), soon);
    assert_eq!(starts.format("%H:%M").to_string(), "00:00");

    // Zgrupowanie zachowuje godzinę.
    let (status, camp) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&coach),
        Some(json!({
            "name": "Zgrupowanie testowe",
            "kind": "camp",
            "starts_at": format!("{}T10:00:00+01:00", soon.format("%Y-%m-%d")),
            "status": "published",
            "visibility": "selected",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{camp}");
    let camp_start =
        chrono::DateTime::parse_from_rfc3339(camp["event"]["starts_at"].as_str().expect("start"))
            .expect("rfc3339")
            .with_timezone(&chrono_tz::Europe::Warsaw);
    assert_eq!(camp_start.format("%H:%M").to_string(), "10:00");

    // Zgłoszenie zawodnika i ustawienie wyjazdu w oknie tygodnia.
    let (status, added) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries"),
        Some(&coach),
        Some(json!({"athlete_ids": [athlete_id], "status": "registered"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{added}");
    let (status, departure) = call(
        &app,
        "PATCH",
        &format!("/api/v1/events/{event_id}/departure"),
        Some(&coach),
        Some(json!({
            "departure_at": format!("{}T06:30:00+01:00", soon.format("%Y-%m-%d")),
            "departure_place": "Hala CKS Slavia",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{departure}");
    assert_eq!(departure["notified"], 1, "{departure}");
    assert_eq!(departure["event"]["departure_place"], "Hala CKS Slavia");

    // Push/skrzynka zawodnika ma powiadomienie o wyjeździe.
    let (status, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert!(
        notes["notifications"]
            .as_array()
            .expect("powiadomienia")
            .iter()
            .any(|note| note["kind"] == "event_departure"),
        "{notes}"
    );

    // Zawody za 30 dni: wyjazdu jeszcze ustawić nie można.
    let (status, far_event) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&coach),
        Some(json!({
            "name": "Dalekie zawody",
            "kind": "competition",
            "starts_at": far.format("%Y-%m-%d").to_string(),
            "status": "published",
            "visibility": "selected",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{far_event}");
    let far_id = far_event["event"]["id"].as_str().expect("id").to_string();
    let (status, too_early) = call(
        &app,
        "PATCH",
        &format!("/api/v1/events/{far_id}/departure"),
        Some(&coach),
        Some(json!({
            "departure_at": format!("{}T06:30:00+01:00", far.format("%Y-%m-%d")),
        })),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{too_early}");
}
