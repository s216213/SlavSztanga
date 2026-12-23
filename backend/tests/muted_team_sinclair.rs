//! Wyciszenie zawodnika przez trenera i suma Sinclaira drużyny:
//! wyciszony zawodnik nie generuje powiadomienia plan-request do
//! trenera (notification_id = nil, brak wpisu w skrzynce), odciszenie
//! przywraca powiadomienia, a `/coach/team-sinclair` sumuje tylko
//! sklasyfikowanych zawodników trenera.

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

async fn plan_requests(app: &axum::Router, coach_token: &str) -> usize {
    let (status, notes) = call(app, "GET", "/api/v1/notifications", Some(coach_token), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    notes["notifications"]
        .as_array()
        .map(|rows| {
            rows.iter()
                .filter(|row| row["kind"] == "plan_request")
                .count()
        })
        .unwrap_or(0)
}

#[tokio::test]
async fn muted_athlete_plan_request_and_team_sinclair() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-muted-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("muted.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");

    let (coach, _coach_id) = login_fresh(&app, "test-trener", "Test12345x").await;
    let (athlete, athlete_id) = login_fresh(&app, "test-zawodnik", "Test12345x").await;
    let (_athlete_f, athlete_f_id) = login_fresh(&app, "test-zawodniczka", "Test12345x").await;

    // Na starcie nikt nie jest wyciszony; zawodnik nie ma dostępu.
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/muted-athletes",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(
        body["athlete_ids"].as_array().map(Vec::len),
        Some(0),
        "{body}"
    );
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/coach/muted-athletes/{athlete_id}"),
        Some(&athlete),
        Some(json!({"muted": true})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);
    let (status, _) = call(
        &app,
        "GET",
        "/api/v1/coach/team-sinclair",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);

    // Wyciszenie (idempotentne) i lista wyciszonych.
    for _ in 0..2 {
        let (status, body) = call(
            &app,
            "POST",
            &format!("/api/v1/coach/muted-athletes/{athlete_id}"),
            Some(&coach),
            Some(json!({"muted": true})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
        assert_eq!(body["athlete_id"], athlete_id, "{body}");
        assert_eq!(body["muted"], true, "{body}");
    }
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/muted-athletes",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["athlete_ids"], json!([athlete_id]), "{body}");

    // Prośba o plan wyciszonego zawodnika: „ok" dla zawodnika, ale
    // notification_id nil i nic w skrzynce trenera.
    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&athlete),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(
        body["notification_id"], "00000000-0000-0000-0000-000000000000",
        "{body}"
    );
    assert_eq!(plan_requests(&app, &coach).await, 0);

    // Odciszenie przywraca powiadomienia (limit dzienny nie został
    // zużyty wyciszoną prośbą, bo nie powstał wpis w skrzynce).
    let (status, body) = call(
        &app,
        "POST",
        &format!("/api/v1/coach/muted-athletes/{athlete_id}"),
        Some(&coach),
        Some(json!({"muted": false})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["muted"], false, "{body}");
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/muted-athletes",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(
        body["athlete_ids"].as_array().map(Vec::len),
        Some(0),
        "{body}"
    );

    let (status, body) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&athlete),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_ne!(
        body["notification_id"], "00000000-0000-0000-0000-000000000000",
        "{body}"
    );
    assert_eq!(plan_requests(&app, &coach).await, 1);

    // Suma Sinclaira drużyny: najpierw komplet tylko zawodnika
    // (zawodniczka bez rekordów = niesklasyfikowana).
    for (id, kg) in [(&athlete_id, 65.0), (&athlete_f_id, 55.0)] {
        let (status, body) = call(
            &app,
            "POST",
            "/api/v1/body-weight",
            Some(&coach),
            Some(json!({"athlete_id": id, "weight_kg": kg, "recorded_on": "2026-12-20"})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
    }
    for (lift, kg) in [("snatch", 80.0), ("clean_and_jerk", 100.0)] {
        let (status, body) = call(
            &app,
            "POST",
            "/api/v1/records",
            Some(&coach),
            Some(json!({
                "athlete_id": athlete_id, "lift": lift, "weight_kg": kg,
                "achieved_on": "2026-12-20"
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
    }
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/team-sinclair",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["athletes_count"], 2, "{body}");
    assert_eq!(body["classified_count"], 1, "{body}");
    let rows = body["rows"].as_array().expect("rows");
    assert_eq!(rows.len(), 1, "{body}");
    assert_eq!(rows[0]["athlete_id"], athlete_id, "{body}");
    assert_eq!(rows[0]["total"], 180.0, "{body}");
    assert_eq!(rows[0]["body_weight_kg"], 65.0, "{body}");
    let first_total = body["total_sinclair"].as_f64().expect("total_sinclair");
    assert!(first_total > 0.0, "{body}");
    assert!(
        (first_total - rows[0]["sinclair"].as_f64().unwrap()).abs() < 0.01,
        "{body}"
    );

    // Komplet zawodniczki: oboje sklasyfikowani, suma rośnie i równa
    // się sumie wierszy, wiersze malejąco po Sinclairze.
    for (lift, kg) in [("snatch", 60.0), ("clean_and_jerk", 80.0)] {
        let (status, body) = call(
            &app,
            "POST",
            "/api/v1/records",
            Some(&coach),
            Some(json!({
                "athlete_id": athlete_f_id, "lift": lift, "weight_kg": kg,
                "achieved_on": "2026-12-20"
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
    }
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/team-sinclair",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    assert_eq!(body["athletes_count"], 2, "{body}");
    assert_eq!(body["classified_count"], 2, "{body}");
    let rows = body["rows"].as_array().expect("rows");
    assert_eq!(rows.len(), 2, "{body}");
    let sinclairs: Vec<f64> = rows
        .iter()
        .map(|row| row["sinclair"].as_f64().expect("sinclair"))
        .collect();
    assert!(sinclairs[0] >= sinclairs[1], "{body}");
    let total = body["total_sinclair"].as_f64().expect("total_sinclair");
    assert!(total > first_total, "{body}");
    assert!(
        (total - sinclairs.iter().sum::<f64>()).abs() < 0.01,
        "{body}"
    );
    for row in rows {
        assert!(row["display_name"].as_str().is_some(), "{body}");
        assert!(row["total"].as_f64().is_some(), "{body}");
        assert!(row["body_weight_kg"].as_f64().is_some(), "{body}");
    }
}
