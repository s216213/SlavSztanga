//! Widoczność zawodów dla wybranych (migracja 029) i cofanie zgłoszeń.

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
async fn selected_audience_and_external_participants() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-audience-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("audience.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let coach = login(&app, "test-trener", "Test12345x").await;
    let unselected = login(&app, "test-zawodnik", "Test12345x").await;

    // Drugi zawodnik trenera — ten będzie wybrany.
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&coach),
        Some(json!({
            "login": "wybrany-zawodnik",
            "display_name": "Wybrany Zawodnik",
            "sex": "male",
            "weight_category": "85",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let chosen_id = created["user"]["id"].as_str().expect("id").to_string();
    let temp = created["temporary_password"]
        .as_str()
        .expect("hasło tymczasowe")
        .to_string();
    let chosen = login(&app, "wybrany-zawodnik", &temp).await;
    // Pierwsze logowanie: wymuszenie zmiany hasła blokuje API — zmień je.
    let (status, changed) = call(
        &app,
        "POST",
        "/api/v1/auth/change-password",
        Some(&chosen),
        Some(json!({"new_password": "NoweHaslo123"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{changed}");
    let chosen = login(&app, "wybrany-zawodnik", "NoweHaslo123").await;

    let today = slavsztanga::rules::warsaw_now().date_naive();
    let day = (today + chrono::Duration::days(14))
        .format("%Y-%m-%d")
        .to_string();
    let (status, event) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&coach),
        Some(json!({
            "name": "Zawody tylko dla wybranych",
            "kind": "competition",
            "starts_at": day,
            "status": "published",
            "visibility": "selected",
            "audience_athlete_ids": [chosen_id],
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{event}");
    assert_eq!(event["notified"], 1, "{event}");
    let event_id = event["event"]["id"].as_str().expect("id").to_string();

    // Wybrany widzi na liście i w szczegółach, jeszcze bez zgłoszenia;
    // listy jadących jeszcze nie widzi.
    let (status, list) = call(&app, "GET", "/api/v1/events", Some(&chosen), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert!(
        list["events"]
            .as_array()
            .expect("lista")
            .iter()
            .any(|row| row["id"] == event_id),
        "{list}"
    );
    let (status, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{detail}");
    assert!(detail["my_entry_status"].is_null(), "{detail}");
    assert!(
        detail.get("audience").is_none(),
        "odbiorcy tylko dla personelu: {detail}"
    );

    // Niewybrany: brak na liście i 404 w szczegółach.
    let (status, list) = call(&app, "GET", "/api/v1/events", Some(&unselected), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert!(
        !list["events"]
            .as_array()
            .expect("lista")
            .iter()
            .any(|row| row["id"] == event_id),
        "{list}"
    );
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&unselected),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND);

    // Trener dopisuje osobę bez konta; zawodnik nie może.
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/external-participants"),
        Some(&chosen),
        Some(json!({"display_name": "Obcy Zawodnik"})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);
    let (status, external) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/external-participants"),
        Some(&coach),
        Some(json!({
            "display_name": "Obcy Zawodnik",
            "group_label": "Grupa trenera X",
            "weight_category": "85",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{external}");
    let external_id = external["external_participants"][0]["id"]
        .as_str()
        .expect("id zewnętrznego")
        .to_string();

    // Przed zgłoszeniem wybrany nie widzi zewnętrznych.
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(
        detail["external_participants"]
            .as_array()
            .expect("zewn.")
            .len(),
        0,
        "{detail}"
    );

    // Po zgłoszeniu widzi, kto jedzie: siebie i osobę bez konta.
    let (status, added) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries"),
        Some(&coach),
        Some(json!({"athlete_ids": [chosen_id], "status": "registered"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{added}");
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(
        detail["entries"].as_array().expect("zgłoszeni").len(),
        1,
        "{detail}"
    );
    assert_eq!(
        detail["external_participants"][0]["display_name"], "Obcy Zawodnik",
        "{detail}"
    );
    assert_eq!(detail["entries_count"], 2, "{detail}");
    assert_eq!(detail["confirmed_count"], 2, "{detail}");

    // Personel widzi odbiorców; edycja i usunięcie zewnętrznego działa.
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(detail["audience"][0]["athlete_id"], chosen_id, "{detail}");
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/events/{event_id}/external-participants/{external_id}"),
        Some(&coach),
        Some(json!({"group_label": "Inna grupa"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(
        patched["external_participants"][0]["group_label"],
        "Inna grupa"
    );
    let (status, removed) = call(
        &app,
        "DELETE",
        &format!("/api/v1/events/{event_id}/external-participants/{external_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{removed}");
    assert_eq!(
        removed["external_participants"]
            .as_array()
            .expect("zewn.")
            .len(),
        0
    );

    // Cofnięcie przez zawodnika: prośba oczekuje, zgłoszenie nadal aktywne,
    // trener dostaje powiadomienie.
    let (status, pending) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/withdraw"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{pending}");
    assert_eq!(pending["pending"], true, "{pending}");
    assert!(
        pending["entry"]["withdrawal_requested_at"].is_string(),
        "{pending}"
    );
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(
        detail["entries"].as_array().expect("zgłoszeni").len(),
        1,
        "{detail}"
    );
    assert!(
        detail["entries"][0]["withdrawal_requested_at"].is_string(),
        "{detail}"
    );
    let (_, notes) = call(&app, "GET", "/api/v1/notifications", Some(&coach), None).await;
    assert!(
        notes["notifications"]
            .as_array()
            .expect("powiadomienia")
            .iter()
            .any(|note| {
                note["kind"] == "event_confirmation"
                    && note["title"]
                        .as_str()
                        .is_some_and(|t| t.contains("Cofnięcie"))
            }),
        "{notes}"
    );
    // Druga prośba bez decyzji = błąd.
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/withdraw"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY);

    // Trener odrzuca: zgłoszenie zostaje, zawodnik powiadomiony.
    let (status, decision) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries/{chosen_id}/withdrawal-decision"),
        Some(&coach),
        Some(json!({"approve": false})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{decision}");
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(detail["my_entry_status"], "registered", "{detail}");
    assert!(
        detail["entries"][0]["withdrawal_requested_at"].is_null(),
        "{detail}"
    );

    // Ponowna prośba i zatwierdzenie: zgłoszenie znika z listy jadących.
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/withdraw"),
        Some(&chosen),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, decision) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries/{chosen_id}/withdrawal-decision"),
        Some(&coach),
        Some(json!({"approve": true})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{decision}");
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&chosen),
        None,
    )
    .await;
    assert!(detail["my_entry_status"].is_null(), "{detail}");
    assert_eq!(detail["entries_count"], 0, "{detail}");
    let (_, notes) = call(&app, "GET", "/api/v1/notifications", Some(&chosen), None).await;
    assert!(
        notes["notifications"]
            .as_array()
            .expect("powiadomienia")
            .iter()
            .any(|note| {
                note["title"]
                    .as_str()
                    .is_some_and(|t| t.contains("Cofnięto zgłoszenie"))
            }),
        "{notes}"
    );

    // Cofnięcie przez trenera działa od razu, z powiadomieniem zawodnika.
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries"),
        Some(&coach),
        Some(json!({"athlete_ids": [chosen_id], "status": "registered"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, removed) = call(
        &app,
        "DELETE",
        &format!("/api/v1/events/{event_id}/entries/{chosen_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{removed}");
    let (_, detail) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(
        detail["entries"].as_array().expect("zgłoszeni").len(),
        0,
        "{detail}"
    );

    // Pusta lista wybranych przy selected = błąd walidacji.
    let (status, rejected) = call(
        &app,
        "PATCH",
        &format!("/api/v1/events/{event_id}"),
        Some(&coach),
        Some(json!({"visibility": "selected", "audience_athlete_ids": []})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{rejected}");
}
