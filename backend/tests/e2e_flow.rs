//! E2E przepływu platformy na świeżej bazie SQLite (bez env, zawsze
//! uruchamiany przez `cargo test`): logowanie, plan na dziś,
//! powiadomienie personalne, zawody, Web Push, crash reporting,
//! logi/status admina i raport backupu. To jest bramka przed release
//! (workflow Backend check + docelowo job w CI, patrz docs/CI-E2E.md).

use axum::body::Body;
use axum::http::{Request, StatusCode};
use http_body_util::BodyExt;
use serde_json::{Value, json};
use tower::ServiceExt;

// Klucze wyłącznie testowe (wygenerowane na potrzeby tego pliku).
const VAPID_PUBLIC: &str =
    "BAhY7xK-ov1Riu12Pi7Yvf3_eGSPk18uc7J22Y9Lv0IiSPbdSmfFfQqy_ELzugXeLYZ31D9RCnutcuAiIgux-YU";
const VAPID_PRIVATE: &str = "GuUtC7OfTxbwG8R92uzDJliEc3CwapRRALu6a2_ZGgw";
const SUB_P256DH: &str =
    "BGcUQW2OI_SS3_aYPT682Om4YSVuIgKVtG5ETORFC3XxQlEPAUFJnVLFQuXm3z6VGKSXIJezL_1Ek09El2a0Pzs";
const SUB_AUTH: &str = "DtZ7NaodG9VkMoX_Tpbg5Q";

async fn call(
    app: &axum::Router,
    method: &str,
    uri: &str,
    token: Option<&str>,
    body: Option<Value>,
) -> (StatusCode, Value) {
    call_headers(app, method, uri, token, body, &[]).await
}

async fn call_headers(
    app: &axum::Router,
    method: &str,
    uri: &str,
    token: Option<&str>,
    body: Option<Value>,
    headers: &[(&str, &str)],
) -> (StatusCode, Value) {
    let mut builder = Request::builder().method(method).uri(uri);
    if let Some(token) = token {
        builder = builder.header("authorization", format!("Bearer {token}"));
    }
    for (name, value) in headers {
        builder = builder.header(*name, *value);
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
async fn e2e_login_plan_notification_event_and_platform() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-e2e-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("e2e.sqlite");
    let mut config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    config.vapid_public_key = Some(VAPID_PUBLIC.into());
    config.vapid_private_key = Some(VAPID_PRIVATE.into());
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");

    // Health: wersja, środowisko staging, min. wersje aplikacji, Web Push.
    let (status, health) = call(&app, "GET", "/health", None, None).await;
    assert_eq!(status, StatusCode::OK, "{health}");
    assert_eq!(health["db"], "ok");
    assert_eq!(health["environment"], "staging");
    assert_eq!(health["web_push_configured"], true, "{health}");
    assert!(
        health["min_client"]["athlete_android_version_code"]
            .as_u64()
            .unwrap_or(0)
            >= 29,
        "{health}"
    );
    assert!(
        health["min_client"]["trainer_android_version_code"]
            .as_u64()
            .unwrap_or(0)
            >= 29,
        "{health}"
    );

    // Logowanie superadmina i kont TEST ze stagingu.
    let (status, session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "admin", "password": "Admin12345x"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    let admin = token_of(&session);

    let (status, athlete_session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "test-zawodnik", "password": "Test12345x"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete_session}");
    let athlete = token_of(&athlete_session);
    let athlete_id = athlete_session["user"]["id"]
        .as_str()
        .expect("athlete id")
        .to_string();

    // Plan na dziś: trener tworzy, przypisuje, zawodnik widzi w grafiku.
    let (status, exercises) = call(&app, "GET", "/api/v1/exercises", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{exercises}");
    let snatch = exercises
        .as_array()
        .expect("lista")
        .iter()
        .find(|row| row["name"] == "Rwanie")
        .expect("Rwanie")["id"]
        .as_str()
        .unwrap()
        .to_string();
    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "E2E dzień", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().unwrap().to_string();
    let (status, plan) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{plan_id}/items"),
        Some(&admin),
        Some(json!({"items": [
            {"exercise_id": snatch, "sets": 3, "reps": 2, "load_type": "kg", "load_value": 60, "rest_seconds": 90}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let today = slavsztanga::rules::warsaw_now()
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
        schedule["sessions"][0]["items"][0]["exercise_name"], "Rwanie",
        "{schedule}"
    );

    // Web Push: konfiguracja, subskrypcja per konto, wypisanie.
    let (status, push_config) =
        call(&app, "GET", "/api/v1/push/web/config", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{push_config}");
    assert_eq!(push_config["enabled"], true);
    assert_eq!(push_config["public_key"], VAPID_PUBLIC);
    let endpoint = "https://push.example.org/subscription/e2e";
    let (status, subscribed) = call(
        &app,
        "POST",
        "/api/v1/push/web/subscribe",
        Some(&athlete),
        Some(json!({
            "endpoint": endpoint,
            "keys": {"p256dh": SUB_P256DH, "auth": SUB_AUTH},
            "user_agent": "E2E"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{subscribed}");
    let (status, push_config) =
        call(&app, "GET", "/api/v1/push/web/config", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{push_config}");
    assert_eq!(push_config["subscriptions"], 1);
    // Cudze konto nie widzi subskrypcji zawodnika.
    let (status, admin_push) =
        call(&app, "GET", "/api/v1/push/web/config", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{admin_push}");
    assert_eq!(admin_push["subscriptions"], 0);

    // Powiadomienie personalne: przypomnienie trenera trafia do skrzynki
    // zawodnika (push web próbuje wyjść na endpoint testowy i nie blokuje).
    let (status, reminder) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&admin),
        Some(json!({
            "athlete_id": athlete_id,
            "title": "E2E przypomnienie",
            "body": "Uzupełnij dziennik po treningu"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reminder}");
    let (status, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert!(
        notes["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["title"] == "E2E przypomnienie"),
        "{notes}"
    );

    // Zawody: publikacja, zgłoszenie, potwierdzenie zawodnika.
    let (status, created_event) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&admin),
        Some(json!({
            "name": "Zawody E2E",
            "kind": "competition",
            "starts_at": "2027-06-12T08:00:00Z",
            "location": "Ruda Śląska",
            "status": "published",
            "visibility": "all"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created_event}");
    let event_id = created_event["event"]["id"].as_str().unwrap().to_string();
    let (status, added) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/entries"),
        Some(&admin),
        Some(json!({"athlete_ids": [athlete_id], "status": "registered", "weight_category": "65"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{added}");
    let (status, confirmed) = call(
        &app,
        "POST",
        &format!("/api/v1/events/{event_id}/confirm"),
        Some(&athlete),
        Some(json!({"present": true, "declared_snatch_kg": 80.0, "declared_clean_and_jerk_kg": 95.0})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{confirmed}");
    assert_eq!(confirmed["entry"]["status"], "confirmed", "{confirmed}");

    // Crash reporting: raport bez logowania, deduplikacja, lista admina.
    for _ in 0..2 {
        let (status, crash) = call(
            &app,
            "POST",
            "/api/v1/crash-reports",
            None,
            Some(json!({
                "app": "athlete",
                "app_version": "0.9.0",
                "version_code": 29,
                "platform": "Android 15",
                "message": "E2E NullPointerException",
                "stack": "at pl.cksslavia.E2E.test(E2E.kt:1)"
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{crash}");
    }
    let (status, crashes) = call(&app, "GET", "/api/v1/admin/crashes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{crashes}");
    let crash = &crashes["crashes"][0];
    assert_eq!(crash["occurrences"], 2, "{crashes}");
    assert_eq!(crash["resolved"], false);
    let crash_id = crash["id"].as_str().unwrap().to_string();
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/crashes/{crash_id}"),
        Some(&admin),
        Some(json!({"resolved": true})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    // Zawodnik nie ma dostępu do panelu platformy.
    let (status, denied) = call(&app, "GET", "/api/v1/admin/crashes", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{denied}");

    // Raport backupu na token + status systemu i logi dla admina.
    let (status, denied) = call(
        &app,
        "POST",
        "/api/v1/system/backup-report",
        None,
        Some(json!({"status": "ok"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNAUTHORIZED, "{denied}");
    let (status, reported) = call_headers(
        &app,
        "POST",
        "/api/v1/system/backup-report",
        None,
        Some(json!({
            "status": "ok",
            "destination": "s3://test-bucket",
            "object_key": "slavsztanga/e2e.dump.gz",
            "size_bytes": 12345
        })),
        &[("x-report-token", "backup-test-token")],
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reported}");
    let (status, system) = call(&app, "GET", "/api/v1/admin/system", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{system}");
    assert_eq!(system["web_push_configured"], true, "{system}");
    assert_eq!(system["backups"][0]["status"], "ok", "{system}");
    assert_eq!(system["open_crashes"], 0, "{system}");
    let (status, logs) = call(
        &app,
        "GET",
        "/api/v1/admin/logs?level=info",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{logs}");
    assert!(
        logs["logs"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["target"] == "backup"),
        "{logs}"
    );

    // Wypisanie subskrypcji Web Push.
    let (status, removed) = call(
        &app,
        "POST",
        "/api/v1/push/web/unsubscribe",
        Some(&athlete),
        Some(json!({"endpoint": endpoint})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{removed}");
    assert_eq!(removed["removed"], 1);

    let _ = std::fs::remove_dir_all(&dir);
}
