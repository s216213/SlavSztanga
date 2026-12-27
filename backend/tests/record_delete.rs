//! Trwałe usuwanie rekordów: zawodnik własny, trener/admin podopiecznego,
//! obcy zawodnik nie może; bieżący rekord przelicza się z historii.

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

async fn create_athlete(app: &axum::Router, admin: &str, athlete_login: &str) -> (String, String) {
    let (status, created) = call(
        app,
        "POST",
        "/api/v1/athletes",
        Some(admin),
        Some(json!({
            "login": athlete_login,
            "display_name": "TEST Usuwanie Rekordów",
            "sex": "male",
            "weight_category": "85"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let id = created["user"]["id"].as_str().expect("id").to_string();
    let temp = created["temporary_password"]
        .as_str()
        .expect("hasło tymczasowe")
        .to_string();
    let token = login(app, athlete_login, &temp).await;
    (id, token)
}

async fn add_record(app: &axum::Router, admin: &str, athlete_id: &str, kg: f64, date: &str) {
    let (status, saved) = call(
        app,
        "POST",
        "/api/v1/records",
        Some(admin),
        Some(json!({
            "athlete_id": athlete_id,
            "lift": "snatch",
            "weight_kg": kg,
            "achieved_on": date
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{saved}");
}

async fn history_ids(
    app: &axum::Router,
    token: &str,
    athlete_id: Option<&str>,
) -> Vec<(String, f64)> {
    let uri = match athlete_id {
        Some(id) => format!("/api/v1/records?athlete_id={id}&include_archived=true"),
        None => "/api/v1/records?include_archived=true".to_string(),
    };
    let (status, records) = call(app, "GET", &uri, Some(token), None).await;
    assert_eq!(status, StatusCode::OK, "{records}");
    records["history"]
        .as_array()
        .expect("historia")
        .iter()
        .map(|row| {
            (
                row["id"].as_str().expect("id rekordu").to_string(),
                row["weight_kg"].as_f64().expect("kg"),
            )
        })
        .collect()
}

#[tokio::test]
async fn delete_record_permanent_owner_coach_and_foreign() {
    let dir = std::env::temp_dir().join(format!(
        "slavsztanga-record-delete-{}",
        uuid::Uuid::new_v4()
    ));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("records.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;

    let stamp = uuid::Uuid::new_v4().simple().to_string();
    let (athlete_id, athlete) = create_athlete(&app, &admin, &format!("a{}", &stamp[..10])).await;
    let (_foreign_id, foreign) = create_athlete(&app, &admin, &format!("b{}", &stamp[..10])).await;

    add_record(&app, &admin, &athlete_id, 80.0, "2026-01-10").await;
    add_record(&app, &admin, &athlete_id, 84.0, "2026-02-10").await;
    let history = history_ids(&app, &athlete, None).await;
    assert_eq!(history.len(), 2, "{history:?}");
    let best_id = history
        .iter()
        .find(|(_, kg)| *kg == 84.0)
        .expect("rekord 84")
        .0
        .clone();
    let older_id = history
        .iter()
        .find(|(_, kg)| *kg == 80.0)
        .expect("rekord 80")
        .0
        .clone();

    // Obcy zawodnik nie usuwa cudzego rekordu.
    let (status, denied) = call(
        &app,
        "DELETE",
        &format!("/api/v1/records/{best_id}/permanent"),
        Some(&foreign),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{denied}");

    // Zawodnik usuwa własny najlepszy rekord: bieżący spada do 80 kg,
    // wiersz znika też z historii z archiwum (to nie archiwizacja).
    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/records/{best_id}/permanent"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    assert_eq!(deleted["ok"], true, "{deleted}");
    let (status, records) = call(&app, "GET", "/api/v1/records", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{records}");
    assert_eq!(records["current"]["snatch"], 80.0, "{records}");
    assert_eq!(history_ids(&app, &athlete, None).await.len(), 1);

    // Ponowne usunięcie tego samego id = 404.
    let (status, gone) = call(
        &app,
        "DELETE",
        &format!("/api/v1/records/{best_id}/permanent"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{gone}");

    // Trener/admin usuwa rekord podopiecznego.
    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/records/{older_id}/permanent"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    assert!(
        history_ids(&app, &admin, Some(&athlete_id))
            .await
            .is_empty()
    );
}
