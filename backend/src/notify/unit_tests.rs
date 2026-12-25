#[cfg(test)]
mod tests {
    use super::super::{
        EntityRef, WeeklySummaryData, audience_for_kind, clean_env_value, club_record_check,
        fcm_error_code, fcm_message_payload, fcm_token_dead, format_weekly_summary, is_club_leader,
        normalize_private_key, previous_week_start, sinclair_x100, weekly_summary_for_coach,
    };
    use crate::rules::at_warsaw;
    use chrono::NaiveDate;
    use uuid::Uuid;

    #[test]
    fn audience_classifies_kinds_by_role() {
        for kind in [
            "plan",
            "plan_tomorrow",
            "program",
            "reminder",
            "announcement",
            "comment",
            "achievement",
            "event_new",
            "event_entry",
            "event_changed",
            "event_cancelled",
            "event_deadline",
            "event_soon",
            "event_result",
            "start_plan",
            "progression",
            "session_confirmation",
        ] {
            assert_eq!(audience_for_kind(kind), "athlete", "{kind}");
        }
        for kind in [
            "plan_request",
            "presence",
            "question",
            "event_confirmation",
            "alert",
            "club_record",
            "weekly_summary",
            "test",
            "system",
            "nieznany_kind",
        ] {
            assert_eq!(audience_for_kind(kind), "coach", "{kind}");
        }
    }

    #[test]
    fn deep_links_point_at_views() {
        let date = NaiveDate::from_ymd_opt(2026, 12, 15).expect("data");
        let id = Uuid::new_v4();
        assert_eq!(
            EntityRef::plan_assignment(id, date).deep_link,
            "/today?date=2026-12-15"
        );
        assert_eq!(
            EntityRef::workout_log(id).deep_link,
            format!("/history/{id}")
        );
        assert_eq!(EntityRef::achievement(id).entity_type, "achievement");
    }

    #[test]
    fn private_key_normalization_accepts_env_variants() {
        let pem = normalize_private_key(
            "\"-----BEGIN PRIVATE KEY-----\\nABC\\n-----END PRIVATE KEY-----\"",
        );
        assert!(
            pem.starts_with("-----BEGIN PRIVATE KEY-----\nABC\n"),
            "{pem}"
        );
        let bare = normalize_private_key("QUJD");
        assert_eq!(
            bare,
            "-----BEGIN PRIVATE KEY-----\nQUJD\n-----END PRIVATE KEY-----\n"
        );
        assert_eq!(clean_env_value("  \"slav-sztanga\" "), "slav-sztanga");
    }

    #[test]
    fn only_unregistered_kills_token() {
        let dead = r#"{"error":{"code":404,"status":"UNREGISTERED"}}"#;
        let project =
            r#"{"error":{"code":404,"status":"NOT_FOUND","message":"project not found"}}"#;
        let mismatch = r#"{"error":{"code":403,"status":"SENDER_ID_MISMATCH"}}"#;
        assert!(fcm_token_dead(dead));
        assert!(!fcm_token_dead(project));
        assert!(!fcm_token_dead(mismatch));
        assert_eq!(
            fcm_error_code(mismatch).as_deref(),
            Some("SENDER_ID_MISMATCH")
        );
        assert_eq!(fcm_error_code("nie-json"), None);
    }

    #[test]
    fn club_leader_must_beat_best_other() {
        assert!(is_club_leader(280.5, Some(280.4)));
        assert!(!is_club_leader(280.5, Some(280.5)));
        assert!(!is_club_leader(280.5, Some(281.0)));
        // Jedyny sklasyfikowany zawodnik klubu prowadzi.
        assert!(is_club_leader(280.5, None));
        assert_eq!(sinclair_x100(280.504), 28050);
        assert_eq!(sinclair_x100(280.505), 28051);
    }

    #[test]
    fn weekly_summary_runs_monday_from_seven_warsaw() {
        // 2026-12-21 to poniedziałek, 2026-12-22 wtorek.
        assert_eq!(previous_week_start(at_warsaw(2026, 12, 21, 6, 59)), None);
        assert_eq!(
            previous_week_start(at_warsaw(2026, 12, 21, 7, 0)),
            NaiveDate::from_ymd_opt(2026, 12, 14)
        );
        assert_eq!(
            previous_week_start(at_warsaw(2026, 12, 21, 23, 30)),
            NaiveDate::from_ymd_opt(2026, 12, 14)
        );
        assert_eq!(previous_week_start(at_warsaw(2026, 12, 22, 7, 0)), None);
    }

    #[test]
    fn weekly_summary_text_is_polish_and_complete() {
        let summary = format_weekly_summary(&WeeklySummaryData {
            week_start: NaiveDate::from_ymd_opt(2026, 12, 14).expect("data"),
            week_end: NaiveDate::from_ymd_opt(2026, 12, 20).expect("data"),
            trained: vec![("Jan Kowalski".into(), 3), ("Anna Nowak".into(), 1)],
            not_trained: vec!["Piotr Zieliński".into()],
            absences: vec![("Anna Nowak".into(), 1)],
            new_records: vec![
                ("Jan Kowalski".into(), "snatch".into(), 84.0),
                ("Anna Nowak".into(), "clean_and_jerk".into(), 62.5),
            ],
        });
        assert!(
            summary.contains("Podsumowanie tygodnia 14.12.2026–20.12.2026"),
            "{summary}"
        );
        assert!(summary.contains("Jan Kowalski (3 treningi)"), "{summary}");
        assert!(summary.contains("Anna Nowak (1 trening)"), "{summary}");
        assert!(
            summary.contains("Bez zapisanego treningu: Piotr Zieliński."),
            "{summary}"
        );
        assert!(
            summary.contains("Opuszczenia: Anna Nowak (1)."),
            "{summary}"
        );
        assert!(summary.contains("rwanie 84 kg"), "{summary}");
        assert!(summary.contains("podrzut 62,5 kg"), "{summary}");

        let empty = format_weekly_summary(&WeeklySummaryData {
            week_start: NaiveDate::from_ymd_opt(2026, 12, 14).expect("data"),
            week_end: NaiveDate::from_ymd_opt(2026, 12, 20).expect("data"),
            trained: Vec::new(),
            not_trained: Vec::new(),
            absences: Vec::new(),
            new_records: Vec::new(),
        });
        assert!(empty.contains("nikt nie zapisał treningu"), "{empty}");
        assert!(empty.contains("brak oznaczonych nieobecności"), "{empty}");
        assert!(empty.contains("Nowe rekordy: brak."), "{empty}");
    }

    /// Rekord klubu (dedup, wszyscy członkowie) i podsumowanie tygodniowe
    /// (treść + dedup) na świeżej bazie SQLite z kontami TEST z seeda.
    #[tokio::test]
    async fn club_record_and_weekly_summary_flow_sqlite() {
        let dir = std::env::temp_dir().join(format!("slavsztanga-notify-{}", Uuid::new_v4()));
        std::fs::create_dir_all(&dir).expect("katalog testu");
        let db_path = dir.join("notify.sqlite");
        let config =
            crate::config::Config::for_test(format!("sqlite:{}?mode=rwc", db_path.display()));
        let (state, _app) = crate::bootstrap(config).await.expect("start");
        let pool = &state.pool;

        let user_id = |login: &'static str| {
            let pool = pool.clone();
            async move {
                dbq!(
                    scalar_one,
                    pool & pool,
                    "select id from users where login = $1",
                    login
                )
                .expect("użytkownik TEST")
            }
        };
        let coach_id: Uuid = user_id("test-trener").await;
        let athlete_id: Uuid = user_id("test-zawodnik").await;
        let athlete_f_id: Uuid = user_id("test-zawodniczka").await;
        let baseline = NaiveDate::from_ymd_opt(2026, 12, 1).expect("data");
        let week_day = NaiveDate::from_ymd_opt(2026, 12, 16).expect("data");

        for (owner, lift, kg, date) in [
            (athlete_id, "snatch", 80.0, baseline),
            (athlete_id, "clean_and_jerk", 100.0, baseline),
            (athlete_id, "back_squat", 100.0, baseline),
            (athlete_f_id, "snatch", 60.0, baseline),
            (athlete_f_id, "clean_and_jerk", 80.0, baseline),
        ] {
            dbq!(
                execute,
                pool pool,
                "insert into personal_records (athlete_id, lift, weight_kg, achieved_on) values ($1, $2, $3, $4)",
                owner,
                lift,
                kg,
                date
            )
            .expect("rekord");
        }
        for (owner, kg) in [(athlete_id, 65.0), (athlete_f_id, 55.0)] {
            dbq!(
                execute,
                pool pool,
                "insert into body_weight_entries (athlete_id, weight_kg, recorded_on) values ($1, $2, $3)",
                owner,
                kg,
                baseline
            )
            .expect("masa ciała");
        }

        let club_notifications = |pool: crate::state::Db| async move {
            let count: i64 = dbq!(
                scalar_one,
                pool & pool,
                "select count(*) from notifications where kind = 'club_record'"
            )
            .expect("liczba powiadomień");
            count
        };
        let members: i64 = dbq!(scalar_one, pool pool, "select count(*) from club_members")
            .expect("członkowie klubu");
        assert!(members >= 4, "członkowie klubu: {members}");

        // Zawodnik prowadzi w Sinclairze — powiadomienie do całego klubu,
        // ponowne sprawdzenie tego samego wyniku jest deduplikowane.
        club_record_check(&state, athlete_id).await.expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members);
        club_record_check(&state, athlete_id).await.expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members);
        // Zawodniczka z niższym wynikiem nie ogłasza rekordu.
        club_record_check(&state, athlete_f_id)
            .await
            .expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members);
        // Po pobiciu wyniku klubu ogłaszamy nowy rekord (znów cały klub).
        for (lift, kg) in [("snatch", 90.0), ("clean_and_jerk", 110.0)] {
            dbq!(
                execute,
                pool pool,
                "insert into personal_records (athlete_id, lift, weight_kg, achieved_on) values ($1, $2, $3, $4)",
                athlete_f_id,
                lift,
                kg,
                baseline
            )
            .expect("rekord zawodniczki");
        }
        club_record_check(&state, athlete_f_id)
            .await
            .expect("check");
        assert_eq!(club_notifications(state.pool.clone()).await, members * 2);

        // Dane tygodnia 14–20.12.2026 dla podsumowania trenera TEST.
        dbq!(
            execute,
            pool pool,
            "insert into workout_logs (athlete_id, session_date) values ($1, $2)",
            athlete_id,
            week_day
        )
        .expect("dziennik");
        dbq!(
            execute,
            pool pool,
            "insert into attendance (athlete_id, session_date, present, marked_by) values ($1, $2, $3, $4)",
            athlete_f_id,
            week_day,
            false,
            coach_id
        )
        .expect("nieobecność");
        // Nowy rekord tygodnia (82 > 80 sprzed tygodnia) i słabszy wpis
        // historyczny (90 < 100), który nowym rekordem nie jest.
        for (lift, kg) in [("snatch", 82.0), ("back_squat", 90.0)] {
            dbq!(
                execute,
                pool pool,
                "insert into personal_records (athlete_id, lift, weight_kg, achieved_on) values ($1, $2, $3, $4)",
                athlete_id,
                lift,
                kg,
                week_day
            )
            .expect("rekord tygodnia");
        }

        let week_start = NaiveDate::from_ymd_opt(2026, 12, 14).expect("data");
        let week_end = NaiveDate::from_ymd_opt(2026, 12, 20).expect("data");
        weekly_summary_for_coach(&state, coach_id, week_start, week_end)
            .await
            .expect("podsumowanie");
        let summary: String = dbq!(
            scalar_one,
            pool pool,
            "select summary from weekly_summaries where coach_id = $1 and week_start = $2",
            coach_id,
            week_start
        )
        .expect("treść podsumowania");
        assert!(summary.contains("TEST Zawodnik (1 trening)"), "{summary}");
        assert!(
            summary.contains("Bez zapisanego treningu: TEST Zawodniczka."),
            "{summary}"
        );
        assert!(
            summary.contains("Opuszczenia: TEST Zawodniczka (1)."),
            "{summary}"
        );
        assert!(summary.contains("rwanie 82 kg"), "{summary}");
        assert!(!summary.contains("przysiad tylny 90 kg"), "{summary}");

        // Dedup: drugie generowanie nie dokłada wiersza ani powiadomienia.
        weekly_summary_for_coach(&state, coach_id, week_start, week_end)
            .await
            .expect("podsumowanie dedup");
        let summaries: i64 = dbq!(
            scalar_one,
            pool pool,
            "select count(*) from weekly_summaries where coach_id = $1",
            coach_id
        )
        .expect("liczba podsumowań");
        assert_eq!(summaries, 1);
        let weekly_notifications: i64 = dbq!(
            scalar_one,
            pool pool,
            "select count(*) from notifications where kind = 'weekly_summary' and user_id = $1",
            coach_id
        )
        .expect("powiadomienia tygodniowe");
        assert_eq!(weekly_notifications, 1);
    }

    #[test]
    fn fcm_payload_keeps_kind_and_deep_link() {
        let id = Uuid::nil();
        let entity = EntityRef::workout_log(id);
        let payload = fcm_message_payload(
            "device-token",
            "Zapisano trening",
            "Rwanie 5×2",
            "plan",
            Some(&entity),
        );
        let message = &payload["message"];
        assert_eq!(message["token"], "device-token");
        assert_eq!(message["data"]["kind"], "plan");
        assert_eq!(message["data"]["deep_link"], format!("/history/{id}"));
        assert_eq!(message["android"]["notification"]["channel_id"], "alerts");
        assert_eq!(message["android"]["priority"], "HIGH");
    }
}
