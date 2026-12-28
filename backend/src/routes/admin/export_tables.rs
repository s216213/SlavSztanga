use super::*;
use chrono::{DateTime, NaiveDate, Utc};
use serde::Serialize;

/// Tabele domenowe dokładane do eksportu admina (kluby, wydarzenia,
/// programy, zgłoszenia rekordów, harmonogram, progresje itd.).
/// Sekretów i danych operacyjnych tu nie ma — patrz `export_scope`
/// w głównym eksporcie.
macro_rules! export_table {
    ($fn_name:ident, $row:ident, $sql:literal, $( $field:ident : $ty:ty ),+ $(,)?) => {
        #[derive(sqlx::FromRow, Serialize)]
        struct $row {
            $( $field: $ty, )+
        }
        async fn $fn_name(state: &AppState) -> Result<Value, AppError> {
            let rows = dbq!(fetch_all, pool & state.pool, $row, $sql)?;
            Ok(serde_json::to_value(rows).unwrap_or_else(|_| json!([])))
        }
    };
}

export_table!(
    clubs,
    ClubExport,
    "select id, name, city, address, description, archived_at, created_at, updated_at from clubs order by name",
    id: Uuid,
    name: String,
    city: String,
    address: String,
    description: String,
    archived_at: Option<DateTime<Utc>>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    club_members,
    ClubMemberExport,
    "select club_id, user_id, club_role, created_at from club_members order by club_id, user_id",
    club_id: Uuid,
    user_id: Uuid,
    club_role: String,
    created_at: DateTime<Utc>
);
export_table!(
    events,
    EventExport,
    r#"select id, coach_id, name, kind, starts_at, ends_at, location, organizer,
              description, url, registration_deadline, categories, status, visibility,
              group_id, departure_at, departure_place, archived_at, created_at, updated_at
       from events order by starts_at"#,
    id: Uuid,
    coach_id: Uuid,
    name: String,
    kind: String,
    starts_at: DateTime<Utc>,
    ends_at: Option<DateTime<Utc>>,
    location: String,
    organizer: String,
    description: String,
    url: Option<String>,
    registration_deadline: Option<DateTime<Utc>>,
    categories: String,
    status: String,
    visibility: String,
    group_id: Option<Uuid>,
    departure_at: Option<DateTime<Utc>>,
    departure_place: String,
    archived_at: Option<DateTime<Utc>>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    event_entries,
    EventEntryExport,
    r#"select event_id, athlete_id, status, weight_category, declared_snatch_kg,
              declared_clean_and_jerk_kg, body_weight_kg, snatch_kg, clean_and_jerk_kg,
              place, note, withdrawal_requested_at, created_at, updated_at
       from event_entries order by event_id, athlete_id"#,
    event_id: Uuid,
    athlete_id: Uuid,
    status: String,
    weight_category: Option<String>,
    declared_snatch_kg: Option<f64>,
    declared_clean_and_jerk_kg: Option<f64>,
    body_weight_kg: Option<f64>,
    snatch_kg: Option<f64>,
    clean_and_jerk_kg: Option<f64>,
    place: Option<i32>,
    note: String,
    withdrawal_requested_at: Option<DateTime<Utc>>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    event_audience,
    EventAudienceExport,
    "select event_id, athlete_id, created_at from event_audience order by event_id, athlete_id",
    event_id: Uuid,
    athlete_id: Uuid,
    created_at: DateTime<Utc>
);
export_table!(
    event_external_participants,
    EventExternalExport,
    r#"select id, event_id, display_name, group_label, weight_category, note,
              created_by, created_at, updated_at
       from event_external_participants order by event_id, display_name"#,
    id: Uuid,
    event_id: Uuid,
    display_name: String,
    group_label: String,
    weight_category: Option<String>,
    note: String,
    created_by: Option<Uuid>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    event_start_plans,
    EventStartPlanExport,
    r#"select event_id, athlete_id, bar_kg, collar_kg, notes, updated_by,
              created_at, updated_at
       from event_start_plans order by event_id, athlete_id"#,
    event_id: Uuid,
    athlete_id: Uuid,
    bar_kg: f64,
    collar_kg: f64,
    notes: String,
    updated_by: Option<Uuid>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    event_start_steps,
    EventStartStepExport,
    r#"select id, event_id, athlete_id, lift, kind, sort_order, weight_kg, reps,
              minutes_before, note
       from event_start_steps order by event_id, athlete_id, lift, kind, sort_order"#,
    id: Uuid,
    event_id: Uuid,
    athlete_id: Uuid,
    lift: String,
    kind: String,
    sort_order: i32,
    weight_kg: f64,
    reps: i32,
    minutes_before: Option<i32>,
    note: String
);
export_table!(
    programs,
    ProgramExport,
    r#"select id, coach_id, athlete_id, group_id, name, weeks, start_date, status,
              visibility, template_id, notes, target_event_id, created_by,
              created_at, updated_at
       from programs order by created_at"#,
    id: Uuid,
    coach_id: Uuid,
    athlete_id: Option<Uuid>,
    group_id: Option<Uuid>,
    name: String,
    weeks: i32,
    start_date: NaiveDate,
    status: String,
    visibility: String,
    template_id: Option<Uuid>,
    notes: String,
    target_event_id: Option<Uuid>,
    created_by: Option<Uuid>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    program_blocks,
    ProgramBlockExport,
    r#"select id, program_id, kind, name, start_week, end_week, goal, status, sort_order
       from program_blocks order by program_id, sort_order"#,
    id: Uuid,
    program_id: Uuid,
    kind: String,
    name: String,
    start_week: i32,
    end_week: i32,
    goal: String,
    status: String,
    sort_order: i32
);
export_table!(
    program_weeks,
    ProgramWeekExport,
    r#"select id, program_id, block_id, week_no, goal, percent_delta, kg_delta,
              sets_delta, reps_delta, deload_factor, is_test
       from program_weeks order by program_id, week_no"#,
    id: Uuid,
    program_id: Uuid,
    block_id: Option<Uuid>,
    week_no: i32,
    goal: String,
    percent_delta: f64,
    kg_delta: f64,
    sets_delta: i32,
    reps_delta: i32,
    deload_factor: Option<f64>,
    is_test: bool
);
export_table!(
    record_submissions,
    RecordSubmissionExport,
    r#"select id, athlete_id, lift, weight_kg, achieved_on, status, reviewed_by,
              created_at, reviewed_at
       from record_submissions order by created_at"#,
    id: Uuid,
    athlete_id: Uuid,
    lift: String,
    weight_kg: f64,
    achieved_on: NaiveDate,
    status: String,
    reviewed_by: Option<Uuid>,
    created_at: DateTime<Utc>,
    reviewed_at: Option<DateTime<Utc>>
);
export_table!(
    training_schedule,
    TrainingScheduleExport,
    r#"select id, club_id, group_id, weekday, start_time, end_time, active,
              created_by, created_at, updated_at
       from training_schedule order by club_id, weekday, start_time"#,
    id: Uuid,
    club_id: Uuid,
    group_id: Option<Uuid>,
    weekday: i16,
    start_time: String,
    end_time: String,
    active: bool,
    created_by: Option<Uuid>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    progression_proposals,
    ProgressionExport,
    r#"select id, coach_id, athlete_id, exercise_id, current_kg, proposed_kg,
              delta_kg, delta_percent, direction, rationale, success_sets,
              failed_sets, success_rate, based_from, based_to, status,
              applied_assignments, decided_by, decided_at, created_at, updated_at
       from progression_proposals order by created_at"#,
    id: Uuid,
    coach_id: Uuid,
    athlete_id: Uuid,
    exercise_id: Uuid,
    current_kg: f64,
    proposed_kg: f64,
    delta_kg: f64,
    delta_percent: f64,
    direction: String,
    rationale: String,
    success_sets: i32,
    failed_sets: i32,
    success_rate: f64,
    based_from: NaiveDate,
    based_to: NaiveDate,
    status: String,
    applied_assignments: i32,
    decided_by: Option<Uuid>,
    decided_at: Option<DateTime<Utc>>,
    created_at: DateTime<Utc>,
    updated_at: DateTime<Utc>
);
export_table!(
    muted_athletes,
    MutedExport,
    "select coach_id, athlete_id, created_at from muted_athletes order by coach_id, athlete_id",
    coach_id: Uuid,
    athlete_id: Uuid,
    created_at: DateTime<Utc>
);
export_table!(
    week_template_applications,
    WeekTemplateApplicationExport,
    r#"select id, template_id, athlete_id, week_start, weeks, created_by, created_at
       from week_template_applications order by week_start"#,
    id: Uuid,
    template_id: Uuid,
    athlete_id: Uuid,
    week_start: NaiveDate,
    weeks: i32,
    created_by: Option<Uuid>,
    created_at: DateTime<Utc>
);

/// Dokleja brakujące tabele domenowe + uczciwy opis zakresu eksportu.
pub(super) async fn append_domain_tables(
    state: &AppState,
    object: &mut serde_json::Map<String, Value>,
) -> Result<(), AppError> {
    object.insert("clubs".into(), clubs(state).await?);
    object.insert("club_members".into(), club_members(state).await?);
    object.insert("events".into(), events(state).await?);
    object.insert("event_entries".into(), event_entries(state).await?);
    object.insert("event_audience".into(), event_audience(state).await?);
    object.insert(
        "event_external_participants".into(),
        event_external_participants(state).await?,
    );
    object.insert("event_start_plans".into(), event_start_plans(state).await?);
    object.insert("event_start_steps".into(), event_start_steps(state).await?);
    object.insert("programs".into(), programs(state).await?);
    object.insert("program_blocks".into(), program_blocks(state).await?);
    object.insert("program_weeks".into(), program_weeks(state).await?);
    object.insert(
        "record_submissions".into(),
        record_submissions(state).await?,
    );
    object.insert("training_schedule".into(), training_schedule(state).await?);
    object.insert(
        "progression_proposals".into(),
        progression_proposals(state).await?,
    );
    object.insert("muted_athletes".into(), muted_athletes(state).await?);
    object.insert(
        "week_template_applications".into(),
        week_template_applications(state).await?,
    );
    object.insert(
        "export_scope".into(),
        json!({
            "included": "wszystkie dane domenowe platformy (użytkownicy bez sekretów, zawodnicy, kluby, grupy, słownik, plany i przypisania, dziennik, rekordy i zgłoszenia, masa ciała, obecność, wydarzenia i zgłoszenia na nie, programy, szablony, harmonogram, progresje, odznaki, powiadomienia, audyt, ustawienia i flagi)",
            "excluded": "sekrety i dane operacyjne: hashe haseł, szyfrogramy i ważność haseł tymczasowych, tokeny odświeżania, tokeny urządzeń (FCM), logi aplikacji i raporty awarii, historia backupów, tabele deduplikacji przypomnień, stan platformy/ticków oraz znaczniki seeda"
        }),
    );
    Ok(())
}
