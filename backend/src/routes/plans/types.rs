use super::*;

#[derive(Deserialize)]
pub(super) struct NewPlan {
    pub(super) name: String,
    pub(super) kind: Option<String>,
    pub(super) notes: Option<String>,
    /// Idempotencja kolejki offline: ponowna wysyłka zwraca ten sam plan.
    #[serde(default)]
    pub(super) client_id: Option<Uuid>,
}

#[derive(Deserialize)]
pub(super) struct PatchPlan {
    pub(super) name: Option<String>,
    pub(super) notes: Option<String>,
    pub(super) kind: Option<String>,
    /// Wersja planu, na której oparto edycję (offline). Gdy serwer ma
    /// nowszą, zapis z kolejki dostaje 409 — serwer wygrywa, szkic
    /// zostaje na telefonie do ręcznego rozstrzygnięcia.
    #[serde(default)]
    pub(super) base_updated_at: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct ItemIn {
    pub(super) exercise_id: Uuid,
    pub(super) sets: i32,
    pub(super) reps: i32,
    pub(super) load_type: String,
    pub(super) load_value: f64,
    pub(super) percent_basis: Option<String>,
    #[serde(default)]
    pub(super) percent_exercise_id: Option<Uuid>,
    pub(super) notes: Option<String>,
    #[serde(default)]
    pub(super) tempo: Option<String>,
    #[serde(default)]
    pub(super) complex_key: Option<String>,
    #[serde(default)]
    pub(super) set_loads: Option<Vec<f64>>,
    #[serde(default)]
    pub(super) set_load_types: Option<Vec<String>>,
    #[serde(default)]
    pub(super) set_reps: Option<Vec<i32>>,
    /// Sekcja planu dnia: "warmup" (rozgrzewka) albo "main" (trening
    /// główny, domyślnie — stary klient bez pola działa bez zmian).
    #[serde(default)]
    pub(super) section: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct ItemsBody {
    pub(super) items: Vec<ItemIn>,
    #[serde(default)]
    pub(super) base_updated_at: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct CopyBody {
    pub(super) name: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct AssignBody {
    pub(super) date: String,
    pub(super) athlete_ids: Vec<Uuid>,
    pub(super) group_id: Option<Uuid>,
    /// Idempotencja kolejki offline przypisania.
    #[serde(default)]
    pub(super) client_id: Option<Uuid>,
    #[serde(flatten)]
    pub(super) fields: SessionFields,
}

#[derive(Deserialize)]
pub(super) struct TemplateDayIn {
    pub(super) weekday: i32,
    pub(super) plan_id: Uuid,
    #[serde(flatten, default)]
    pub(super) fields: SessionFields,
}

#[derive(Deserialize)]
pub(super) struct NewTemplate {
    pub(super) name: String,
    pub(super) days: Vec<TemplateDayIn>,
}

#[derive(Deserialize)]
pub(super) struct WeekAssign {
    pub(super) week_start: String,
    pub(super) athlete_ids: Vec<Uuid>,
    pub(super) group_id: Option<Uuid>,
    /// Liczba kolejnych tygodni 1–16 (brak = 1, jak dotychczas).
    #[serde(default)]
    pub(super) weeks: Option<i32>,
}

#[derive(Deserialize)]
pub(super) struct WeekPreview {
    pub(super) week_start: String,
    #[serde(default)]
    pub(super) weeks: Option<i32>,
}

#[derive(Deserialize)]
pub(super) struct NewGroup {
    pub(super) name: String,
    pub(super) coach_id: Option<Uuid>,
}

#[derive(Deserialize)]
pub(super) struct PatchGroup {
    pub(super) name: String,
}

#[derive(Deserialize)]
pub(super) struct GroupMembers {
    pub(super) athlete_ids: Vec<Uuid>,
}

#[derive(Deserialize)]
pub(super) struct NewAthlete {
    pub(super) login: String,
    pub(super) display_name: String,
    pub(super) password: Option<String>,
    pub(super) sex: String,
    pub(super) weight_category: Option<String>,
    pub(super) group_id: Option<Uuid>,
    /// Wszystkie grupy zawodnika (główna = group_id albo pierwsza).
    #[serde(default)]
    pub(super) group_ids: Option<Vec<Uuid>>,
    pub(super) plan_visibility: Option<String>,
    pub(super) coach_id: Option<Uuid>,
    #[serde(default)]
    pub(super) birth_date: Option<String>,
    #[serde(default)]
    pub(super) training_days: Option<String>,
}

#[derive(Deserialize)]
pub(super) struct PatchAthlete {
    pub(super) display_name: Option<String>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) sex: Option<Option<String>>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) weight_category: Option<Option<String>>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) group_id: Option<Option<Uuid>>,
    /// Pełna lista grup; obecna (też pusta) ustawia członkostwa
    /// dokładnie, brak = członkostwa bez zmian (stary klient).
    #[serde(default)]
    pub(super) group_ids: Option<Vec<Uuid>>,
    pub(super) plan_visibility: Option<String>,
    pub(super) coach_id: Option<Uuid>,
    #[serde(default, deserialize_with = "crate::extract::double_option")]
    pub(super) birth_date: Option<Option<String>>,
    #[serde(default)]
    pub(super) training_days: Option<String>,
}

#[derive(Serialize)]
pub(super) struct PlanItemDto {
    pub(super) id: Uuid,
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) category: String,
    pub(super) record_lift: Option<String>,
    pub(super) sets: i32,
    pub(super) reps: i32,
    pub(super) load_type: String,
    pub(super) load_value: f64,
    pub(super) percent_basis: Option<String>,
    pub(super) percent_exercise_id: Option<Uuid>,
    pub(super) percent_exercise_name: Option<String>,
    pub(super) notes: String,
    pub(super) tempo: String,
    pub(super) complex_key: String,
    pub(super) set_loads: Vec<f64>,
    pub(super) set_load_types: Vec<String>,
    pub(super) set_reps: Vec<i32>,
    pub(super) section: String,
}

#[derive(Serialize)]
pub(super) struct PlanDto {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) notes: String,
    pub(super) archived: bool,
    /// Wersja do wykrywania konfliktów edycji offline (base_updated_at).
    pub(super) updated_at: chrono::DateTime<chrono::Utc>,
    pub(super) items: Vec<PlanItemDto>,
}

#[derive(Serialize)]
pub(super) struct PlanListItem {
    pub(super) id: Uuid,
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) notes: String,
    pub(super) archived: bool,
    pub(super) item_count: i64,
    pub(super) updated_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Serialize)]
pub(super) struct CreatedAthlete {
    pub(super) user: crate::state::UserDto,
    pub(super) temporary_password: String,
}

#[derive(sqlx::FromRow)]
pub(super) struct PlanRow {
    pub(super) id: Uuid,
    pub(super) coach_id: Uuid,
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) notes: String,
    pub(super) archived_at: Option<chrono::DateTime<chrono::Utc>>,
    pub(super) updated_at: chrono::DateTime<chrono::Utc>,
}

/// Konflikt edycji offline: serwer ma nowszą wersję planu niż ta,
/// na której trener oparł szkic. Sekunda tolerancji na zaokrąglenia
/// zapisu czasu (SQLite trzyma milisekundy).
pub(super) fn check_base_version(plan: &PlanRow, base: Option<&str>) -> Result<(), AppError> {
    let Some(base) = base else { return Ok(()) };
    let Ok(base) = chrono::DateTime::parse_from_rfc3339(base) else {
        return Ok(());
    };
    if plan.updated_at > base.with_timezone(&chrono::Utc) + chrono::Duration::seconds(1) {
        return Err(AppError::conflict(
            "Plan zmienił się na serwerze, gdy byłeś offline. Szkic został na telefonie — otwórz plan i zapisz ponownie, jeśli Twoja wersja ma wygrać.".into(),
        ));
    }
    Ok(())
}

#[derive(sqlx::FromRow)]
pub(super) struct ItemRow {
    pub(super) id: Uuid,
    pub(super) exercise_id: Uuid,
    pub(super) exercise_name: String,
    pub(super) category: String,
    pub(super) record_lift: Option<String>,
    pub(super) sets: i32,
    pub(super) reps: i32,
    pub(super) load_type: String,
    pub(super) load_value: f64,
    pub(super) percent_basis: Option<String>,
    pub(super) percent_exercise_id: Option<Uuid>,
    pub(super) percent_exercise_name: Option<String>,
    pub(super) notes: String,
    pub(super) tempo: String,
    pub(super) complex_key: String,
    pub(super) set_loads: String,
    pub(super) set_load_types: String,
    pub(super) set_reps: String,
    pub(super) section: String,
}
