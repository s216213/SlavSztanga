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

/// Etap A: miejsce treningu i sesje — przypisanie pozaklubowe, szablon
/// tygodnia na N tygodni z anty-duplikatem i jednym powiadomieniem,
/// własny trening zawodnika do potwierdzenia, obecność per sesja
/// (dwie sesje jednego dnia) i statystyki frekwencji/objętości wg miejsca.
#[tokio::test]
async fn e2e_sessions_locations_template_and_confirmation() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-e2e-a-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("e2e.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");

    let (_, session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "admin", "password": "Admin12345x"})),
    )
    .await;
    let admin = token_of(&session);
    let (_, athlete_session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "test-zawodnik", "password": "Test12345x"})),
    )
    .await;
    let athlete = token_of(&athlete_session);
    let athlete_id = athlete_session["user"]["id"].as_str().unwrap().to_string();

    let today = slavsztanga::rules::warsaw_now().date_naive();
    let today_s = today.format("%Y-%m-%d").to_string();
    // Poniedziałek bieżącego tygodnia (szablon wymaga poniedziałku).
    let monday = today
        - chrono::Duration::days(i64::from(
            chrono::Datelike::weekday(&today).num_days_from_monday(),
        ));
    let monday_s = monday.format("%Y-%m-%d").to_string();

    let (_, exercises) = call(&app, "GET", "/api/v1/exercises", Some(&admin), None).await;
    let snatch = exercises
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["name"] == "Rwanie")
        .expect("Rwanie")["id"]
        .as_str()
        .unwrap()
        .to_string();

    // Plan klubowy na dziś + plan siłowni publicznej na dziś (dwie sesje dnia).
    let mut plan_ids = Vec::new();
    for name in ["E2E klub", "E2E siłownia"] {
        let (_, plan) = call(
            &app,
            "POST",
            "/api/v1/plans",
            Some(&admin),
            Some(json!({"name": name, "kind": "day"})),
        )
        .await;
        let plan_id = plan["id"].as_str().unwrap().to_string();
        let (status, _) = call(
            &app,
            "PUT",
            &format!("/api/v1/plans/{plan_id}/items"),
            Some(&admin),
            Some(json!({"items": [
                {"exercise_id": snatch, "sets": 3, "reps": 2, "load_type": "kg", "load_value": 60}
            ]})),
        )
        .await;
        assert_eq!(status, StatusCode::OK);
        plan_ids.push(plan_id);
    }
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{}/assign", plan_ids[0]),
        Some(&admin),
        Some(json!({
            "date": today_s, "athlete_ids": [athlete_id],
            "location_type": "club", "session_type": "club", "starts_at_time": "15:00"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");
    assert_eq!(assigned["assigned"], 1);
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{}/assign", plan_ids[1]),
        Some(&admin),
        Some(json!({
            "date": today_s, "athlete_ids": [athlete_id],
            "location_type": "public_gym", "location_name": "FitPark",
            "session_type": "additional", "starts_at_time": "19:30"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");

    // Grafik dnia: obie sesje z badge miejsca/godziny, posortowane po godzinie.
    let (status, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today_s}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    let sessions = schedule["sessions"].as_array().unwrap();
    assert_eq!(sessions.len(), 2, "{schedule}");
    assert_eq!(sessions[0]["location_type"], "club");
    assert_eq!(sessions[0]["starts_at_time"], "15:00");
    assert_eq!(sessions[1]["location_type"], "public_gym");
    assert_eq!(sessions[1]["location_label"], "Siłownia publiczna");
    assert_eq!(sessions[1]["location_name"], "FitPark");
    let club_assignment = sessions[0]["assignment_id"].as_str().unwrap().to_string();
    let gym_assignment = sessions[1]["assignment_id"].as_str().unwrap().to_string();

    // Szablon tygodnia: pon klub + pon siłownia + śr klub, na 4 tygodnie.
    let (status, template) = call(
        &app,
        "POST",
        "/api/v1/week-templates",
        Some(&admin),
        Some(json!({
            "name": "E2E tydzień 3+3",
            "days": [
                {"weekday": 1, "plan_id": plan_ids[0], "location_type": "club",
                 "session_type": "club", "starts_at_time": "15:00"},
                {"weekday": 1, "plan_id": plan_ids[1], "location_type": "public_gym",
                 "location_name": "FitPark", "session_type": "additional",
                 "starts_at_time": "19:30"},
                {"weekday": 3, "plan_id": plan_ids[0], "location_type": "club",
                 "session_type": "club", "starts_at_time": "15:00"}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{template}");
    let template_id = template["id"].as_str().unwrap().to_string();

    // Podgląd dat: 4 tygodnie × 3 sesje.
    let (status, preview) = call(
        &app,
        "POST",
        &format!("/api/v1/week-templates/{template_id}/preview"),
        Some(&admin),
        Some(json!({"week_start": monday_s, "weeks": 4})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{preview}");
    assert_eq!(preview["total_sessions"], 12, "{preview}");
    assert_eq!(preview["sessions"][0]["date"], monday_s, "{preview}");

    // Przypisanie na 4 tygodnie: 12 sesji, jedno powiadomienie zbiorcze.
    let (status, applied) = call(
        &app,
        "POST",
        &format!("/api/v1/week-templates/{template_id}/assign"),
        Some(&admin),
        Some(json!({"week_start": monday_s, "weeks": 4, "athlete_ids": [athlete_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{applied}");
    assert_eq!(applied["assigned"], 12, "{applied}");
    assert_eq!(applied["skipped_weeks"], 0, "{applied}");

    // Anty-duplikat: ponowne przypisanie tego samego zakresu nic nie dodaje.
    let (status, applied) = call(
        &app,
        "POST",
        &format!("/api/v1/week-templates/{template_id}/assign"),
        Some(&admin),
        Some(json!({"week_start": monday_s, "weeks": 4, "athlete_ids": [athlete_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{applied}");
    assert_eq!(applied["assigned"], 0, "{applied}");
    assert_eq!(applied["skipped_weeks"], 4, "{applied}");

    let (_, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    let bulk = notes["notifications"]
        .as_array()
        .unwrap()
        .iter()
        .filter(|row| row["title"] == "Nowy plan treningowy")
        .count();
    assert_eq!(bulk, 1, "{notes}");

    // Własny trening zawodnika poza klubem → pending + powiadomienie trenera.
    let (status, own) = call(
        &app,
        "POST",
        "/api/v1/sessions/own",
        Some(&athlete),
        Some(json!({
            "date": today_s,
            "title": "E2E własny trening",
            "location_type": "home",
            "session_type": "own",
            "starts_at_time": "07:00",
            "items": [{"exercise_id": snatch, "sets": 2, "reps": 3,
                       "load_type": "kg", "load_value": 40}]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{own}");
    assert_eq!(own["confirmation_status"], "pending", "{own}");
    let own_assignment = own["assignment_id"].as_str().unwrap().to_string();

    let (status, pending) = call(&app, "GET", "/api/v1/sessions/pending", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{pending}");
    assert!(
        pending["sessions"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["assignment_id"] == own_assignment),
        "{pending}"
    );

    // Trener potwierdza; zawodnik dostaje powiadomienie personalne.
    let (status, confirmed) = call(
        &app,
        "PATCH",
        &format!("/api/v1/assignments/{own_assignment}/confirm"),
        Some(&admin),
        Some(json!({"status": "confirmed"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{confirmed}");
    let (_, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert!(
        notes["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["title"] == "Sesja potwierdzona"),
        "{notes}"
    );

    // Lista sesji z filtrem miejsca.
    let (status, gym_sessions) = call(
        &app,
        "GET",
        &format!(
            "/api/v1/sessions?from={monday_s}&to={}&location_type=public_gym&athlete_id={athlete_id}",
            (monday + chrono::Duration::days(27)).format("%Y-%m-%d")
        ),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{gym_sessions}");
    assert!(
        gym_sessions["sessions"]
            .as_array()
            .unwrap()
            .iter()
            .all(|row| row["location_type"] == "public_gym"),
        "{gym_sessions}"
    );
    assert!(
        gym_sessions["sessions"].as_array().unwrap().len() >= 4,
        "{gym_sessions}"
    );

    // Wpis dziennika dla sesji siłowni: snapshot miejsca z przypisania.
    let (status, log) = call(
        &app,
        "POST",
        "/api/v1/logs",
        Some(&athlete),
        Some(json!({
            "date": today_s,
            "assignment_id": gym_assignment,
            "sets": [{"exercise_id": snatch, "set_index": 1, "reps": 2, "weight_kg": 60}]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{log}");
    assert_eq!(log["log"]["location_type"], "public_gym", "{log}");
    assert_eq!(log["log"]["location_name"], "FitPark", "{log}");

    // Obecność per sesja: klub obecny, siłownia nieobecna — ten sam dzień.
    let (status, marked) = call(
        &app,
        "PUT",
        "/api/v1/attendance",
        Some(&admin),
        Some(json!({
            "date": today_s,
            "marks": [
                {"athlete_id": athlete_id, "assignment_id": club_assignment, "present": true},
                {"athlete_id": athlete_id, "assignment_id": gym_assignment, "present": false}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{marked}");
    let (status, mine) = call(&app, "GET", "/api/v1/attendance/me", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{mine}");
    let marks = mine["marks"].as_array().unwrap();
    assert_eq!(marks.len(), 2, "{mine}");
    assert!(
        marks
            .iter()
            .any(|row| row["location_type"] == "club" && row["present"] == true),
        "{mine}"
    );
    assert!(
        marks
            .iter()
            .any(|row| row["location_type"] == "public_gym" && row["present"] == false),
        "{mine}"
    );

    // Statystyki wg miejsca: objętość siłowni 2×60=120 kg, frekwencja osobno.
    let (status, stats) = call(
        &app,
        "GET",
        &format!("/api/v1/stats/by-location?from={monday_s}&to={today_s}&athlete_id={athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{stats}");
    let by_location = stats["by_location"].as_array().unwrap();
    let gym = by_location
        .iter()
        .find(|row| row["location_type"] == "public_gym")
        .expect("siłownia");
    assert_eq!(gym["volume_kg"], 120.0, "{stats}");
    assert_eq!(gym["attendance_present"], 0, "{stats}");
    let club = by_location
        .iter()
        .find(|row| row["location_type"] == "club")
        .expect("klub");
    assert_eq!(club["attendance_present"], 1, "{stats}");
    assert!(
        club["planned_sessions"].as_i64().unwrap_or(0) >= 1,
        "{stats}"
    );

    let _ = std::fs::remove_dir_all(&dir);
}

/// Etap B: program 12 tygodni — bloki, progresja, generowanie kopii planów,
/// publikacja etapami, widoczność +14 dni, operacje zbiorcze i realizacja.
#[tokio::test]
async fn e2e_program_blocks_progression_visibility_and_bulk_ops() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-e2e-b-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("e2e.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");

    let (_, session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "admin", "password": "Admin12345x"})),
    )
    .await;
    let admin = token_of(&session);
    let (_, athlete_session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": "test-zawodnik", "password": "Test12345x"})),
    )
    .await;
    let athlete = token_of(&athlete_session);
    let athlete_id = athlete_session["user"]["id"].as_str().unwrap().to_string();

    let today = slavsztanga::rules::warsaw_now().date_naive();
    let monday = today
        - chrono::Duration::days(i64::from(
            chrono::Datelike::weekday(&today).num_days_from_monday(),
        ));
    let monday_s = monday.format("%Y-%m-%d").to_string();

    let (_, exercises) = call(&app, "GET", "/api/v1/exercises", Some(&admin), None).await;
    let snatch = exercises
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["name"] == "Rwanie")
        .expect("Rwanie")["id"]
        .as_str()
        .unwrap()
        .to_string();

    // Plan bazowy 70% + szablon pon klub / śr siłownia publiczna.
    let (_, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "E2E baza programu", "kind": "day"})),
    )
    .await;
    let plan_id = plan["id"].as_str().unwrap().to_string();
    let (status, _) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{plan_id}/items"),
        Some(&admin),
        Some(json!({"items": [
            {"exercise_id": snatch, "sets": 4, "reps": 2, "load_type": "percent",
             "load_value": 70, "percent_basis": "snatch"}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, template) = call(
        &app,
        "POST",
        "/api/v1/week-templates",
        Some(&admin),
        Some(json!({
            "name": "E2E szablon programu",
            "days": [
                {"weekday": 1, "plan_id": plan_id, "location_type": "club",
                 "session_type": "club", "starts_at_time": "15:00"},
                {"weekday": 3, "plan_id": plan_id, "location_type": "public_gym",
                 "location_name": "FitPark", "session_type": "additional",
                 "starts_at_time": "19:30"}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{template}");
    let template_id = template["id"].as_str().unwrap().to_string();

    // Program 12 tygodni z blokami i progresją tygodnia 2 (+2,5 pkt proc.).
    let (status, program) = call(
        &app,
        "POST",
        "/api/v1/programs",
        Some(&admin),
        Some(json!({
            "name": "E2E program 12 tygodni",
            "weeks": 12,
            "start_date": monday_s,
            "athlete_id": athlete_id,
            "template_id": template_id,
            "visibility": "14_days",
            "blocks": [
                {"kind": "accumulation", "start_week": 1, "end_week": 5, "goal": "Objętość"},
                {"kind": "intensification", "start_week": 6, "end_week": 10, "goal": "Ciężary"},
                {"kind": "deload", "start_week": 11, "end_week": 11},
                {"kind": "competition", "start_week": 12, "end_week": 12, "goal": "Start"}
            ],
            "week_rows": [
                {"week_no": 1, "goal": "Wejście", "percent_delta": 0},
                {"week_no": 2, "goal": "Progresja", "percent_delta": 2.5},
                {"week_no": 11, "deload_factor": 0.7, "sets_delta": -1},
                {"week_no": 12, "is_test": true, "percent_delta": 5}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{program}");
    let program_id = program["id"].as_str().unwrap().to_string();
    assert_eq!(program["blocks"].as_array().unwrap().len(), 4, "{program}");
    assert_eq!(
        program["week_rows"].as_array().unwrap().len(),
        12,
        "{program}"
    );
    let first_block = program["blocks"][0]["id"].as_str().unwrap().to_string();
    let last_block = program["blocks"][3]["id"].as_str().unwrap().to_string();

    // Generowanie bez publikacji: 12 tygodni × 2 sesje, anty-duplikat.
    let (status, generated) = call(
        &app,
        "POST",
        &format!("/api/v1/programs/{program_id}/generate"),
        Some(&admin),
        Some(json!({"publish": false})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{generated}");
    assert_eq!(generated["created"], 24, "{generated}");
    let (status, generated) = call(
        &app,
        "POST",
        &format!("/api/v1/programs/{program_id}/generate"),
        Some(&admin),
        Some(json!({"publish": false})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{generated}");
    assert_eq!(generated["created"], 0, "{generated}");
    assert_eq!(generated["skipped_weeks"], 12, "{generated}");

    // Przed publikacją zawodnik nie widzi sesji programu w grafiku.
    let week2_monday = (monday + chrono::Duration::days(7))
        .format("%Y-%m-%d")
        .to_string();
    let (_, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={week2_monday}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(
        schedule["sessions"].as_array().unwrap().len(),
        0,
        "{schedule}"
    );

    // Publikacja etapami: tylko pierwszy blok.
    let (status, published) = call(
        &app,
        "POST",
        &format!("/api/v1/programs/{program_id}/publish"),
        Some(&admin),
        Some(json!({"block_id": first_block})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{published}");

    // Tydzień 2 widoczny (+14 dni, blok opublikowany) z progresją 72,5%.
    let (status, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={week2_monday}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    let sessions = schedule["sessions"].as_array().unwrap();
    assert_eq!(sessions.len(), 1, "{schedule}");
    assert_eq!(sessions[0]["program_week_no"], 2, "{schedule}");
    assert_eq!(sessions[0]["items"][0]["load_value"], 72.5, "{schedule}");

    // Tydzień 8: blok nieopublikowany + poza +14 dni — ukryty.
    let week8_monday = (monday + chrono::Duration::days(49))
        .format("%Y-%m-%d")
        .to_string();
    let (_, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={week8_monday}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(
        schedule["sessions"].as_array().unwrap().len(),
        0,
        "{schedule}"
    );

    // Karta programu zawodnika: blok akumulacji, tydzień 1, sprawdzian za ~11 tyg.
    let (status, mine) = call(
        &app,
        "GET",
        "/api/v1/programs/me/current",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{mine}");
    assert_eq!(mine["program"]["current_week"], 1, "{mine}");
    assert_eq!(mine["program"]["block"]["kind"], "accumulation", "{mine}");
    assert!(
        mine["program"]["days_to_test"].as_i64().unwrap_or(0) > 60,
        "{mine}"
    );

    // Operacja zbiorcza: zmień miejsce sesji dodatkowych na inną siłownię.
    let (status, changed) = call(
        &app,
        "POST",
        &format!("/api/v1/programs/{program_id}/change-location"),
        Some(&admin),
        Some(json!({
            "session_type": "additional",
            "location_type": "public_gym",
            "location_name": "Siłownia Miejska"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{changed}");
    assert_eq!(changed["updated"], 12, "{changed}");

    // Operacja zbiorcza: przesuń tydzień 12 o tydzień później.
    let (status, shifted) = call(
        &app,
        "POST",
        &format!("/api/v1/programs/{program_id}/shift-week"),
        Some(&admin),
        Some(json!({"from_week": 12, "shift_weeks": 1})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{shifted}");
    assert_eq!(shifted["moved"], 2, "{shifted}");

    // Operacja zbiorcza: anuluj przyszły blok startowy.
    let (status, cancelled) = call(
        &app,
        "POST",
        &format!("/api/v1/programs/{program_id}/cancel-block"),
        Some(&admin),
        Some(json!({"block_id": last_block})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{cancelled}");
    assert_eq!(cancelled["archived"], 2, "{cancelled}");

    // Realizacja: zaplanowane po anulowaniu bloku 22, wykonane 0.
    let (status, realization) = call(
        &app,
        "GET",
        &format!("/api/v1/programs/{program_id}/realization"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{realization}");
    assert_eq!(realization["planned"], 22, "{realization}");
    assert_eq!(
        realization["week_rows"].as_array().unwrap().len(),
        12,
        "{realization}"
    );

    let _ = std::fs::remove_dir_all(&dir);
}
