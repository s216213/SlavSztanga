//! Automatyczne nieobecności (migracja 022): CRUD harmonogramu
//! z walidacją, tick 3 h po końcu sesji oznacza tylko brakujących
//! (bez obecności i dziennika), edycja zdejmuje auto, powiadomienie
//! zbiorcze raz na sesję (dedup).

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

async fn create_athlete(app: &axum::Router, admin: &str, login: &str, name: &str) -> String {
    let (status, created) = call(
        app,
        "POST",
        "/api/v1/athletes",
        Some(admin),
        Some(json!({
            "login": login,
            "display_name": name,
            "sex": "male",
            "weight_category": "85",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    created["user"]["id"]
        .as_str()
        .expect("id zawodnika")
        .to_string()
}

fn mark<'a>(body: &'a Value, athlete_id: &str) -> &'a Value {
    body["marks"]
        .as_array()
        .expect("marks")
        .iter()
        .find(|row| row["athlete_id"] == athlete_id)
        .unwrap_or_else(|| panic!("brak oznaczenia {athlete_id}: {body}"))
}

#[tokio::test]
async fn schedule_crud_and_auto_absence_tick() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-auto-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("auto.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;

    let (status, clubs) = call(&app, "GET", "/api/v1/clubs", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{clubs}");
    let club_id = clubs["clubs"][0]["id"]
        .as_str()
        .expect("id klubu")
        .to_string();

    // Walidacja po polsku: dzień, godziny, koniec > start.
    for payload in [
        json!({"club_id": club_id, "weekday": 8, "start_time": "15:00", "end_time": "18:00"}),
        json!({"club_id": club_id, "weekday": 1, "start_time": "18:00", "end_time": "15:00"}),
        json!({"club_id": club_id, "weekday": 1, "start_time": "15", "end_time": "18:00"}),
        json!({"club_id": club_id, "weekday": 1, "start_time": "15:00", "end_time": "15:00"}),
    ] {
        let (status, rejected) = call(
            &app,
            "POST",
            "/api/v1/training-schedule",
            Some(&admin),
            Some(payload),
        )
        .await;
        assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{rejected}");
    }
    // Zwykły trener klubu widzi listę, ale nie tworzy wpisów.
    let coach = login(&app, "test-trener", "Test12345x").await;
    let (status, forbidden) = call(
        &app,
        "POST",
        "/api/v1/training-schedule",
        Some(&coach),
        Some(json!({"club_id": club_id, "weekday": 1, "start_time": "15:00", "end_time": "18:00"})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{forbidden}");

    // Poniedziałek 15:00–18:00 dla całego klubu.
    let (status, schedule) = call(
        &app,
        "POST",
        "/api/v1/training-schedule",
        Some(&admin),
        Some(json!({"club_id": club_id, "weekday": 1, "start_time": "15:00", "end_time": "18:00"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    assert_eq!(schedule["group_id"], Value::Null, "{schedule}");
    assert_eq!(schedule["active"], true, "{schedule}");
    let schedule_id = schedule["id"]
        .as_str()
        .expect("id harmonogramu")
        .to_string();
    let (status, list) = call(
        &app,
        "GET",
        &format!("/api/v1/training-schedule?club_id={club_id}"),
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert_eq!(list["schedule"].as_array().expect("schedule").len(), 1);

    // Trzej zawodnicy: brakujący, obecny, z dziennikiem.
    let missing = create_athlete(&app, &admin, "test-auto-brak", "TEST Brakujący").await;

    // Zawodnik widzi własny harmonogram na ekranie Dziś (tylko aktywne
    // wpisy swojego klubu/grupy), bez dostępu do listy personelu.
    let (status, reset) = call(
        &app,
        "POST",
        &format!("/api/v1/athletes/{missing}/reset-password"),
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reset}");
    let athlete = login(
        &app,
        "test-auto-brak",
        reset["temporary_password"]
            .as_str()
            .expect("hasło tymczasowe"),
    )
    .await;
    let (status, mine) = call(
        &app,
        "GET",
        "/api/v1/training-schedule/mine",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{mine}");
    assert_eq!(
        mine["schedule"].as_array().expect("schedule").len(),
        1,
        "{mine}"
    );
    assert_eq!(mine["schedule"][0]["weekday"], 1, "{mine}");
    assert_eq!(mine["schedule"][0]["start_time"], "15:00", "{mine}");
    assert!(mine["schedule"][0]["club_name"].is_string(), "{mine}");
    let (status, staff_list) = call(
        &app,
        "GET",
        "/api/v1/training-schedule",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{staff_list}");
    let present = create_athlete(&app, &admin, "test-auto-obecny", "TEST Obecny").await;
    let logged = create_athlete(&app, &admin, "test-auto-dziennik", "TEST Dziennik").await;
    // 2026-12-21 to poniedziałek.
    let date = "2026-12-21";
    let (status, marked) = call(
        &app,
        "PUT",
        "/api/v1/attendance",
        Some(&admin),
        Some(json!({"date": date, "marks": [{"athlete_id": present, "present": true}]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{marked}");
    let (status, log) = call(
        &app,
        "POST",
        "/api/v1/logs",
        Some(&admin),
        Some(json!({"athlete_id": logged, "date": date, "sets": []})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{log}");

    // Przed końcem + 3 h tick nic nie oznacza.
    slavsztanga::routes::schedule::auto_absence_tick_at(
        &state,
        slavsztanga::rules::at_warsaw(2026, 12, 21, 20, 59),
    )
    .await
    .expect("tick przed czasem");
    let (status, attendance) = call(
        &app,
        "GET",
        &format!("/api/v1/attendance?date={date}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{attendance}");
    assert_eq!(mark(&attendance, &missing)["present"], Value::Null);

    // 21:00 = koniec 18:00 + 3 h: brakujący dostaje auto-nieobecność.
    slavsztanga::routes::schedule::auto_absence_tick_at(
        &state,
        slavsztanga::rules::at_warsaw(2026, 12, 21, 21, 0),
    )
    .await
    .expect("tick");
    let (status, attendance) = call(
        &app,
        "GET",
        &format!("/api/v1/attendance?date={date}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{attendance}");
    assert_eq!(mark(&attendance, &missing)["present"], false);
    assert_eq!(mark(&attendance, &missing)["auto"], true);
    assert_eq!(mark(&attendance, &present)["present"], true);
    assert_eq!(mark(&attendance, &present)["auto"], false);
    assert_eq!(mark(&attendance, &logged)["present"], Value::Null);

    // Dashboard niesie auto.
    let (status, dashboard) = call(
        &app,
        "GET",
        &format!("/api/v1/dashboard?date={date}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{dashboard}");
    let dash_row = dashboard["athletes"]
        .as_array()
        .expect("athletes")
        .iter()
        .find(|row| row["athlete_id"] == missing.as_str())
        .expect("wiersz dashboardu");
    assert_eq!(dash_row["auto"], true, "{dash_row}");

    // Powiadomienie zbiorcze raz na sesję (dedup przy drugim ticku).
    let count_auto_notifications = |body: &Value| {
        body["notifications"]
            .as_array()
            .expect("notifications")
            .iter()
            .filter(|row| row["kind"] == "auto_absence")
            .count()
    };
    let (status, notes) = call(
        &app,
        "GET",
        "/api/v1/notifications?audience=coach",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert_eq!(count_auto_notifications(&notes), 1, "{notes}");
    let note = notes["notifications"]
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["kind"] == "auto_absence")
        .expect("powiadomienie auto_absence");
    assert!(
        note["body"]
            .as_str()
            .is_some_and(|body| body.contains("TEST Brakujący") && body.contains("21.12.2026")),
        "{note}"
    );
    slavsztanga::routes::schedule::auto_absence_tick_at(
        &state,
        slavsztanga::rules::at_warsaw(2026, 12, 22, 10, 0),
    )
    .await
    .expect("tick dedup");
    let (status, notes) = call(
        &app,
        "GET",
        "/api/v1/notifications?audience=coach",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert_eq!(count_auto_notifications(&notes), 1, "{notes}");

    // Edycja trenera zdejmuje auto.
    let (status, edited) = call(
        &app,
        "PUT",
        "/api/v1/attendance",
        Some(&admin),
        Some(json!({"date": date, "marks": [{"athlete_id": missing, "present": true}]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{edited}");
    let (status, attendance) = call(
        &app,
        "GET",
        &format!("/api/v1/attendance?date={date}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{attendance}");
    assert_eq!(mark(&attendance, &missing)["present"], true);
    assert_eq!(mark(&attendance, &missing)["auto"], false);

    // PATCH + DELETE harmonogramu.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/training-schedule/{schedule_id}"),
        Some(&admin),
        Some(json!({"active": false})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["active"], false, "{patched}");
    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/training-schedule/{schedule_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    let (status, list) = call(&app, "GET", "/api/v1/training-schedule", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    assert_eq!(list["schedule"].as_array().expect("schedule").len(), 0);
}
