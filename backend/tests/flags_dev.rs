//! Flagi funkcji + Dev tools (migracja 024): publiczne GET /flags,
//! PATCH superadmina z walidacją i audytem, tryb konserwacji,
//! anty-spam z flag, symulacja daty, ręczne zadania, inspekcja konta,
//! podgląd powiadomień/wyciszeń, filtry logów i reset TEST (staging).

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
async fn flags_maintenance_and_dev_tools() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-flags-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("flags.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;
    let athlete = login(&app, "test-zawodnik", "Test12345x").await;
    let coach = login(&app, "test-trener", "Test12345x").await;

    // GET /flags publiczne, domyślne z migracji 024.
    let (status, flags) = call(&app, "GET", "/api/v1/flags", None, None).await;
    assert_eq!(status, StatusCode::OK, "{flags}");
    assert_eq!(flags["flags"]["glass_default"], false);
    assert_eq!(flags["flags"]["new_look"], true);
    assert_eq!(flags["flags"]["plan_tomorrow_hour"], 18);
    assert_eq!(flags["flags"]["auto_absence_delay_hours"], 3);
    assert_eq!(flags["flags"]["maintenance_mode"], false);
    assert_eq!(flags["flags"]["maintenance_message"], "");
    assert_eq!(flags["flags"]["antispam_question"], 5);
    assert_eq!(flags["flags"].as_object().expect("mapa").len(), 26);
    assert_eq!(flags["flags"]["rest_timer_background"], true);

    // PATCH tylko superadmin; walidacja kluczy/typów/zakresów.
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&coach),
        Some(json!({"flags": {"new_look": false}})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);
    for payload in [
        json!({"flags": {"nie_ma": true}}),
        json!({"flags": {"new_look": "tak"}}),
        json!({"flags": {"plan_tomorrow_hour": 24}}),
        json!({"flags": {"antispam_question": -1}}),
        json!({"flags": {}}),
    ] {
        let (status, rejected) = call(
            &app,
            "PATCH",
            "/api/v1/admin/flags",
            Some(&admin),
            Some(payload),
        )
        .await;
        assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{rejected}");
    }
    let (status, patched) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {"new_look": false, "antispam_question": 1}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["flags"]["new_look"], false);
    let (status, admin_flags) = call(&app, "GET", "/api/v1/admin/flags", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{admin_flags}");
    assert_eq!(
        admin_flags["definitions"].as_array().expect("defs").len(),
        26
    );
    // Audyt zmiany flag.
    let (status, audit) = call(&app, "GET", "/api/v1/admin/audit", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{audit}");
    assert!(
        audit["entries"]
            .as_array()
            .expect("entries")
            .iter()
            .any(|row| row["entity"] == "feature_flags"
                && row["details"]["changes"]["new_look"]["to"] == false),
        "{audit}"
    );

    // Anty-spam z flagi: limit pytań = 1 dziennie.
    let (status, sent) = call(
        &app,
        "POST",
        "/api/v1/messages/question",
        Some(&athlete),
        Some(json!({"body": "Pierwsze pytanie"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{sent}");
    let (status, limited) = call(
        &app,
        "POST",
        "/api/v1/messages/question",
        Some(&athlete),
        Some(json!({"body": "Drugie pytanie"})),
    )
    .await;
    assert_eq!(status, StatusCode::TOO_MANY_REQUESTS, "{limited}");

    // Dev tools: system, logi z filtrem, powiadomienia, wyciszenia,
    // inspekcja konta bez tokenów.
    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let athlete_id = athletes
        .as_array()
        .expect("athletes")
        .iter()
        .find(|row| row["login"] == "test-zawodnik")
        .expect("zawodnik")["user_id"]
        .as_str()
        .expect("id")
        .to_string();
    let (status, system) = call(&app, "GET", "/api/v1/admin/system", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{system}");
    assert_eq!(system["db"], "ok");
    assert!(system["counts"]["users"].as_i64().unwrap_or(0) >= 3);
    assert!(system["counts"]["clubs"].as_i64().unwrap_or(0) >= 1);
    assert_eq!(system["maintenance_mode"], false);
    let (status, logs) = call(
        &app,
        "GET",
        "/api/v1/admin/logs?level=info&q=start",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{logs}");
    let (status, bad_logs) = call(
        &app,
        "GET",
        "/api/v1/admin/logs?level=debug",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{bad_logs}");
    let (status, crashes) = call(
        &app,
        "GET",
        "/api/v1/admin/crashes?app=athlete&q=brak",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{crashes}");
    let (status, notes) = call(
        &app,
        "GET",
        "/api/v1/admin/dev/notifications?kind=question&audience=coach",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert!(
        notes["notifications"]
            .as_array()
            .expect("notes")
            .iter()
            .any(|row| row["kind"] == "question"),
        "{notes}"
    );
    let (status, mutes) = call(&app, "GET", "/api/v1/admin/dev/mutes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{mutes}");
    assert!(mutes["hidden_accounts"].is_array());
    let (status, inspect) = call(
        &app,
        "GET",
        &format!("/api/v1/admin/dev/accounts/{athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{inspect}");
    assert_eq!(inspect["user"]["login"], "test-zawodnik");
    assert!(!inspect["sessions"].as_array().expect("sesje").is_empty());
    let inspect_text = inspect.to_string();
    assert!(!inspect_text.contains("token_hash"), "{inspect}");
    assert!(!inspect_text.contains("password_hash"), "{inspect}");
    // Dev tools tylko superadmin.
    let (status, _) = call(&app, "GET", "/api/v1/admin/dev/mutes", Some(&coach), None).await;
    assert_eq!(status, StatusCode::FORBIDDEN);

    // Symulacja daty + ręczne zadania z wynikiem.
    let (status, clock) = call(
        &app,
        "PUT",
        "/api/v1/admin/dev/clock",
        Some(&admin),
        Some(json!({"offset_seconds": 7 * 24 * 3600})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{clock}");
    assert_eq!(clock["simulated"], true);
    for job in [
        "auto-absence",
        "archive-purge",
        "weekly-summary",
        "weigh-in-reminders",
        "backup",
    ] {
        let (status, run) = call(
            &app,
            "POST",
            &format!("/api/v1/admin/dev/jobs/{job}"),
            Some(&admin),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{job}: {run}");
        assert_eq!(run["simulated"], true, "{run}");
        assert!(run["result"].is_object(), "{run}");
    }
    let (status, _) = call(
        &app,
        "POST",
        "/api/v1/admin/dev/jobs/nie-ma",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND);
    let (status, cleared) = call(
        &app,
        "DELETE",
        "/api/v1/admin/dev/clock",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{cleared}");
    assert_eq!(cleared["simulated"], false);

    // Eksport zawiera flagi/starty/ważenia i nie wywraca się na
    // auto-nieobecności (marked_by null).
    let (status, export) = call(&app, "GET", "/api/v1/admin/export", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "eksport");
    assert_eq!(export["feature_flags"]["new_look"], false);
    assert!(export["athlete_starts"].is_array());
    assert!(export["weigh_ins"].is_array());

    // Reset TEST na staging działa.
    let (status, reset) = call(
        &app,
        "POST",
        "/api/v1/admin/dev/reset-test",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reset}");
    assert_eq!(reset["environment"], "staging");

    // Import katalogu (istniejący endpoint) działa.
    let (status, imported) = call(
        &app,
        "POST",
        "/api/v1/admin/import",
        Some(&admin),
        Some(json!({"exercises": [
            {"name": "TEST ćwiczenie importu", "category": "akcesoria"}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{imported}");
    assert_eq!(imported["imported"], 1);

    // Test push: zła rola = 422 walidacji; dobra rola dochodzi do
    // sprawdzenia FCM (w teście nieskonfigurowane = 422 z komunikatem).
    let (status, bad_role) = call(
        &app,
        "POST",
        "/api/v1/admin/notifications/test",
        Some(&admin),
        Some(json!({"user_id": athlete_id, "role": "admin"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{bad_role}");
    let (status, no_fcm) = call(
        &app,
        "POST",
        "/api/v1/admin/notifications/test",
        Some(&admin),
        Some(json!({"user_id": athlete_id, "role": "coach"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{no_fcm}");
    assert!(
        no_fcm["error"]
            .as_str()
            .unwrap_or_default()
            .contains("push"),
        "{no_fcm}"
    );

    // Wyłączone flagi ticków: zadania raportują enabled=false.
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {"auto_absence": false, "weekly_summary": false}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    for job in ["auto-absence", "weekly-summary"] {
        let (status, run) = call(
            &app,
            "POST",
            &format!("/api/v1/admin/dev/jobs/{job}"),
            Some(&admin),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{job}: {run}");
        assert_eq!(run["result"]["enabled"], false, "{run}");
    }
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {"auto_absence": true, "weekly_summary": true}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);

    // Tryb konserwacji: zwykły użytkownik 503, superadmin i flagi działają.
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin),
        Some(json!({"flags": {
            "maintenance_mode": true,
            "maintenance_message": "Przerwa techniczna TEST"
        }})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, blocked) = call(&app, "GET", "/api/v1/me", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::SERVICE_UNAVAILABLE, "{blocked}");
    assert_eq!(blocked["code"], "maintenance_mode");
    assert_eq!(blocked["error"], "Przerwa techniczna TEST");
    let (status, flags) = call(&app, "GET", "/api/v1/flags", None, None).await;
    assert_eq!(status, StatusCode::OK, "{flags}");
    assert_eq!(flags["flags"]["maintenance_mode"], true);
    let (status, health) = call(&app, "GET", "/health", None, None).await;
    assert_eq!(status, StatusCode::OK, "{health}");
    let (status, me) = call(&app, "GET", "/api/v1/me", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{me}");
    // Logowanie zwykłego konta odrzucone, superadmina działa.
    let (status, login_blocked) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "test-zawodnik", "password": "Test12345x"})),
    )
    .await;
    assert_eq!(status, StatusCode::SERVICE_UNAVAILABLE, "{login_blocked}");
    let admin2 = login(&app, "admin", "Admin12345x").await;
    let (status, _) = call(
        &app,
        "PATCH",
        "/api/v1/admin/flags",
        Some(&admin2),
        Some(json!({"flags": {"maintenance_mode": false}})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, me) = call(&app, "GET", "/api/v1/me", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{me}");
}

#[tokio::test]
async fn reset_test_forbidden_on_production() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-prod-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("prod.sqlite");
    let mut config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    config.environment = "production".into();
    config.seed_test_data = false;
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;
    for uri in ["/api/v1/admin/dev/reset-test", "/api/v1/admin/cleanup-test"] {
        let (status, rejected) = call(&app, "POST", uri, Some(&admin), None).await;
        assert_eq!(status, StatusCode::FORBIDDEN, "{uri}: {rejected}");
    }
}
