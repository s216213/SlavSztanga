//! Multi-role kont (migracja 039): superadmin działa jak trener,
//! superadmin nadaje/edytuje/usuwa role konta przez API admina.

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

#[tokio::test]
async fn multi_role_account_and_superadmin_role_editing() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-roles-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("roles.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;

    // Superadmin ma zestaw ról z trenerem i zawodnikiem, tryby admin/coach/athlete.
    let (status, me) = call(&app, "GET", "/api/v1/me", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{me}");
    assert_eq!(
        me["user"]["roles"],
        json!(["superadmin", "coach", "athlete"]),
        "{me}"
    );
    assert_eq!(me["modes"], json!(["admin", "coach", "athlete"]), "{me}");
    let admin_id = me["user"]["id"].as_str().expect("id admina").to_string();

    // Własnego superadmina nie można sobie odebrać.
    let (status, denied) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{admin_id}"),
        Some(&admin),
        Some(json!({"roles": ["coach", "athlete"]})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{denied}");

    // Konto trener+zawodnik przy tworzeniu.
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/admin/users",
        Some(&admin),
        Some(json!({
            "login": "test-multi",
            "display_name": "TEST Multi",
            "role": "coach",
            "roles": ["coach", "athlete"],
            "sex": "male",
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    assert_eq!(
        created["user"]["roles"],
        json!(["coach", "athlete"]),
        "{created}"
    );
    assert_eq!(created["user"]["role"], "coach", "{created}");
    let user_id = created["user"]["id"].as_str().expect("id").to_string();
    let temp = created["temporary_password"]
        .as_str()
        .expect("hasło")
        .to_string();
    let user = login(&app, "test-multi", &temp).await;
    let (status, me) = call(&app, "GET", "/api/v1/me", Some(&user), None).await;
    assert_eq!(status, StatusCode::OK, "{me}");
    assert_eq!(me["modes"], json!(["coach", "athlete"]), "{me}");

    // Zwykły trener nie edytuje ról.
    let (status, forbidden) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{user_id}"),
        Some(&user),
        Some(json!({"roles": ["superadmin", "coach", "athlete"]})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{forbidden}");

    // Superadmin dokłada superadmina (coach zostaje) i potem usuwa
    // zawodnika oraz superadmina, zostaje sam trener.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{user_id}"),
        Some(&admin),
        Some(json!({"roles": ["superadmin", "athlete"]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(
        patched["user"]["roles"],
        json!(["superadmin", "coach", "athlete"]),
        "{patched}"
    );
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/admin/users/{user_id}"),
        Some(&admin),
        Some(json!({"roles": ["coach"]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["user"]["roles"], json!(["coach"]), "{patched}");
    assert_eq!(patched["user"]["has_athlete_profile"], false, "{patched}");

    // Pusty zestaw i nieznana rola odrzucane.
    for roles in [json!([]), json!(["root"])] {
        let (status, denied) = call(
            &app,
            "PATCH",
            &format!("/api/v1/admin/users/{user_id}"),
            Some(&admin),
            Some(json!({"roles": roles})),
        )
        .await;
        assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{denied}");
    }

    // Filtr listy po dowolnej roli z zestawu.
    let (status, users) = call(
        &app,
        "GET",
        "/api/v1/admin/users?role=coach&q=test-multi",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{users}");
    assert_eq!(users["users"][0]["roles"], json!(["coach"]), "{users}");
}
