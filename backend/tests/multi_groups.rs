//! Zawodnik w wielu grupach (migracja 032): tworzenie z group_ids,
//! grupa główna dla starszych aplikacji, skład grupy add/remove bez
//! ruszania innych członkostw, przypisanie planu do grupy dodatkowej,
//! ranking zawodnika jako suma jego grup, czyszczenie group_ids=[].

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

fn ids(value: &Value) -> Vec<String> {
    value
        .as_array()
        .expect("tablica id")
        .iter()
        .map(|item| item.as_str().expect("id").to_string())
        .collect()
}

#[tokio::test]
async fn athlete_in_many_groups() {
    let dir = std::env::temp_dir().join(format!("slavsztanga-groups-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir_all(&dir).expect("katalog testu");
    let db_path = dir.join("groups.sqlite");
    let config =
        slavsztanga::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
    let (_state, app) = slavsztanga::bootstrap(config).await.expect("start");
    let admin = login(&app, "admin", "Admin12345x").await;

    // Dwie grupy: cały klub i kategoria wagowa.
    let mut group_ids = Vec::new();
    for name in ["Cały klub TEST", "65 kg TEST"] {
        let (status, group) = call(
            &app,
            "POST",
            "/api/v1/groups",
            Some(&admin),
            Some(json!({"name": name})),
        )
        .await;
        assert_eq!(status, StatusCode::OK, "{group}");
        group_ids.push(group["id"].as_str().expect("id grupy").to_string());
    }
    let (club_group, weight_group) = (group_ids[0].clone(), group_ids[1].clone());

    // Zawodnik od razu w obu grupach; główna = pierwsza.
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({
            "login": "wielo-grupowy",
            "display_name": "Wielo Grupowy",
            "sex": "male",
            "weight_category": "65",
            "group_ids": [club_group, weight_group],
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let athlete_id = created["user"]["id"].as_str().expect("id").to_string();
    let temp_password = created["temporary_password"]
        .as_str()
        .expect("hasło tymczasowe")
        .to_string();

    let (status, athlete) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete}");
    assert_eq!(athlete["group_id"], club_group.as_str(), "{athlete}");
    assert_eq!(
        ids(&athlete["group_ids"]),
        vec![club_group.clone(), weight_group.clone()]
    );
    assert_eq!(athlete["group_names"].as_array().expect("nazwy").len(), 2);

    // Lista zawodników i lista grup widzą oba członkostwa.
    let (status, list) = call(&app, "GET", "/api/v1/athletes", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{list}");
    let row = list
        .as_array()
        .expect("lista")
        .iter()
        .find(|row| row["user_id"] == athlete_id.as_str())
        .expect("zawodnik na liście");
    assert_eq!(ids(&row["group_ids"]).len(), 2, "{row}");
    let (status, groups) = call(&app, "GET", "/api/v1/groups", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{groups}");
    for group_id in [&club_group, &weight_group] {
        let group = groups
            .as_array()
            .expect("grupy")
            .iter()
            .find(|row| row["id"] == group_id.as_str())
            .expect("grupa na liście");
        assert_eq!(group["athlete_count"], 1, "{group}");
        assert_eq!(ids(&group["athlete_ids"]), vec![athlete_id.clone()]);
    }

    // Drugi zawodnik tylko w grupie wagowej: ranking pierwszego
    // (suma jego grup) widzi obu, bez duplikatów.
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({
            "login": "tylko-wagowa",
            "display_name": "Tylko Wagowa",
            "sex": "male",
            "weight_category": "65",
            "group_id": weight_group,
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let peer_id = created["user"]["id"].as_str().expect("id").to_string();

    let athlete_token = login(&app, "wielo-grupowy", &temp_password).await;
    let (status, ranking) = call(&app, "GET", "/api/v1/ranking", Some(&athlete_token), None).await;
    assert_eq!(status, StatusCode::OK, "{ranking}");
    let ranked: Vec<String> = ranking["rows"]
        .as_array()
        .expect("wiersze")
        .iter()
        .filter_map(|row| row["athlete_id"].as_str().map(str::to_string))
        .collect();
    assert!(ranked.contains(&athlete_id), "{ranking}");
    assert!(ranked.contains(&peer_id), "{ranking}");
    let mut deduped = ranked.clone();
    deduped.sort();
    deduped.dedup();
    assert_eq!(
        ranked.len(),
        deduped.len(),
        "duplikaty w rankingu: {ranking}"
    );

    // Przypisanie planu do grupy dodatkowej obejmuje zawodnika.
    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "Plan grupy wagowej", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().expect("id planu").to_string();
    let (status, assigned) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{plan_id}/assign"),
        Some(&admin),
        Some(json!({
            "date": "2027-01-04",
            "athlete_ids": [],
            "group_id": weight_group,
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned}");
    assert_eq!(assigned["assigned"], 2, "{assigned}");

    // Wypisanie ze składu grupy głównej nie rusza grupy wagowej;
    // główna przechodzi na wagową.
    let (status, members) = call(
        &app,
        "PUT",
        &format!("/api/v1/groups/{club_group}/members"),
        Some(&admin),
        Some(json!({"athlete_ids": []})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{members}");
    let (status, athlete) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete}");
    assert_eq!(
        ids(&athlete["group_ids"]),
        vec![weight_group.clone()],
        "{athlete}"
    );
    assert_eq!(athlete["group_id"], weight_group.as_str(), "{athlete}");

    // Stary klient (samo group_id) dopisuje członkostwo i zmienia
    // główną, nie kasując grupy wagowej.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/athletes/{athlete_id}"),
        Some(&admin),
        Some(json!({"group_id": club_group})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert_eq!(patched["group_id"], club_group.as_str(), "{patched}");
    assert_eq!(ids(&patched["group_ids"]).len(), 2, "{patched}");

    // group_ids=[] czyści wszystkie grupy.
    let (status, patched) = call(
        &app,
        "PATCH",
        &format!("/api/v1/athletes/{athlete_id}"),
        Some(&admin),
        Some(json!({"group_ids": []})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{patched}");
    assert!(patched["group_id"].is_null(), "{patched}");
    assert_eq!(ids(&patched["group_ids"]).len(), 0, "{patched}");
}
