use super::*;

/// Seed każdej sekcji tylko raz w życiu bazy: marker w
/// platform_settings (migracja 038 ustawia je istniejącym bazom).
/// Usunięte ćwiczenie/konto TEST/klub nie wskrzesza przy restarcie.
async fn seed_once<F, Fut>(pool: &Db, key: &str, run: F) -> anyhow::Result<()>
where
    F: FnOnce() -> Fut,
    Fut: std::future::Future<Output = anyhow::Result<()>>,
{
    let done: Option<String> = dbq!(
        scalar_opt,
        pool pool,
        "select key from platform_settings where key = $1",
        key
    )?;
    if done.is_some() {
        return Ok(());
    }
    run().await?;
    dbq!(
        execute,
        pool pool,
        "insert into platform_settings (key, value) values ($1, $2) on conflict (key) do nothing",
        key,
        sqlx::types::Json(json!(true))
    )?;
    Ok(())
}

pub async fn run(pool: &Db, config: &Config) -> anyhow::Result<()> {
    seed_once(pool, "seed:tags", || seed_tags(pool)).await?;
    seed_once(pool, "seed:exercises", || seed_exercises(pool)).await?;
    seed_once(pool, "seed:achievements", || seed_achievements(pool)).await?;
    seed_once(pool, "seed:settings", || seed_settings(pool)).await?;
    seed_once(pool, "seed:owner", || seed_owner(pool, config)).await?;
    // Konta TEST: marker dopiero po faktycznym zaseedowaniu, żeby
    // włączenie SEED_TEST_DATA na świeżym stagingu nadal działało;
    // produkcja nigdy nie seeduje (i ENVIRONMENT jest walidowane).
    if config.seed_test_data && config.environment != "production" {
        seed_once(pool, "seed:test_accounts", || {
            seed_test_accounts(pool, config)
        })
        .await?;
    } else if config.seed_test_data {
        tracing::warn!("SEED_TEST_DATA=true na produkcji — pomijam konta TEST");
    }
    seed_once(pool, "seed:default_club", || seed_default_club(pool)).await?;
    Ok(())
}

/// Konta TEST wyłącznie dla stagingu/dev: SEED_TEST_DATA=true i środowisko
/// inne niż produkcja. Na produkcji flaga jest ignorowana z ostrzeżeniem,
/// żeby dane testowe nigdy nie wymieszały się z prawdziwymi.
pub(super) async fn seed_test_accounts(pool: &Db, config: &Config) -> anyhow::Result<()> {
    if !config.seed_test_data {
        return Ok(());
    }
    if config.environment == "production" {
        tracing::warn!("SEED_TEST_DATA=true na produkcji — pomijam konta TEST");
        return Ok(());
    }
    let password = config.seed_test_password.as_deref().unwrap_or("Test12345x");
    if !password_ok(password) {
        return Err(anyhow!(
            "SEED_TEST_PASSWORD musi spełniać reguły hasła (min. 10 znaków, litera i cyfra)"
        ));
    }
    let hash = auth::hash_password(password).map_err(|err| anyhow!(err.to_string()))?;
    for (login, name, role, sex, athlete_profile) in [
        ("test-trener", "TEST Trener", "coach", "male", false),
        ("test-zawodnik", "TEST Zawodnik", "athlete", "male", true),
        (
            "test-zawodniczka",
            "TEST Zawodniczka",
            "athlete",
            "female",
            true,
        ),
    ] {
        dbq!(
            execute,
            pool pool,
            r#"insert into users (login, password_hash, display_name, role, roles, sex, has_athlete_profile)
               values ($1, $2, $3, $4, $5, $6, $7)
               on conflict (login) do nothing"#,
            login,
            hash,
            name,
            role,
            if athlete_profile && role != "athlete" {
                format!("{role},athlete")
            } else {
                role.to_string()
            },
            sex,
            athlete_profile
        )?;
    }
    // Zawodnicy TEST pod trenerem TEST, w jego grupie TEST.
    let coach_id: Uuid = dbq!(
        scalar_one,
        pool pool,
        "select id from users where login = 'test-trener'"
    )?;
    let group_id: Uuid = match dbq!(
        scalar_opt,
        pool pool,
        "select id from groups where coach_id = $1 and name = 'TEST Grupa'",
        coach_id
    )? {
        Some(id) => id,
        None => {
            let inserted: Option<Uuid> = dbq!(
                scalar_opt,
                pool pool,
                "insert into groups (coach_id, name) values ($1, 'TEST Grupa') on conflict do nothing returning id",
                coach_id
            )?;
            match inserted {
                Some(id) => id,
                None => dbq!(
                    scalar_one,
                    pool pool,
                    "select id from groups where coach_id = $1 and name = 'TEST Grupa'",
                    coach_id
                )?,
            }
        }
    };
    for login in ["test-zawodnik", "test-zawodniczka"] {
        let athlete_id: Uuid = dbq!(
            scalar_one,
            pool pool,
            "select id from users where login = $1",
            login
        )?;
        dbq!(
            execute,
            pool pool,
            r#"insert into athletes (user_id, coach_id, group_id) values ($1, $2, $3)
               on conflict (user_id) do nothing"#,
            athlete_id,
            coach_id,
            group_id
        )?;
        dbq!(
            execute,
            pool pool,
            "insert into athlete_groups (athlete_id, group_id) values ($1, $2) \
             on conflict (athlete_id, group_id) do nothing",
            athlete_id,
            group_id
        )?;
    }
    tracing::info!("konta TEST stagingu są gotowe (test-trener, test-zawodnik, test-zawodniczka)");
    Ok(())
}

pub(super) async fn seed_tags(pool: &Db) -> anyhow::Result<()> {
    for tag in TAGS {
        dbq!(execute, pool pool, r#"insert into tags (name, seed_key) values ($1, $2)
               on conflict do nothing"#, tag.name, tag.key)?;
    }
    Ok(())
}

pub(super) async fn seed_exercises(pool: &Db) -> anyhow::Result<()> {
    for exercise in EXERCISES {
        let inserted: Option<Uuid> = dbq!(scalar_opt, pool pool, r#"insert into exercises (name, category, record_lift, seed_key)
               values ($1, $2, $3, $4)
               on conflict do nothing
               returning id"#, exercise.name, exercise.category, exercise.record_lift, exercise.key)?;
        let id = match inserted {
            Some(id) => id,
            None => {
                dbq!(scalar_one, pool pool, "select id from exercises where seed_key = $1", exercise.key)?
            }
        };
        let links: i64 = dbq!(scalar_one, pool pool, "select count(*) from exercise_tags where exercise_id = $1", id)?;
        if links == 0 {
            for tag_key in exercise.tags {
                let tag_id: Uuid = dbq!(scalar_one, pool pool, "select id from tags where seed_key = $1", tag_key)?;
                dbq!(execute, pool pool, r#"insert into exercise_tags (exercise_id, tag_id) values ($1, $2)
                       on conflict do nothing"#, id, tag_id)?;
            }
        }
    }
    Ok(())
}

pub(super) async fn seed_achievements(pool: &Db) -> anyhow::Result<()> {
    let mut rows: Vec<AchievementSeed> = Vec::new();
    let mut order = 10_i32;
    for kg in [60, 70, 80, 90, 100] {
        rows.push(AchievementSeed {
            key: format!("snatch-{kg}"),
            name: format!("Rwanie {kg} kg"),
            description: format!("Rekord życiowy w rwaniu sięga {kg} kg."),
            category: "rekordy".into(),
            rule: json!({"type": "snatch_kg", "threshold": kg}),
            sort: order,
        });
        order += 1;
    }
    for kg in [60, 70, 80, 90, 100] {
        rows.push(AchievementSeed {
            key: format!("caj-{kg}"),
            name: format!("Podrzut {kg} kg"),
            description: format!("Rekord życiowy w podrzucie sięga {kg} kg."),
            category: "rekordy".into(),
            rule: json!({"type": "clean_and_jerk_kg", "threshold": kg}),
            sort: order,
        });
        order += 1;
    }
    for kg in (100..=300).step_by(10) {
        rows.push(AchievementSeed {
            key: format!("total-{kg}"),
            name: format!("Dwubój {kg} kg"),
            description: format!("Suma rwania i podrzutu sięga {kg} kg."),
            category: "rekordy".into(),
            rule: json!({"type": "total_kg", "threshold": kg}),
            sort: order,
        });
        order += 1;
    }
    for count in [10, 25, 50] {
        rows.push(AchievementSeed {
            key: format!("streak-{count}"),
            name: format!("{count} treningów z rzędu"),
            description: format!("{count} obecności z rzędu na poniedziałek, środę i piątek."),
            category: "regularnosc".into(),
            rule: json!({"type": "streak", "count": count}),
            sort: order,
        });
        order += 1;
    }
    rows.push(AchievementSeed {
        key: "sessions-100".into(),
        name: "100 treningów".into(),
        description: "Sto zapisanych treningów w dzienniku.".into(),
        category: "regularnosc".into(),
        rule: json!({"type": "sessions", "count": 100}),
        sort: order,
    });
    order += 1;
    for points in [200, 225, 250, 275, 300] {
        rows.push(AchievementSeed {
            key: format!("sinclair-{points}"),
            name: format!("Sinclair {points}"),
            description: format!("Punkty Sinclaira sięgają {points}."),
            category: "sinclair".into(),
            rule: json!({"type": "sinclair", "points": points}),
            sort: order,
        });
        order += 1;
    }
    rows.push(AchievementSeed {
        key: "first-session".into(),
        name: "Pierwszy trening".into(),
        description: "Pierwszy zapisany trening.".into(),
        category: "pierwsze".into(),
        rule: json!({"type": "first_session"}),
        sort: order,
    });
    order += 1;
    rows.push(AchievementSeed {
        key: "first-record".into(),
        name: "Pierwszy rekord".into(),
        description: "Pierwszy zapisany rekord życiowy.".into(),
        category: "pierwsze".into(),
        rule: json!({"type": "first_record"}),
        sort: order,
    });
    order += 1;
    rows.push(AchievementSeed {
        key: "full-week".into(),
        name: "Pierwszy pełny tydzień".into(),
        description: "Obecność w poniedziałek, środę i piątek tego samego tygodnia.".into(),
        category: "pierwsze".into(),
        rule: json!({"type": "full_week"}),
        sort: order,
    });

    for row in rows {
        dbq!(execute, pool pool, r#"insert into achievements (seed_key, name, description, category, rule, sort_order)
               values ($1, $2, $3, $4, $5, $6)
               on conflict (seed_key) do nothing"#, row.key, row.name, row.description, row.category, sqlx::types::Json(row.rule), row.sort)?;
    }
    Ok(())
}

pub(super) struct AchievementSeed {
    pub(super) key: String,
    pub(super) name: String,
    pub(super) description: String,
    pub(super) category: String,
    pub(super) rule: Value,
    pub(super) sort: i32,
}

pub(super) async fn seed_settings(pool: &Db) -> anyhow::Result<()> {
    let settings = [
        ("platform_name", json!("SlavSztanga")),
        ("club_name", json!("CKS Slavia Ruda Śląska")),
        ("club_url", json!("https://cksslavia.vercel.app")),
        ("training_start", json!("15:00")),
        ("training_end", json!("18:00")),
        ("reminder_enabled", json!(true)),
        ("reminder_hour", json!(20)),
        ("reminder_minute", json!(0)),
        (
            "default_plan_visibility",
            json!("today_and_tomorrow_after_18"),
        ),
    ];
    for (key, value) in settings {
        dbq!(execute, pool pool, r#"insert into platform_settings (key, value) values ($1, $2)
               on conflict (key) do nothing"#, key, sqlx::types::Json(value))?;
    }
    Ok(())
}

pub(super) async fn seed_owner(pool: &Db, config: &Config) -> anyhow::Result<()> {
    let existing: Option<Uuid> = dbq!(scalar_opt, pool pool, "select id from users where role = 'superadmin' order by created_at limit 1")?;
    let user_id = if let Some(id) = existing {
        id
    } else {
        if !password_ok(&config.superadmin_password) {
            return Err(anyhow!(
                "pierwsze uruchomienie wymaga SUPERADMIN_PASSWORD (min. 10 znaków, litera i cyfra)"
            ));
        }
        let hash = auth::hash_password(&config.superadmin_password)
            .map_err(|err| anyhow!(err.to_string()))?;
        let name = config.superadmin_name.trim();
        let name = if name.chars().count() < 2 {
            "Superadmin"
        } else {
            name
        };
        // Równoległe bootstrapy (testy na wspólnej bazie) mogą wstawiać
        // superadmina jednocześnie — konflikt loginu nie jest błędem,
        // bierzemy istniejące konto.
        let inserted: Option<Uuid> = dbq!(scalar_opt, pool pool, r#"insert into users
               (login, password_hash, display_name, role, roles, sex, has_athlete_profile)
               values ($1, $2, $3, 'superadmin', 'superadmin,coach,athlete', $4, true)
               on conflict (login) do nothing
               returning id"#, &config.superadmin_login, hash, name, &config.superadmin_sex)?;
        match inserted {
            Some(id) => id,
            None => {
                dbq!(scalar_one, pool pool, "select id from users where login = $1", &config.superadmin_login)?
            }
        }
    };
    ensure_owner_athlete(pool, user_id).await?;
    Ok(())
}

pub(super) async fn ensure_owner_athlete(pool: &Db, user_id: Uuid) -> anyhow::Result<()> {
    dbq!(execute, pool pool, "update users set has_athlete_profile = true, roles = case when roles = '' then 'athlete' when (',' || roles || ',') like '%,athlete,%' then roles else roles || ',athlete' end where id = $1", user_id)?;
    let group_id: Uuid = match dbq!(scalar_opt, pool pool, "select id from groups where coach_id = $1 order by created_at limit 1", user_id)?
    {
        Some(id) => id,
        None => {
            // Wyścig równoległych bootstrapów: konflikt unikalnej nazwy
            // grupy trenera nie jest błędem, bierzemy istniejącą grupę.
            let inserted: Option<Uuid> = dbq!(scalar_opt, pool pool, r#"insert into groups (coach_id, name) values ($1, 'CKS Slavia Ruda Śląska')
                   on conflict do nothing
                   returning id"#, user_id)?;
            match inserted {
                Some(id) => id,
                None => {
                    dbq!(scalar_one, pool pool, "select id from groups where coach_id = $1 order by created_at limit 1", user_id)?
                }
            }
        }
    };
    dbq!(execute, pool pool, r#"insert into athletes (user_id, coach_id, group_id)
           values ($1, $1, $2)
           on conflict (user_id) do nothing"#, user_id, group_id)?;
    // Grupa główna jest też członkostwem (migracja 032); przy
    // istniejącym profilu bierzemy jego bieżącą grupę główną.
    dbq!(execute, pool pool, r#"insert into athlete_groups (athlete_id, group_id)
           select user_id, group_id from athletes
           where user_id = $1 and group_id is not null
           on conflict (athlete_id, group_id) do nothing"#, user_id)?;
    Ok(())
}

/// Klub startowy CKS Slavia (migracja 014 tworzy go i przypisuje istniejące
/// konta; tu domykamy świeże instalacje: właściciel jest adminem klubu,
/// konta TEST trenerem/zawodnikami, grupy i profile mają club_id).
/// Nowych kont produkcyjnych NIE dopisujemy automatycznie — przynależność
/// nadaje panel klubu / tworzenie konta.
pub(super) async fn seed_default_club(pool: &Db) -> anyhow::Result<()> {
    dbq!(
        execute,
        pool pool,
        r#"insert into clubs (name, city)
           select 'CKS Slavia Ruda Śląska', 'Ruda Śląska'
           where not exists (select 1 from clubs where lower(name) = lower('CKS Slavia Ruda Śląska'))"#
    )?;
    let club_id: Uuid = dbq!(
        scalar_one,
        pool pool,
        "select id from clubs where lower(name) = lower('CKS Slavia Ruda Śląska')"
    )?;
    // Właściciel (superadmin) = admin klubu.
    dbq!(
        execute,
        pool pool,
        r#"insert into club_members (club_id, user_id, club_role)
           select $1, id, 'club_admin' from users where role = 'superadmin'
           on conflict (club_id, user_id) do nothing"#,
        club_id
    )?;
    // Konta TEST (tylko staging/dev, seed_test_accounts już je utworzył).
    for (login, club_role) in [
        ("test-trener", "coach"),
        ("test-zawodnik", "athlete"),
        ("test-zawodniczka", "athlete"),
    ] {
        dbq!(
            execute,
            pool pool,
            r#"insert into club_members (club_id, user_id, club_role)
               select $1, id, $3 from users where login = $2
               on conflict (club_id, user_id) do nothing"#,
            club_id,
            login,
            club_role
        )?;
    }
    dbq!(
        execute,
        pool pool,
        "update athletes set club_id = $1 where club_id is null and user_id in (select user_id from club_members where club_id = $1)",
        club_id
    )?;
    dbq!(
        execute,
        pool pool,
        "update groups set club_id = $1 where club_id is null and coach_id in (select user_id from club_members where club_id = $1)",
        club_id
    )?;
    Ok(())
}
