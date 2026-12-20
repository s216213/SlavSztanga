use axum::body::Body;
use axum::http::{Request, StatusCode};
use http_body_util::BodyExt;
use serde_json::{Value, json};
use slavsztanga::rules::{self, Sex};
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

async fn call_view(
    app: &axum::Router,
    uri: &str,
    token: &str,
    view_as: &str,
) -> (StatusCode, Value) {
    let request = Request::builder()
        .method("GET")
        .uri(uri)
        .header("authorization", format!("Bearer {token}"))
        .header("x-view-as", view_as)
        .body(Body::empty())
        .expect("żądanie");
    let response = app.clone().oneshot(request).await.expect("odpowiedź");
    let status = response.status();
    let bytes = response
        .into_body()
        .collect()
        .await
        .expect("ciało")
        .to_bytes();
    let parsed = serde_json::from_slice(&bytes).unwrap_or(Value::Null);
    (status, parsed)
}

fn token_of(body: &Value) -> String {
    body["access_token"].as_str().expect("access").to_string()
}

#[tokio::test]
async fn coach_plan_athlete_log_record_and_sinclair() {
    let Ok(url) = std::env::var("DATABASE_URL") else {
        return;
    };
    if !url.to_lowercase().contains("test") {
        return;
    }
    let (_state, app) =
        slavsztanga::bootstrap(slavsztanga::config::Config::from_env().expect("konfiguracja"))
            .await
            .expect("start");

    let (status, health) = call(&app, "GET", "/health", None, None).await;
    assert_eq!(status, StatusCode::OK, "{health}");
    assert_eq!(health["db"], "ok");

    let password = std::env::var("SUPERADMIN_PASSWORD").expect("SUPERADMIN_PASSWORD");
    let login = std::env::var("SUPERADMIN_LOGIN").unwrap_or_else(|_| "admin".into());
    let (status, session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": password})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    let admin = token_of(&session);
    let admin_id = session["user"]["id"]
        .as_str()
        .expect("admin id")
        .to_string();

    let (status, exercises) = call(&app, "GET", "/api/v1/exercises", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{exercises}");
    let list = exercises.as_array().expect("lista");
    let snatch = list
        .iter()
        .find(|row| row["name"] == "Rwanie")
        .expect("Rwanie")["id"]
        .as_str()
        .unwrap()
        .to_string();
    let clean = list
        .iter()
        .find(|row| row["name"] == "Zarzut + podrzut")
        .expect("Zarzut + podrzut")["id"]
        .as_str()
        .unwrap()
        .to_string();

    let stamp = uuid::Uuid::new_v4().simple().to_string();
    let athlete_login = format!("z{}", &stamp[..10]);
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({
            "login": athlete_login,
            "display_name": "Jan Testowy",
            "sex": "male",
            "weight_category": "81"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let temp = created["temporary_password"].as_str().unwrap().to_string();
    let athlete_id = created["user"]["id"].as_str().unwrap().to_string();

    // Superadmin widzi hasło tymczasowe do pierwszego logowania.
    let (status, viewed) = call(
        &app,
        "GET",
        &format!("/api/v1/admin/users/{athlete_id}/temporary-password"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{viewed}");
    assert_eq!(viewed["temporary_password"], temp);

    let (status, plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "Testowy dzień", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    let plan_id = plan["id"].as_str().unwrap();
    let (status, plan) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{plan_id}/items"),
        Some(&admin),
        Some(json!({"items": [
            {"exercise_id": snatch, "sets": 1, "reps": 1, "load_type": "percent", "load_value": 70, "rest_seconds": 90},
            {"exercise_id": clean, "sets": 1, "reps": 1, "load_type": "kg", "load_value": 50, "rest_seconds": 120}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");

    let today = rules::warsaw_now()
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
    assert!(assigned["assigned"].as_i64().unwrap_or(0) >= 1);

    let (status, athlete_session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": athlete_login, "password": format!("  {temp}\n")})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete_session}");
    assert_eq!(athlete_session["must_change_password"], true);
    let first = token_of(&athlete_session);
    let (status, changed) = call(
        &app,
        "POST",
        "/api/v1/auth/change-password",
        Some(&first),
        Some(json!({"new_password": "NoweHaslo123", "new_password_confirm": "NoweHaslo123"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{changed}");
    let _athlete_before_reset = token_of(&changed);

    // Po ustawieniu własnego hasła tymczasowe znika.
    let (status, gone) = call(
        &app,
        "GET",
        &format!("/api/v1/admin/users/{athlete_id}/temporary-password"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{gone}");
    // Błędne hasło tymczasowe = 401, a po resecie działa nowe hasło
    // tymczasowe i znów wymusza zmianę bez podawania starego.
    let (status, reset) = call(
        &app,
        "POST",
        &format!("/api/v1/athletes/{athlete_id}/reset-password"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{reset}");
    let temp2 = reset["temporary_password"].as_str().unwrap().to_string();
    let (status, denied_login) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": athlete_login, "password": "ZleHaslo123"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNAUTHORIZED, "{denied_login}");
    let (status, relogin) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": athlete_login, "password": format!(" {temp2} ")})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{relogin}");
    assert_eq!(relogin["must_change_password"], true);
    let second = token_of(&relogin);
    let (status, changed2) = call(
        &app,
        "POST",
        "/api/v1/auth/change-password",
        Some(&second),
        Some(json!({"new_password": "NoweHaslo123"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{changed2}");
    assert_eq!(changed2["must_change_password"], false);

    // Rejestracja urządzenia FCM: token ląduje pod kontem zawodnika,
    // lista Dev tools go widzi, a bez konfiguracji Firebase na serwerze
    // test zwraca czytelny błąd zamiast „brak aplikacji".
    let (status, registered) = call(
        &app,
        "POST",
        "/api/v1/devices",
        Some(&token_of(&changed2)),
        Some(
            json!({"token": "test-fcm-token-1234567890", "platform": "Android", "app": "athlete"}),
        ),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{registered}");
    let (status, devices) = call(&app, "GET", "/api/v1/admin/devices", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{devices}");
    assert_eq!(devices["fcm_configured"], false, "{devices}");
    let target = devices["targets"]
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["id"] == athlete_id)
        .expect("zawodnik na liście urządzeń");
    assert_eq!(target["devices"], 1);
    let (status, push) = call(
        &app,
        "POST",
        "/api/v1/admin/notifications/test",
        Some(&admin),
        Some(json!({"user_id": athlete_id})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{push}");
    assert!(
        push.to_string().contains("nie są włączone"),
        "komunikat o braku konfiguracji FCM: {push}"
    );
    // Personalizacja: ten sam token przepięty na konto trenera (aplikacja
    // trenera) znika z konta zawodnika; wyrejestrowanie usuwa go całkiem,
    // a cudzy token nie da się wyrejestrować.
    let (status, moved) = call(
        &app,
        "POST",
        "/api/v1/devices",
        Some(&admin),
        Some(json!({"token": "test-fcm-token-1234567890", "app": "trainer"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{moved}");
    assert_eq!(moved["app"], "trainer");
    let (status, devices) = call(&app, "GET", "/api/v1/admin/devices", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{devices}");
    let targets = devices["targets"].as_array().unwrap();
    assert!(
        targets.iter().all(|row| row["id"] != athlete_id),
        "stare konto nie może trzymać tokenu: {devices}"
    );
    assert!(
        targets.iter().any(|row| row["devices"] == 1),
        "token ma być pod kontem trenera: {devices}"
    );
    let (status, foreign) = call(
        &app,
        "POST",
        "/api/v1/devices/unregister",
        Some(&token_of(&changed2)),
        Some(json!({"token": "test-fcm-token-1234567890", "app": "trainer"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{foreign}");
    assert_eq!(foreign["removed"], 0, "cudzy token nie znika: {foreign}");
    let (status, removed) = call(
        &app,
        "POST",
        "/api/v1/devices/unregister",
        Some(&admin),
        Some(json!({"token": "test-fcm-token-1234567890", "app": "trainer"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{removed}");
    assert_eq!(removed["removed"], 1, "{removed}");

    // Zwykła zmiana hasła nadal wymaga starego.
    let athlete = token_of(&changed2);
    let (status, denied) = call(
        &app,
        "POST",
        "/api/v1/auth/change-password",
        Some(&athlete),
        Some(json!({"new_password": "InneHaslo123"})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{denied}");

    let (status, hidden) = call(
        &app,
        "GET",
        &format!("/api/v1/records?athlete_id={admin_id}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{hidden}");

    let (status, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    assert!(schedule["empty_message"].is_null(), "{schedule}");
    let items = &schedule["sessions"][0]["items"];
    assert_eq!(items[1]["resolved_kg"], 50.0);
    assert!(items[0]["resolved_kg"].is_null());
    let assignment = schedule["sessions"][0]["assignment_id"].as_str().unwrap();

    let (status, logged) = call(
        &app,
        "POST",
        "/api/v1/logs",
        Some(&athlete),
        Some(json!({
            "date": today,
            "assignment_id": assignment,
            "wellbeing": 4,
            "notes": "test",
            "sets": [
                {"exercise_id": snatch, "set_index": 1, "reps": 1, "weight_kg": 60, "confirm_record": true},
                {"exercise_id": clean, "set_index": 1, "reps": 1, "weight_kg": 80, "confirm_record": true}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{logged}");
    let names = logged["achievements"]
        .as_array()
        .unwrap()
        .iter()
        .filter_map(|row| row["name"].as_str())
        .collect::<Vec<_>>();
    assert!(names.contains(&"Pierwszy trening"), "{logged}");
    assert!(names.contains(&"Pierwszy rekord"), "{logged}");

    let (status, again) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{again}");
    assert_eq!(again["sessions"][0]["items"][0]["resolved_kg"], 42.5);

    let (status, weight) = call(
        &app,
        "POST",
        "/api/v1/body-weight",
        Some(&athlete),
        Some(json!({"weight_kg": 81, "recorded_on": today})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{weight}");

    let (status, records) = call(&app, "GET", "/api/v1/records", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{records}");
    assert_eq!(records["current"]["snatch"], 60.0);
    assert_eq!(records["current"]["clean_and_jerk"], 80.0);
    assert_eq!(records["current"]["total"], 140.0);
    let expected = rules::sinclair_total(140.0, 81.0, Sex::Male);
    let actual = records["current"]["sinclair"].as_f64().expect("sinclair");
    assert!((actual - expected).abs() < 0.001, "{actual} != {expected}");

    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/body-weight?recorded_on={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    let (status, missing) = call(
        &app,
        "DELETE",
        &format!("/api/v1/body-weight?recorded_on={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "{missing}");

    // --- Szablon 1–7 dni, transakcyjnie ---
    let (status, template) = call(
        &app,
        "POST",
        "/api/v1/week-templates",
        Some(&admin),
        Some(json!({"name": "Tydzień testowy", "days": [
            {"weekday": 2, "plan_id": plan_id},
            {"weekday": 6, "plan_id": plan_id},
            {"weekday": 7, "plan_id": plan_id}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{template}");
    let template_id = template["id"].as_str().unwrap().to_string();
    // Zły patch (dzień poza 1–7) nie niszczy poprzedniego szablonu.
    // Dwie sesje tego samego dnia są dozwolone (etap A), więc duplikat
    // weekday nie jest już błędem.
    let (status, bad) = call(
        &app,
        "PATCH",
        &format!("/api/v1/week-templates/{template_id}"),
        Some(&admin),
        Some(json!({"name": "Zepsuty", "days": [
            {"weekday": 2, "plan_id": plan_id},
            {"weekday": 8, "plan_id": plan_id}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{bad}");
    let (status, templates) = call(&app, "GET", "/api/v1/week-templates", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{templates}");
    let kept = templates
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["id"] == template_id.as_str())
        .expect("szablon");
    assert_eq!(kept["name"], "Tydzień testowy");
    assert_eq!(kept["days"].as_array().unwrap().len(), 3);

    // --- Kopiowanie tygodnia przypisań: źródłowy → docelowy + konflikty ---
    // Plan jest przypisany na dziś; kopiujemy bieżący tydzień na następny.
    let monday = {
        let date = rules::warsaw_now().date_naive();
        let offset = i64::from(chrono::Datelike::weekday(&date).num_days_from_monday());
        date - chrono::Duration::days(offset)
    };
    let next_monday = monday + chrono::Duration::days(7);
    let (status, copied) = call(
        &app,
        "POST",
        "/api/v1/assignments/copy-week",
        Some(&admin),
        Some(json!({
            "from": monday.format("%Y-%m-%d").to_string(),
            "to": next_monday.format("%Y-%m-%d").to_string(),
            "athlete_ids": [athlete_id]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{copied}");
    assert!(copied["copied"].as_i64().unwrap_or(0) >= 1, "{copied}");
    assert_eq!(copied["skipped"], 0, "{copied}");
    // Drugie kopiowanie tego samego tygodnia = same konflikty, zero dubli.
    let (status, again) = call(
        &app,
        "POST",
        "/api/v1/assignments/copy-week",
        Some(&admin),
        Some(json!({
            "from": monday.format("%Y-%m-%d").to_string(),
            "to": next_monday.format("%Y-%m-%d").to_string(),
            "athlete_ids": [athlete_id]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{again}");
    assert_eq!(again["copied"], 0, "{again}");
    assert!(again["skipped"].as_i64().unwrap_or(0) >= 1, "{again}");
    // Ten sam tydzień źródłowy i docelowy jest odrzucany.
    let (status, same) = call(
        &app,
        "POST",
        "/api/v1/assignments/copy-week",
        Some(&admin),
        Some(json!({
            "from": monday.format("%Y-%m-%d").to_string(),
            "to": monday.format("%Y-%m-%d").to_string(),
            "athlete_ids": [athlete_id]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{same}");
    // Bez pola `to` działa jak dotychczas (następny tydzień) — zgodność
    // z aplikacją trenera.
    let (status, legacy) = call(
        &app,
        "POST",
        "/api/v1/assignments/copy-week",
        Some(&admin),
        Some(json!({
            "from": next_monday.format("%Y-%m-%d").to_string(),
            "athlete_ids": [athlete_id]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{legacy}");
    assert!(legacy["copied"].as_i64().unwrap_or(0) >= 1, "{legacy}");

    // --- Pusty plan nie znika z harmonogramu ---
    let (status, empty_plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "Pusty dzień", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{empty_plan}");
    let empty_id = empty_plan["id"].as_str().unwrap().to_string();
    let (status, assigned_empty) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{empty_id}/assign"),
        Some(&admin),
        Some(json!({"date": today, "athlete_ids": [athlete_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned_empty}");
    let (status, schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={today}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{schedule}");
    let sessions = schedule["sessions"].as_array().unwrap();
    assert!(
        sessions
            .iter()
            .any(|row| row["plan_name"] == "Pusty dzień"
                && row["items"].as_array().unwrap().is_empty()),
        "{schedule}"
    );

    // --- Powiadomienia mają encję i deep link ---
    let (status, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert!(
        notes["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| {
                row["entity_type"] == "plan_assignment"
                    && row["deep_link"]
                        .as_str()
                        .is_some_and(|link| link.starts_with("/today?date="))
            }),
        "{notes}"
    );

    // --- Podgląd jako zawodnik: me, powiadomienia, ranking, dashboard,
    //     wyszukiwarka, obecność ---
    let (status, me) = call_view(&app, "/api/v1/me", &admin, &athlete_id).await;
    assert_eq!(status, StatusCode::OK, "{me}");
    assert_eq!(me["user"]["id"], athlete_id.as_str());
    assert_eq!(me["preview_as"], athlete_id.as_str());
    let (status, preview_notes) =
        call_view(&app, "/api/v1/notifications", &admin, &athlete_id).await;
    assert_eq!(status, StatusCode::OK, "{preview_notes}");
    assert_eq!(
        preview_notes["notifications"].as_array().unwrap().len(),
        notes["notifications"].as_array().unwrap().len()
    );
    // --- Usuwanie powiadomień: personalnie, miękko, z Cofnij ---
    let note_id = notes["notifications"][0]["id"]
        .as_str()
        .unwrap()
        .to_string();
    let (status, _) = call(
        &app,
        "DELETE",
        &format!("/api/v1/notifications/{note_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND, "cudze powiadomienie");
    let (status, _) = call(
        &app,
        "DELETE",
        &format!("/api/v1/notifications/{note_id}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (_, after_delete) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert!(
        after_delete["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .all(|row| row["id"] != note_id.as_str()),
        "{after_delete}"
    );
    let (status, _) = call(
        &app,
        "POST",
        &format!("/api/v1/notifications/{note_id}/restore"),
        Some(&athlete),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, _) = call(
        &app,
        "POST",
        "/api/v1/notifications/read",
        Some(&athlete),
        Some(json!({ "ids": [note_id] })),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, cleared) = call(
        &app,
        "POST",
        "/api/v1/notifications/delete-read",
        Some(&athlete),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{cleared}");
    assert!(cleared["deleted"].as_u64().unwrap() >= 1, "{cleared}");

    let (status, ranking) = call_view(&app, "/api/v1/ranking", &admin, &athlete_id).await;
    assert_eq!(status, StatusCode::OK, "{ranking}");
    assert!(
        ranking["rows"]
            .as_array()
            .unwrap()
            .iter()
            .all(|row| row["athlete_id"] == athlete_id.as_str()),
        "{ranking}"
    );
    let (status, dashboard) = call_view(&app, "/api/v1/dashboard", &admin, &athlete_id).await;
    assert_eq!(status, StatusCode::OK, "{dashboard}");
    assert_eq!(
        dashboard["athletes"].as_array().unwrap().len(),
        1,
        "{dashboard}"
    );
    assert_eq!(dashboard["athletes"][0]["athlete_id"], athlete_id.as_str());
    let (status, search) = call_view(&app, "/api/v1/search?q=Jan", &admin, &athlete_id).await;
    assert_eq!(status, StatusCode::OK, "{search}");
    assert!(
        search["athletes"].as_array().unwrap().is_empty(),
        "{search}"
    );
    assert!(search["plans"].as_array().unwrap().is_empty(), "{search}");
    let (status, attendance) = call_view(&app, "/api/v1/attendance", &admin, &athlete_id).await;
    assert_eq!(status, StatusCode::OK, "{attendance}");
    assert_eq!(attendance["athlete_id"], athlete_id.as_str());
    assert!(attendance["summary"]["total"].is_number(), "{attendance}");

    // --- Archiwum: spójne parametry i flaga w historii rekordów ---
    let (status, archived_plans) = call(
        &app,
        "GET",
        "/api/v1/plans?archived=true",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{archived_plans}");
    assert!(
        archived_plans
            .as_array()
            .unwrap()
            .iter()
            .all(|row| row["archived"] == true),
        "{archived_plans}"
    );
    let (status, all_plans) = call(
        &app,
        "GET",
        "/api/v1/plans?include_archived=true",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{all_plans}");
    assert!(all_plans.as_array().unwrap().len() >= archived_plans.as_array().unwrap().len());
    let (status, records) = call(
        &app,
        "GET",
        "/api/v1/records?include_archived=true",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{records}");
    assert!(
        records["history"]
            .as_array()
            .unwrap()
            .iter()
            .all(|row| row["archived"].is_boolean()),
        "{records}"
    );

    // --- Eksport kompletny, bez sekretów ---
    let (status, export) = call(&app, "GET", "/api/v1/admin/export", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{export}");
    for key in [
        "users",
        "athletes",
        "groups",
        "tags",
        "exercises",
        "exercise_tags",
        "plans",
        "plan_items",
        "plan_assignments",
        "week_templates",
        "week_template_days",
        "workout_logs",
        "log_sets",
        "workout_comments",
        "personal_records",
        "body_weight_entries",
        "attendance",
        "achievements",
        "athlete_achievements",
        "notifications",
        "audit_log",
        "settings",
    ] {
        assert!(
            export[key].is_array() || export[key].is_object(),
            "brak {key} w eksporcie"
        );
    }
    let exported = export.to_string();
    assert!(
        !exported.contains("password_hash"),
        "eksport nie może mieć hashy haseł"
    );
    assert!(
        !exported.contains("temp_password_enc"),
        "eksport nie może mieć szyfrogramów"
    );

    // --- Audyt obejmuje plany, dziennik, masę i podejrzenie hasła ---
    let (status, audit) = call(
        &app,
        "GET",
        "/api/v1/admin/audit?limit=500",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{audit}");
    let entries = audit["entries"].as_array().unwrap();
    for (action, entity) in [
        ("create", "plan"),
        ("assign", "plan"),
        ("create", "workout_log"),
        ("upsert", "body_weight"),
        ("view_temporary_password", "user"),
        ("create", "week_template"),
    ] {
        assert!(
            entries
                .iter()
                .any(|row| row["action"] == action && row["entity"] == entity),
            "brak audytu {action}/{entity}"
        );
    }

    // --- Premium P1: dashboard, forma, alerty, ranking okresowy ---
    let (status, weight) = call(
        &app,
        "POST",
        "/api/v1/body-weight",
        Some(&athlete),
        Some(json!({"weight_kg": 81, "recorded_on": today})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{weight}");
    let (status, dashboard) = call(&app, "GET", "/api/v1/dashboard", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{dashboard}");
    assert!(dashboard["summary"]["total"].as_i64().unwrap_or(0) >= 1);
    assert!(dashboard["team_week_load"].as_array().unwrap().len() == 7);
    let dash_row = dashboard["athletes"]
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["athlete_id"] == athlete_id.as_str())
        .expect("zawodnik na dashboardzie");
    assert!(dash_row["status"].is_string(), "{dash_row}");
    assert!(dash_row["week_load"].as_array().unwrap().len() == 7);

    let (status, form) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}/form"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{form}");
    assert_eq!(form["current"]["total"], 140.0);
    assert!(form["current"]["sinclair"].as_f64().is_some());
    assert_eq!(form["trend"].as_array().unwrap().len(), 6);
    assert!(form["attendance"]["summary"]["total"].is_number());

    let (status, alerts) = call(&app, "GET", "/api/v1/alerts", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{alerts}");
    assert!(
        alerts["alerts"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["kind"] == "new_pr"),
        "{alerts}"
    );
    let (status, notified) = call(
        &app,
        "POST",
        "/api/v1/alerts/notify",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{notified}");
    assert!(notified["sent"].as_i64().unwrap_or(0) >= 1, "{notified}");
    // Drugi raz tego samego dnia bez dubli.
    let (status, again) = call(
        &app,
        "POST",
        "/api/v1/alerts/notify",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{again}");
    assert_eq!(again["sent"], 0, "{again}");

    let (status, period) = call(
        &app,
        "GET",
        "/api/v1/ranking/period?period=month",
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{period}");
    let period_row = period["rows"]
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["athlete_id"] == athlete_id.as_str())
        .expect("zawodnik w rankingu okresowym");
    assert_eq!(period_row["total"], 140.0);
    assert!(period_row["sinclair"].as_f64().is_some(), "{period_row}");

    // --- Komunikacja trener <-> zawodnik (powiadomienia + skrzynka) ---
    // Zawodnik prosi trenera o plan na dziś; druga prośba tego samego
    // dnia wpada w anty-spam (422).
    let (status, sent) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&athlete),
        Some(json!({"date": today, "note": "Czy będzie dziś plan?"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{sent}");
    assert_eq!(sent["ok"], true);
    assert_eq!(sent["recipients"], 1);
    let (status, again) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&athlete),
        Some(json!({"date": today})),
    )
    .await;
    assert_eq!(status, StatusCode::TOO_MANY_REQUESTS, "{again}");
    assert!(
        again.to_string().contains("prośbę o plan"),
        "polski komunikat anty-spamu: {again}"
    );
    // Superadmin jest własnym trenerem (trener+zawodnik) — zgłoszenie
    // trafia do jego skrzynki trenerskiej zamiast być odrzucane.
    let (status, own) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{own}");
    assert_eq!(own["self_coach"], true, "{own}");
    assert_eq!(own["push_error"], "FCM_NOT_CONFIGURED", "{own}");
    // Limit własnego zgłoszenia też działa (1/dzień).
    let (status, own_again) = call(
        &app,
        "POST",
        "/api/v1/messages/plan-request",
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::TOO_MANY_REQUESTS, "{own_again}");

    // Obecność, samopoczucie i pytanie też lądują u trenera.
    for (uri, payload) in [
        (
            "/api/v1/messages/presence",
            json!({"present": true, "date": today}),
        ),
        (
            "/api/v1/messages/wellbeing",
            json!({"score": 2, "note": "Boli mnie kolano"}),
        ),
        (
            "/api/v1/messages/question",
            json!({"body": "Czy mogę zacząć od lżejszego ciężaru?"}),
        ),
    ] {
        let (status, sent) = call(&app, "POST", uri, Some(&athlete), Some(payload)).await;
        assert_eq!(status, StatusCode::OK, "{uri}: {sent}");
        assert_eq!(sent["recipients"], 1, "{uri}: {sent}");
    }
    // Puste zgłoszenie samopoczucia i puste pytanie są odrzucane.
    for (uri, payload) in [
        ("/api/v1/messages/wellbeing", json!({})),
        ("/api/v1/messages/question", json!({"body": "   "})),
    ] {
        let (status, rejected) = call(&app, "POST", uri, Some(&athlete), Some(payload)).await;
        assert_eq!(
            status,
            StatusCode::UNPROCESSABLE_ENTITY,
            "{uri}: {rejected}"
        );
    }

    // Trener widzi wiadomości zawodnika w swojej skrzynce.
    let (status, coach_notes) =
        call(&app, "GET", "/api/v1/notifications", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{coach_notes}");
    let coach_kinds = coach_notes["notifications"].as_array().unwrap();
    for kind in ["plan_request", "presence", "wellbeing", "question"] {
        assert!(
            coach_kinds.iter().any(|row| row["kind"] == kind
                && row["entity_type"] == "athlete"
                && row["entity_id"] == athlete_id.as_str()
                && row["body"]
                    .as_str()
                    .is_some_and(|body| body.contains("Jan Testowy"))),
            "brak powiadomienia {kind} u trenera: {coach_notes}"
        );
    }
    assert!(
        coach_kinds.iter().any(|row| row["kind"] == "plan_request"
            && row["title"] == "Prośba o plan"
            && row["body"]
                .as_str()
                .is_some_and(|body| body.contains(today.as_str()))),
        "{coach_notes}"
    );

    // Zawodnik nie wyśle przypomnienia (tylko personel).
    let (status, forbidden) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&athlete),
        Some(json!({"athlete_id": athlete_id, "body": "Pamiętaj o dzienniku"})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{forbidden}");

    // Trener wysyła przypomnienie do zawodnika; identyczne w ciągu
    // 2 godzin jest pomijane jako duplikat.
    let reminder = json!({
        "athlete_id": athlete_id,
        "title": "Dziennik",
        "body": "Uzupełnij dziennik po treningu"
    });
    let (status, sent) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&admin),
        Some(reminder.clone()),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{sent}");
    assert_eq!(sent["recipients"], 1, "{sent}");
    let (status, duplicate) = call(
        &app,
        "POST",
        "/api/v1/messages/reminder",
        Some(&admin),
        Some(reminder),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{duplicate}");
    assert_eq!(duplicate["recipients"], 0, "{duplicate}");
    assert_eq!(duplicate["skipped"], 1, "{duplicate}");

    // Ogłoszenie bez grupy trafia do wszystkich własnych zawodników.
    let (status, sent) = call(
        &app,
        "POST",
        "/api/v1/messages/announcement",
        Some(&admin),
        Some(json!({"title": "Zmiana godziny", "body": "W piątek trening o 16:00"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{sent}");
    assert!(sent["recipients"].as_i64().unwrap_or(0) >= 1, "{sent}");

    // Zawodnik widzi przypomnienie i ogłoszenie w skrzynce.
    let (status, athlete_notes) =
        call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{athlete_notes}");
    let athlete_kinds = athlete_notes["notifications"].as_array().unwrap();
    assert!(
        athlete_kinds.iter().any(|row| row["kind"] == "reminder"
            && row["title"] == "Dziennik"
            && row["body"] == "Uzupełnij dziennik po treningu"),
        "{athlete_notes}"
    );
    assert_eq!(
        athlete_kinds
            .iter()
            .filter(|row| row["kind"] == "reminder" && row["title"] == "Dziennik")
            .count(),
        1,
        "duplikat przypomnienia nie może trafić do skrzynki: {athlete_notes}"
    );
    assert!(
        athlete_kinds.iter().any(|row| row["kind"] == "announcement"
            && row["title"] == "Zmiana godziny"
            && row["body"] == "W piątek trening o 16:00"),
        "{athlete_notes}"
    );

    // --- Zawody i wydarzenia: publikacja, zgłoszenie, potwierdzenie, wynik.
    let (status, created_event) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&admin),
        Some(json!({
            "name": "Mistrzostwa TEST",
            "kind": "competition",
            "starts_at": "2027-06-12T08:00:00Z",
            "location": "Ruda Śląska",
            "organizer": "CKS Slavia",
            "registration_deadline": "2027-06-01T20:00:00Z",
            "categories": "U20 M 65 kg",
            "status": "published",
            "visibility": "all"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created_event}");
    let event_id = created_event["event"]["id"].as_str().unwrap().to_string();
    assert!(
        created_event["notified"].as_i64().unwrap_or(0) >= 1,
        "{created_event}"
    );

    // Zawodnik widzi wydarzenie i powiadomienie personalne.
    let (status, events) = call(&app, "GET", "/api/v1/events", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{events}");
    assert!(
        events["events"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["id"] == event_id.as_str()),
        "{events}"
    );
    let (status, notes) = call(&app, "GET", "/api/v1/notifications", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{notes}");
    assert!(
        notes["notifications"]
            .as_array()
            .unwrap()
            .iter()
            .any(|row| row["kind"] == "event_new" && row["entity_type"] == "event"),
        "{notes}"
    );

    // Trener zgłasza zawodnika, zawodnik potwierdza z deklaracjami.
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

    // Wynik: dwubój i Sinclair liczone przez backend.
    let (status, result) = call(
        &app,
        "PATCH",
        &format!("/api/v1/events/{event_id}/entries/{athlete_id}"),
        Some(&admin),
        Some(json!({"status": "registered", "body_weight_kg": 64.5, "snatch_kg": 84.0, "clean_and_jerk_kg": 98.0, "place": 1})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{result}");
    assert_eq!(result["entry"]["total_kg"], 182.0, "{result}");
    assert!(
        result["entry"]["sinclair"].as_f64().unwrap_or(0.0) > 200.0,
        "{result}"
    );

    // Moje starty zawodnika zawierają wynik.
    let (status, mine) = call(&app, "GET", "/api/v1/events/mine", Some(&athlete), None).await;
    assert_eq!(status, StatusCode::OK, "{mine}");
    assert!(
        mine["entries"].as_array().unwrap().iter().any(|row| row["event"]["id"] == event_id.as_str()
            && row["entry"]["total_kg"] == 182.0),
        "{mine}"
    );

    // --- Etap 2 (6): plan startu, podpowiedzi prób i kalkulator talerzy.
    let (status, plates) = call(
        &app,
        "GET",
        "/api/v1/plate-calculator?kg=84&bar_kg=20&collar_kg=2.5",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plates}");
    assert_eq!(plates["exact"], true, "{plates}");
    let (status, start_plans) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}/start-plans"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{start_plans}");
    assert_eq!(start_plans["plans"].as_array().unwrap().len(), 1);
    assert!(
        start_plans["plans"][0]["suggestions"][0]["attempts_kg"]
            .as_array()
            .is_some_and(|attempts| attempts.len() == 3),
        "{start_plans}"
    );
    let (status, saved_plan) = call(
        &app,
        "PUT",
        &format!("/api/v1/events/{event_id}/entries/{athlete_id}/start-plan"),
        Some(&admin),
        Some(json!({
            "bar_kg": 20,
            "collar_kg": 2.5,
            "notes": "Spokojne otwarcie",
            "steps": [
                {"lift": "snatch", "kind": "warmup", "weight_kg": 40, "reps": 3, "minutes_before": 20},
                {"lift": "snatch", "kind": "warmup", "weight_kg": 60, "reps": 1, "minutes_before": 10},
                {"lift": "snatch", "kind": "attempt", "weight_kg": 78, "reps": 1},
                {"lift": "snatch", "kind": "attempt", "weight_kg": 82, "reps": 1},
                {"lift": "clean_and_jerk", "kind": "attempt", "weight_kg": 95, "reps": 1}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{saved_plan}");
    assert_eq!(saved_plan["plan"]["saved"], true);
    assert_eq!(saved_plan["plan"]["declared_snatch_kg"], 78.0);
    // Zawodnik widzi własny plan startu, ale nie może go edytować.
    let (status, my_plan) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{event_id}/start-plans"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{my_plan}");
    assert_eq!(my_plan["plans"][0]["steps"].as_array().unwrap().len(), 5);
    let (status, denied) = call(
        &app,
        "PUT",
        &format!("/api/v1/events/{event_id}/entries/{athlete_id}/start-plan"),
        Some(&athlete),
        Some(json!({"steps": []})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{denied}");

    // --- Etap 2 (10): check-in gotowości, edycja tego samego dnia, alert.
    let (status, checkin) = call(
        &app,
        "PUT",
        "/api/v1/readiness/check-in",
        Some(&athlete),
        Some(json!({
            "sleep_hours": 4.5, "sleep_quality": 2, "pain": 4, "fatigue": 5,
            "note": "TEST ból barku"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{checkin}");
    assert_eq!(checkin["checkin"]["alert"], true, "{checkin}");
    assert_eq!(checkin["notified_coach"], true, "{checkin}");
    let (status, edited) = call(
        &app,
        "PUT",
        "/api/v1/readiness/check-in",
        Some(&athlete),
        Some(json!({
            "sleep_hours": 7.5, "sleep_quality": 4, "pain": 1, "fatigue": 2, "note": ""
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{edited}");
    assert_eq!(edited["checkin"]["alert"], false, "{edited}");
    let (status, readiness) = call(
        &app,
        "GET",
        "/api/v1/readiness/me?days=30",
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{readiness}");
    assert_eq!(
        readiness["history"].as_array().unwrap().len(),
        1,
        "jeden check-in na dzień: {readiness}"
    );
    let (status, coach_alerts) = call(&app, "GET", "/api/v1/alerts", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{coach_alerts}");

    // --- Etap 2 (7): propozycja progresji i akceptacja jednym tapnięciem.
    // Zaliczone serie rwania z dziennika + plan na jutro z tym ćwiczeniem.
    let tomorrow = (rules::warsaw_now().date_naive() + chrono::Duration::days(1))
        .format("%Y-%m-%d")
        .to_string();
    let (status, future_plan) = call(
        &app,
        "POST",
        "/api/v1/plans",
        Some(&admin),
        Some(json!({"name": "Progresja TEST", "kind": "day"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{future_plan}");
    let future_plan_id = future_plan["id"].as_str().unwrap().to_string();
    let (status, _) = call(
        &app,
        "PUT",
        &format!("/api/v1/plans/{future_plan_id}/items"),
        Some(&admin),
        Some(json!({"items": [
            {"exercise_id": snatch, "sets": 4, "reps": 1, "load_type": "kg", "load_value": 80, "rest_seconds": 120}
        ]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    let (status, assigned_future) = call(
        &app,
        "POST",
        &format!("/api/v1/plans/{future_plan_id}/assign"),
        Some(&admin),
        Some(json!({"date": tomorrow, "athlete_ids": [athlete_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{assigned_future}");
    let (status, logged_sets) = call(
        &app,
        "POST",
        "/api/v1/logs",
        Some(&athlete),
        Some(json!({
            "date": today,
            "wellbeing": 4,
            "sets": [
                {"exercise_id": snatch, "set_index": 1, "reps": 1, "weight_kg": 75, "success": true},
                {"exercise_id": snatch, "set_index": 2, "reps": 1, "weight_kg": 80, "success": true},
                {"exercise_id": snatch, "set_index": 3, "reps": 1, "weight_kg": 80, "success": true},
                {"exercise_id": snatch, "set_index": 4, "reps": 1, "weight_kg": 80, "success": true}
            ]
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{logged_sets}");
    let (status, generated) = call(
        &app,
        "POST",
        "/api/v1/progression/generate",
        Some(&admin),
        Some(json!({"athlete_id": athlete_id})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{generated}");
    let (status, proposals) = call(
        &app,
        "GET",
        &format!("/api/v1/progression/proposals?status=pending&athlete_id={athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{proposals}");
    let proposal = proposals["proposals"]
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["exercise_name"] == "Rwanie")
        .expect("propozycja rwania")
        .clone();
    assert_eq!(proposal["direction"], "up", "{proposal}");
    assert_eq!(proposal["current_kg"], 80.0, "{proposal}");
    assert_eq!(proposal["proposed_kg"], 81.5, "{proposal}");
    let proposal_id = proposal["id"].as_str().unwrap().to_string();
    // Zawodnik nie akceptuje własnej progresji.
    let (status, denied) = call(
        &app,
        "POST",
        &format!("/api/v1/progression/proposals/{proposal_id}/accept"),
        Some(&athlete),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::FORBIDDEN, "{denied}");
    let (status, accepted) = call(
        &app,
        "POST",
        &format!("/api/v1/progression/proposals/{proposal_id}/accept"),
        Some(&admin),
        Some(json!({})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{accepted}");
    assert_eq!(accepted["proposal"]["status"], "accepted");
    assert!(
        accepted["applied_assignments"].as_i64().unwrap_or(0) >= 1,
        "{accepted}"
    );
    // Plan na jutro zawodnika ma nowy ciężar; szablon źródłowy bez zmian.
    let (status, tomorrow_schedule) = call(
        &app,
        "GET",
        &format!("/api/v1/schedule?date={tomorrow}&athlete_id={athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{tomorrow_schedule}");
    assert!(
        tomorrow_schedule["sessions"]
            .as_array()
            .unwrap()
            .iter()
            .any(|session| {
                session["items"]
                    .as_array()
                    .unwrap()
                    .iter()
                    .any(|item| item["exercise_name"] == "Rwanie" && item["resolved_kg"] == 81.5)
            }),
        "{tomorrow_schedule}"
    );

    // Raport miesięczny (pozycja 8): podgląd, PDF i uprawnienia.
    let month = rules::warsaw_now().format("%Y-%m").to_string();
    let (status, summary) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}/monthly-report/summary?month={month}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{summary}");
    assert_eq!(summary["month"], month);
    assert!(summary["weeks"].as_array().unwrap().len() == 4, "{summary}");
    assert!(summary["sinclair_points"].is_array(), "{summary}");
    let (status, pdf) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}/monthly-report?month={month}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK);
    assert!(
        pdf.as_str().unwrap_or("").starts_with("%PDF-1.7"),
        "raport ma być plikiem PDF"
    );
    // Cudzy raport i zły miesiąc są odrzucane.
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{admin_id}/monthly-report/summary?month={month}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND);
    let (status, bad) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}/monthly-report/summary?month=2026-13"),
        Some(&admin),
        None,
    )
    .await;
    assert_ne!(status, StatusCode::OK, "{bad}");

    // Szkic nie jest widoczny dla zawodnika.
    let (status, draft) = call(
        &app,
        "POST",
        "/api/v1/events",
        Some(&admin),
        Some(json!({"name": "Szkic TEST", "starts_at": "2027-07-01T08:00:00Z", "status": "draft"})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{draft}");
    let draft_id = draft["event"]["id"].as_str().unwrap().to_string();
    let (status, _) = call(
        &app,
        "GET",
        &format!("/api/v1/events/{draft_id}"),
        Some(&athlete),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::NOT_FOUND);
}

/// Etap 1: grupy (skład + usuwanie bez kasowania zawodników), import
/// planów CSV z podglądem, eksport dziennika i historia Sinclair.
#[tokio::test]
async fn groups_import_export_and_progress_history() {
    let Ok(url) = std::env::var("DATABASE_URL") else {
        return;
    };
    if !url.to_lowercase().contains("test") {
        return;
    }
    let (_state, app) =
        slavsztanga::bootstrap(slavsztanga::config::Config::from_env().expect("konfiguracja"))
            .await
            .expect("start");
    let password = std::env::var("SUPERADMIN_PASSWORD").expect("SUPERADMIN_PASSWORD");
    let login = std::env::var("SUPERADMIN_LOGIN").unwrap_or_else(|_| "admin".into());
    let (status, session) = call(
        &app,
        "POST",
        "/api/v1/auth/login",
        None,
        Some(json!({"login": login, "password": password})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{session}");
    let admin = token_of(&session);

    let stamp = uuid::Uuid::new_v4().simple().to_string();
    let (status, created) = call(
        &app,
        "POST",
        "/api/v1/athletes",
        Some(&admin),
        Some(json!({
            "login": format!("g{}", &stamp[..10]),
            "display_name": "Grupowy Testowy",
            "sex": "male",
            "weight_category": "65"
        })),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{created}");
    let athlete_id = created["user"]["id"].as_str().unwrap().to_string();

    let (status, group) = call(
        &app,
        "POST",
        "/api/v1/groups",
        Some(&admin),
        Some(json!({"name": format!("Grupa TEST {}", &stamp[..6])})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{group}");
    let group_id = group["id"].as_str().unwrap().to_string();

    let (status, members) = call(
        &app,
        "PUT",
        &format!("/api/v1/groups/{group_id}/members"),
        Some(&admin),
        Some(json!({"athlete_ids": [athlete_id]})),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{members}");
    assert_eq!(members["athlete_count"], 1);

    let (status, groups) = call(&app, "GET", "/api/v1/groups", Some(&admin), None).await;
    assert_eq!(status, StatusCode::OK, "{groups}");
    let listed = groups
        .as_array()
        .unwrap()
        .iter()
        .find(|row| row["id"] == group_id.as_str())
        .expect("grupa na liście");
    assert_eq!(listed["athlete_count"], 1);
    assert_eq!(listed["athlete_ids"][0], athlete_id.as_str());

    // Usunięcie grupy odpina zawodnika, ale go nie kasuje.
    let (status, deleted) = call(
        &app,
        "DELETE",
        &format!("/api/v1/groups/{group_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{deleted}");
    assert_eq!(deleted["detached_athletes"], 1);
    let (status, athlete) = call(
        &app,
        "GET",
        &format!("/api/v1/athletes/{athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{athlete}");
    assert!(athlete["group_id"].is_null(), "{athlete}");

    // Import planów: podgląd nie zapisuje, import tworzy plan z pozycjami.
    use base64::Engine;
    let csv = "plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi\n\
               Import TEST;Rwanie;5;2;70;procent;;120;technika\n\
               Import TEST;Zarzut + podrzut;4;2;80;procent;;180;\n";
    let payload = json!({
        "filename": "plan.csv",
        "content_base64": base64::engine::general_purpose::STANDARD.encode(csv),
    });
    let (status, preview) = call(
        &app,
        "POST",
        "/api/v1/plans/import/preview",
        Some(&admin),
        Some(payload.clone()),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{preview}");
    assert_eq!(preview["valid_rows"], 2);
    assert_eq!(preview["errors"].as_array().unwrap().len(), 0);
    let (status, imported) = call(
        &app,
        "POST",
        "/api/v1/plans/import",
        Some(&admin),
        Some(payload),
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{imported}");
    assert_eq!(imported["imported_plans"], 1);
    let imported_id = imported["created"][0]["id"].as_str().unwrap().to_string();
    let (status, plan) = call(
        &app,
        "GET",
        &format!("/api/v1/plans/{imported_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{plan}");
    assert_eq!(plan["items"].as_array().unwrap().len(), 2);
    assert_eq!(plan["items"][0]["percent_basis"], "snatch");

    // Błędny import jest odrzucany w całości z polskim komunikatem.
    let bad = json!({
        "filename": "zly.csv",
        "content_base64": base64::engine::general_purpose::STANDARD
            .encode("plan;ćwiczenie;serie;powtórzenia;obciążenie\nX;Nie ma;5;2;70\n"),
    });
    let (status, rejected) = call(
        &app,
        "POST",
        "/api/v1/plans/import",
        Some(&admin),
        Some(bad),
    )
    .await;
    assert_eq!(status, StatusCode::UNPROCESSABLE_ENTITY, "{rejected}");

    // Eksport dziennika (pusty dziennik = sam nagłówek) i historia formy.
    let (status, exported) = call(
        &app,
        "GET",
        &format!("/api/v1/journal/export?athlete_id={athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{exported}");
    assert!(
        exported["csv"]
            .as_str()
            .unwrap()
            .contains("data;zawodnik;ćwiczenie")
    );
    let (status, progress) = call(
        &app,
        "GET",
        &format!("/api/v1/progress?athlete_id={athlete_id}"),
        Some(&admin),
        None,
    )
    .await;
    assert_eq!(status, StatusCode::OK, "{progress}");
    assert!(progress["sinclair_history"].is_array());
    assert!(progress["attendance"].is_array());
}
