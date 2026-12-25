//! Archiwum samo usuwa po 30 dniach + POST /admin/archive/purge-all
//! (tylko superadmin): stare zarchiwizowane znikają, świeże
//! i aktywne zostają do purge-all.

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

async fn create_exercise(app: &axum::Router, admin: &str, name: &str) -> String {
    let (status, created) = call(
        app,
        "POST",
        "/api/v1/exercises",
        Some(admin),
        Some(json!({"name": name, "category": "akcesoria", "tag_ids": []})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    created["id"].as_str().expect("id ćwiczenia").to_string()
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
            "weight_category": "81",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    created["user"]["id"].as_str().expect("id").to_string()
}

#[tokio::test]
async fn archive_purge_old_and_purge_all() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-purge-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("purge.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;
    let coach = login(&app, "test-trener", "Test12345x").await;

    let old_exercise = create_exercise(&app, &admin, "TEST stare archiwum").await;
    let fresh_exercise = create_exercise(&app, &admin, "TEST świeże archiwum").await;
    let active_exercise = create_exercise(&app, &admin, "TEST aktywne ćwiczenie").await;
    for id in [&old_exercise, &fresh_exercise] {
        let (status, archived) = call(
            &app,
            "POST",
            &format!("/api/v1/exercises/{id}/archive"),
            Some(&admin),
            Some(json!({})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{archived}");
    }
    let (status, tag) = call(
        &app,
        "POST",
        "/api/v1/tags",
        Some(&admin),
        Some(json!({"name": "TEST stary tag"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{tag}");
    let old_tag = tag["id"].as_str().expect("id tagu").to_string();
    let (status, archived_tag) = call(
        &app,
        "DELETE",
        &format!("/api/v1/tags/{old_tag}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{archived_tag}");

    let old_user = create_athlete(&app, &admin, "test-purge-stary", "TEST Stary Purge").await;
    let fresh_user = create_athlete(&app, &admin, "test-purge-swiezy", "TEST Świeży Purge").await;
    for id in [&old_user, &fresh_user] {
        let (status, archived) = call(
            &app,
            "POST",
            &format!("/api/v1/admin/users/{id}/archive"),
            Some(&admin),
            Some(json!({})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{archived}");
    }

    // Cofnij archived_at starych pozycji o 31 dni.
    let slavsztanga::state::Db::Sqlite(pool) = &state.pool else {
        panic!("test działa na SQLite");
    };
    let old_stamp = (chrono::Utc::now() - chrono::Duration::days(31))
        .format("%Y-%m-%dT%H:%M:%S%.3fZ")
        .to_string();
    for (table, id) in [
        ("exercises", &old_exercise),
        ("tags", &old_tag),
        ("users", &old_user),
    ] {
        sqlx::query(&format!(
            "update {table} set archived_at = ?1 where id = ?2"
        ))
        .bind(&old_stamp)
        .bind(uuid::Uuid::parse_str(id).expect("uuid"))
        .execute(pool)
        .await
        .expect("cofnięcie archived_at");
    }

    // Tick dobowy: usuwa tylko >30 dni.
    let cutoff = chrono::Utc::now() - chrono::Duration::days(30);
    let purged = slavsztanga::routes::admin::purge_archived(&state, Some(cutoff), None, true)
        .await
        .expect("purge >30 dni");
    assert!(
        purged["deleted"]["exercise"].as_i64().unwrap_or(0) >= 1,
        "{purged}"
    );
    assert!(
        purged["deleted"]["tag"].as_i64().unwrap_or(0) >= 1,
        "{purged}"
    );
    assert!(
        purged["deleted"]["user"].as_i64().unwrap_or(0) >= 1,
        "{purged}"
    );

    let (status, gone) = call(
        &app,
        "GET",
        &format!("/api/v1/exercises/{old_exercise}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{gone}");
    for id in [&fresh_exercise, &active_exercise] {
        let (status, still) = call(
            &app,
            "GET",
            &format!("/api/v1/exercises/{id}"),
            Some(&admin),
            None,
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{still}");
    }
    let (status, users) = call(
        &app,
        "GET",
        "/api/v1/admin/users?q=test-purge&include_archived=true",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{users}");
    let logins: Vec<&str> = users["users"]
        .as_array()
        .unwrap()
        .iter()
        .map(|row| row["login"].as_str().unwrap_or_default())
        .collect();
    assert!(!logins.contains(&"test-purge-stary"), "{users}");
    assert!(logins.contains(&"test-purge-swiezy"), "{users}");

    // Purge-all tylko superadmin; usuwa świeże archiwum, aktywne zostaje.
    let (status, forbidden) = call(
        &app,
        "POST",
        "/api/v1/admin/archive/purge-all",
        Some(&coach),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{forbidden}");
    let (status, purged_all) = call(
        &app,
        "POST",
        "/api/v1/admin/archive/purge-all",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{purged_all}");
    assert!(
        purged_all["deleted"]["exercise"].as_i64().unwrap_or(0) >= 1,
        "{purged_all}"
    );
    assert!(
        purged_all["deleted"]["user"].as_i64().unwrap_or(0) >= 1,
        "{purged_all}"
    );
    assert!(
        purged_all["total"].as_i64().unwrap_or(0) >= 2,
        "{purged_all}"
    );

    let (status, gone) = call(
        &app,
        "GET",
        &format!("/api/v1/exercises/{fresh_exercise}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{gone}");
    let (status, still) = call(
        &app,
        "GET",
        &format!("/api/v1/exercises/{active_exercise}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{still}");

    // Drugi purge-all: nic więcej do usunięcia z naszych typów.
    let (status, again) = call(
        &app,
        "POST",
        "/api/v1/admin/archive/purge-all",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{again}");
    assert_eq!(again["deleted"]["exercise"], 0, "{again}");
    assert_eq!(again["deleted"]["user"], 0, "{again}");
}
