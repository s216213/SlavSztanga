//! Historia startów, statystyki i ważenie przed zawodami
//! (migracje 025–026): CRUD trenera z walidacją PL i liczonym
//! dwubojem/Sinclairem, serie statystyk, punkty kontrolne ważenia,
//! tick przypomnień 14d, status masa vs kategoria, flagi funkcji.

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
async fn starts_stats_and_weigh_ins() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-starts-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("starts.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;
    let coach = login(&app, "test-trener", "Test12345x").await;
    let athlete = login(&app, "test-zawodnik", "Test12345x").await;
    let other_athlete = login(&app, "test-zawodniczka", "Test12345x").await;

    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let row = athletes
        .as_array()
        .expect("lista")
        .iter()
        .find(|row| row["login"] == "test-zawodnik")
        .expect("zawodnik")
        .clone();
    let athlete_id = row["user_id"].as_str().expect("id").to_string();
    let slug = row["slug"].as_str().expect("slug").to_string();

    let today = slavsztanga::rules::warsaw_now().date_naive();
    let start_date = (today - chrono::Duration::days(30))
        .format("%Y-%m-%d")
        .to_string();

    // Zawodnik nie uzupełnia własnej historii; trener tak.
    let payload = json!({
        "date": start_date,
        "competition_name": "Mistrzostwa Polski U20",
        "category": "65",
        "snatch_attempts": [
            {"kg": 80.0, "success": true},
            {"kg": 84.0, "success": true},
            {"kg": 87.0, "success": false}
        ],
        "cj_attempts": [
            {"kg": 95.0, "success": true},
            {"kg": 98.0, "success": true}
        ],
        "bodyweight_kg": 64.5,
        "place": 2,
        "note": "Start sprzed platformy"
    });
    let (status, forbidden) = call(
        &app,
        "POST",
        &format!("/api/v1/athletes/{slug}/starts"),
        Some(&athlete),
        Some(payload.clone()),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{forbidden}");
    let (status, created) = call(
        &app,
        "POST",
        &format!("/api/v1/athletes/{slug}/starts"),
        Some(&coach),
        Some(payload),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    assert_eq!(created["snatch_result_kg"], 84.0);
    assert_eq!(created["cj_result_kg"], 98.0);
    assert_eq!(created["total_kg"], 182.0);
    assert!(
        created["sinclair"].as_f64().unwrap_or(0.0) > 200.0,
        "{created}"
    );
    assert_eq!(created["historical"], true);
    let start_id = created["id"].as_str().expect("start id").to_string();

    // Walidacja PL: za dużo prób, data z przyszłości, brak wyników.
    for bad in [
        json!({"date": start_date, "competition_name": "Zawody",
               "snatch_attempts": [
                   {"kg": 80.0, "success": true}, {"kg": 82.0, "success": true},
                   {"kg": 84.0, "success": true}, {"kg": 86.0, "success": true}]}),
        json!({"date": "2999-01-01", "competition_name": "Zawody",
               "snatch_result_kg": 80.0}),
        json!({"date": start_date, "competition_name": "Zawody"}),
        json!({"date": start_date, "competition_name": "Z",
               "snatch_result_kg": 80.0}),
    ] {
        let (status, rejected) = call(
            &app,
            "POST",
            &format!("/api/v1/athletes/{athlete_id}/starts"),
            Some(&coach),
            Some(bad),
        )
        .await;
        assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{rejected}");
    }

    // Lista: zawodnik widzi swoje, inny zawodnik nie.
    let (status, list) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{slug}/starts"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert_eq!(list["starts"].as_array().expect("starts").len(), 1);
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{slug}/starts"),
        Some(&other_athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND);

    // PATCH przelicza dwubój; DELETE usuwa.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/athletes/{slug}/starts/{start_id}"),
        Some(&coach),
        Some(json!({
            "date": start_date,
            "competition_name": "Mistrzostwa Polski U20",
            "category": "65",
            "snatch_result_kg": 85.0,
            "cj_result_kg": 100.0,
            "bodyweight_kg": 64.8,
            "place": 1
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["total_kg"], 185.0);

    // Dane do statystyk: rekordy, masa, obecność, dziennik.
    for (lift, kg) in [("snatch", 82.0), ("clean_and_jerk", 96.0)] {
        let (status, record) = call(
            &app,
            "POST",
            "/api/v1/records",
            Some(&admin),
            Some(json!({
                "athlete_id": athlete_id, "lift": lift, "weight_kg": kg,
                "achieved_on": start_date
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{record}");
    }
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/body-weight",
        Some(&admin),
        Some(json!({"athlete_id": athlete_id, "weight_kg": 65.0, "recorded_on": start_date})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    let (status, marked) = call(
        &app,
        "PUT",
        "/api/v1/attendance",
        Some(&coach),
        Some(json!({"date": start_date, "marks": [{"athlete_id": athlete_id, "present": true}]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{marked}");
    let (status, log) = call(
        &app,
        "POST",
        "/api/v1/logs",
        Some(&coach),
        Some(json!({"athlete_id": athlete_id, "date": start_date, "sets": []})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{log}");

    let (status, stats) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{slug}/stats"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{stats}");
    assert_eq!(stats["records"]["snatch_kg"], 85.0, "{stats}");
    assert_eq!(stats["records"]["total_kg"], 185.0, "{stats}");
    assert!(stats["records"]["sinclair"].as_f64().unwrap_or(0.0) > 200.0);
    assert!(
        stats["series"]["sinclair"]
            .as_array()
            .expect("sinclair series")
            .iter()
            .any(|point| point["source"] == "start" && point["total_kg"] == 185.0),
        "{stats}"
    );
    assert!(
        stats["series"]["snatch"]
            .as_array()
            .expect("snatch series")
            .iter()
            .any(|point| point["kg"] == 85.0),
        "{stats}"
    );
    assert!(
        stats["attendance_monthly"]
            .as_array()
            .expect("attendance")
            .iter()
            .any(|month| month["present"] == 1),
        "{stats}"
    );
    assert!(stats["weekly_volume"].is_array());
    assert!(stats["comparison"]["current"].is_object());
    assert!(stats["comparison"]["delta"].is_object());

    // Flagi stats/start_history wyłączają endpointy (403 feature_disabled).
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {"stats": false, "start_history": false}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, disabled) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{slug}/stats"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{disabled}");
    assert_eq!(disabled["code"], "feature_disabled");
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{slug}/starts"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {"stats": true, "start_history": true}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);

    // --- Ważenie: zawody za 14 dni, zgłoszony zawodnik, tick 14d.
    let event_date = today + chrono::Duration::days(14);
    let (status, event) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&coach),
        Some(json!({
            "name": "Zawody ważenia TEST",
            "kind": "competition",
            "starts_at": format!("{}T09:00:00Z", event_date.format("%Y-%m-%d")),
            "status": "published",
            "visibility": "all"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{event}");
    let event_id = event["event"]["id"].as_str().expect("event id").to_string();
    let (status, added) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries"),
        Some(&coach),
        Some(json!({"athlete_ids": [athlete_id], "status": "registered", "weight_category": "65"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{added}");

    // Tick przypomnień na dziś (punkt 14d) + dedup przy drugim przebiegu.
    let now = slavsztanga::rules::warsaw_now();
    let report = slavsztanga::routes::events::weigh_in_reminder_run_at(&state, now)
        .await
        .expect("tick ważenia");
    assert_eq!(report["sent"], 1, "{report}");
    let report = slavsztanga::routes::events::weigh_in_reminder_run_at(&state, now)
        .await
        .expect("tick ważenia 2");
    assert_eq!(report["sent"], 0, "{report}");
    let (status, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert!(
        notes["notifications"]
            .as_array()
            .expect("notes")
            .iter()
            .any(|row| row["kind"] == "weigh_in_reminder" && row["audience"] == "athlete"),
        "{notes}"
    );

    // Status przed wpisem: brak punktu 14d.
    let (status, status_body) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}/weigh-ins"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{status_body}");
    assert_eq!(status_body["days_until"], 14);
    let row = &status_body["athletes"][0];
    assert_eq!(row["missing_checkpoints"], json!(["14d"]), "{status_body}");
    assert_eq!(row["category_limit_kg"], 65.0);

    // Wpis zawodnika powyżej kategorii + powiadomienie trenera.
    let (status, weigh) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/weigh-ins"),
        Some(&athlete),
        Some(json!({"bodyweight_kg": 66.2, "checkpoint": "14d"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{weigh}");
    assert_eq!(weigh["checkpoint"], "14d");
    let (status, coach_notes) =
        call(&app, "GET", "/api/v1/notifications", Some(&coach), None).await;
    assert_eq!(status, StatusCode::OK, "{coach_notes}");
    assert!(
        coach_notes["notifications"]
            .as_array()
            .expect("coach notes")
            .iter()
            .any(|row| row["kind"] == "weigh_in_submitted" && row["audience"] == "coach"),
        "{coach_notes}"
    );

    // Ponowny wpis tego samego punktu nadpisuje; status pokazuje nadwagę.
    let (status, weigh) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/weigh-ins"),
        Some(&coach),
        Some(json!({"athlete_id": athlete_id, "bodyweight_kg": 65.4, "checkpoint": "14d"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{weigh}");
    let (status, status_body) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}/weigh-ins"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{status_body}");
    let row = &status_body["athletes"][0];
    assert_eq!(row["latest_bodyweight_kg"], 65.4, "{status_body}");
    assert_eq!(row["over_category"], true);
    assert_eq!(row["missing_checkpoints"], json!([]));
    // Zawodnik widzi tylko siebie; walidacja punktu kontrolnego.
    let (status, own) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}/weigh-ins"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{own}");
    assert_eq!(own["athletes"].as_array().expect("own").len(), 1);
    let (status, rejected) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/weigh-ins"),
        Some(&athlete),
        Some(json!({"bodyweight_kg": 65.0, "checkpoint": "3d"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{rejected}");

    // Flaga weigh_in_reminders wyłącza tick (wpisy nadal działają).
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {"weigh_in_reminders": false}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let report = slavsztanga::routes::events::weigh_in_reminder_run_at(&state, now)
        .await
        .expect("tick wyłączony");
    assert_eq!(report["enabled"], false);

    // DELETE startu na końcu.
    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/athletes/{slug}/starts/{start_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    let (status, list) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{slug}/starts"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert_eq!(list["starts"].as_array().expect("starts").len(), 0);
}
