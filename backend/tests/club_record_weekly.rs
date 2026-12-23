//! Rekord klubu wg Sinclaira i tygodniowe podsumowanie trenera (1.6.9):
//! ręczny rekord lidera klubu powiadamia członków klubu, słabszy wynik
//! nie, a podbicie rekordu patchem ogłasza nowego lidera. Endpoint
//! `/coach/weekly-summary` jest tylko dla staffu i zwraca własne
//! podsumowania (superadmin też tylko swoje), najnowsze 8.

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

fn club_record_bodies(notes: &Value) -> Vec<String> {
    notes["notifications"]
        .as_array()
        .map(|rows| {
            rows.iter()
                .filter(|row| row["kind"] == "club_record")
                .filter_map(|row| row["body"].as_str().map(str::to_string))
                .collect()
        })
        .unwrap_or_default()
}

#[tokio::test]
async fn club_record_notifications_and_weekly_summary_endpoint() {
    let dir =
        std::env::temp_dir().join(format!("slavsztanga-club-record-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("club-record.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (state, app) = slavsztanga::bootstrap(config).await.expect("start");

    let (admin, admin_id) = login_fresh(&app, "admin", "Admin12345x").await;
    let (status, athletes) = call(&app, "GET", "/api/v1/athletes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{athletes}");
    let athlete_of = |login: &str| {
        athletes
            .as_array()
            .expect("lista zawodników")
            .iter()
            .find(|row| row["login"] == login)
            .unwrap_or_else(|| panic!("brak zawodnika {login}: {athletes}"))
            .clone()
    };
    let athlete = athlete_of("test-zawodnik");
    let athlete_f = athlete_of("test-zawodniczka");
    let athlete_id = athlete["user_id"].as_str().unwrap().to_string();
    let athlete_f_id = athlete_f["user_id"].as_str().unwrap().to_string();
    let coach_id = athlete["coach_id"].as_str().unwrap().to_string();

    // Masa ciała obu zawodników (do Sinclaira).
    for (id, kg) in [(&athlete_id, 65.0), (&athlete_f_id, 55.0)] {
        let (status, body) = call(
            &app,
            "POST",
            "/api/v1/body-weight",
            Some(&admin),
            Some(json!({"athlete_id": id, "weight_kg": kg, "recorded_on": "2026-12-20"})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
    }

    // Ręczne rekordy zawodnika: po podrzucie ma dwubój i prowadzi w klubie.
    for (lift, kg) in [("snatch", 80.0), ("clean_and_jerk", 100.0)] {
        let (status, body) = call(
            &app,
            "POST",
            "/api/v1/records",
            Some(&admin),
            Some(json!({
                "athlete_id": athlete_id, "lift": lift, "weight_kg": kg,
                "achieved_on": "2026-12-20"
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
        assert_eq!(body["is_pr"], true, "{body}");
    }
    let (status, notes) = call(&app, "GET", "/api/v1/notifications", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    let bodies = club_record_bodies(&notes);
    assert_eq!(bodies.len(), 1, "{notes}");
    assert!(bodies[0].contains("TEST Zawodnik"), "{bodies:?}");
    assert!(bodies[0].contains("pkt"), "{bodies:?}");

    // Słabszy Sinclair zawodniczki nie ogłasza rekordu klubu.
    for (lift, kg) in [("snatch", 60.0), ("clean_and_jerk", 80.0)] {
        let (status, body) = call(
            &app,
            "POST",
            "/api/v1/records",
            Some(&admin),
            Some(json!({
                "athlete_id": athlete_f_id, "lift": lift, "weight_kg": kg,
                "achieved_on": "2026-12-20"
            })),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{body}");
    }
    let (_, notes) = call(&app, "GET", "/api/v1/notifications", Some(&admin), None).await;
    assert_eq!(club_record_bodies(&notes).len(), 1, "{notes}");

    // Patch rwania zawodniczki w górę: nowy lider klubu, drugie ogłoszenie.
    let (status, records) = call(
        &app,
        "GET",
        &format!("/api/v1/records?athlete_id={athlete_f_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{records}");
    let snatch_id = records["history"]
        .as_array()
        .expect("historia")
        .iter()
        .find(|row| row["lift"] == "snatch")
        .expect("rwanie w historii")["id"]
        .as_str()
        .unwrap()
        .to_string();
    let (status, body) = call(
        &app,
        "PATCH",
        &format!("/api/v1/records/{snatch_id}"),
        Some(&admin),
        Some(json!({"weight_kg": 120.0})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    let (_, notes) = call(&app, "GET", "/api/v1/notifications", Some(&admin), None).await;
    let bodies = club_record_bodies(&notes);
    assert_eq!(bodies.len(), 2, "{notes}");
    assert!(
        bodies.iter().any(|body| body.contains("TEST Zawodniczka")),
        "{bodies:?}"
    );

    // Podsumowania tygodniowe: 9 dla superadmina, 1 dla trenera TEST.
    let slavsztanga::state::Db::Sqlite(pool) = &state.pool else {
        panic!("test działa na SQLite");
    };
    let admin_uuid: uuid::Uuid = admin_id.parse().expect("id admina");
    let coach_uuid: uuid::Uuid = coach_id.parse().expect("id trenera");
    for week_start in [
        "2026-10-12",
        "2026-10-19",
        "2026-10-26",
        "2026-11-02",
        "2026-11-09",
        "2026-11-16",
        "2026-11-23",
        "2026-11-30",
        "2026-12-07",
    ] {
        sqlx::query(
            "insert into weekly_summaries (coach_id, week_start, summary) values (?1, ?2, ?3)",
        )
        .bind(admin_uuid)
        .bind(week_start)
        .bind(format!("Podsumowanie {week_start}"))
        .execute(pool)
        .await
        .expect("podsumowanie admina");
    }
    sqlx::query("insert into weekly_summaries (coach_id, week_start, summary) values (?1, ?2, ?3)")
        .bind(coach_uuid)
        .bind("2026-12-14")
        .bind("Podsumowanie trenera TEST")
        .execute(pool)
        .await
        .expect("podsumowanie trenera");

    // Superadmin widzi tylko swoje, najnowsze 8, od najnowszego.
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/weekly-summary",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    let summaries = body["summaries"].as_array().expect("summaries");
    assert_eq!(summaries.len(), 8, "{body}");
    assert_eq!(summaries[0]["week_start"], "2026-12-07", "{body}");
    assert_eq!(summaries[7]["week_start"], "2026-10-19", "{body}");
    assert!(summaries[0]["summary"].as_str().is_some(), "{body}");
    assert!(summaries[0]["created_at"].as_str().is_some(), "{body}");

    // Trener widzi swoje podsumowanie.
    let (coach, _) = login_fresh(&app, "test-trener", "Test12345x").await;
    let (status, body) = call(
        &app,
        "GET",
        "/api/v1/coach/weekly-summary",
        Some(&coach),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{body}");
    let summaries = body["summaries"].as_array().expect("summaries");
    assert_eq!(summaries.len(), 1, "{body}");
    assert_eq!(summaries[0]["week_start"], "2026-12-14", "{body}");
    assert_eq!(
        summaries[0]["summary"], "Podsumowanie trenera TEST",
        "{body}"
    );

    // Zawodnik nie ma dostępu (staff only).
    let (athlete_token, _) = login_fresh(&app, "test-zawodnik", "Test12345x").await;
    let (status, _) = call(
        &app,
        "GET",
        "/api/v1/coach/weekly-summary",
        Some(&athlete_token),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN);
}
