//! System flag funkcji (migracja 024, docs/FLAGI.md).
//!
//! Rejestr poniżej jest jedynym źródłem prawdy: klucze, typy, zakresy
//! i wartości domyślne. Baza trzyma tylko nadpisania superadmina;
//! brak wiersza albo wartość niezgodna z typem = wartość domyślna,
//! więc uszkodzony wpis nigdy nie wywraca aplikacji. Klienci czytają
//! flagi z publicznego `GET /flags` i dzięki temu wygląd/zachowanie
//! zmienia się bez aktualizacji Androida.

use crate::error::AppError;
use crate::state::AppState;
use serde::Serialize;
use serde_json::{Map, Value, json};
use uuid::Uuid;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum FlagKind {
    Bool,
    Int,
    Text,
}

impl FlagKind {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Bool => "bool",
            Self::Int => "int",
            Self::Text => "string",
        }
    }
}

pub struct FlagDef {
    pub key: &'static str,
    pub kind: FlagKind,
    /// Zakres dla Int (min, maks); dla Text maks. długość w `max`.
    pub min: i64,
    pub max: i64,
    pub description: &'static str,
}

const fn bool_flag(key: &'static str, description: &'static str) -> FlagDef {
    FlagDef {
        key,
        kind: FlagKind::Bool,
        min: 0,
        max: 1,
        description,
    }
}

const fn int_flag(key: &'static str, min: i64, max: i64, description: &'static str) -> FlagDef {
    FlagDef {
        key,
        kind: FlagKind::Int,
        min,
        max,
        description,
    }
}

/// Wszystkie znane flagi. Kolejność = kolejność w dokumentacji.
pub const FLAG_DEFS: &[FlagDef] = &[
    bool_flag("glass_default", "Glass UI jako domyślny styl aplikacji"),
    bool_flag("new_look", "Nowy wygląd aplikacji (wygląd 2.0)"),
    bool_flag("modals", "Okienka modalne zamiast osobnych ekranów"),
    bool_flag("auto_absence", "Automatyczne nieobecności z harmonogramu"),
    int_flag(
        "auto_absence_delay_hours",
        0,
        48,
        "Ile godzin po końcu sesji tick oznacza nieobecności",
    ),
    bool_flag(
        "club_record_notification",
        "Powiadomienie o nowym rekordzie klubu (Sinclair)",
    ),
    bool_flag(
        "weekly_summary",
        "Poniedziałkowe podsumowanie tygodnia trenera",
    ),
    int_flag(
        "plan_tomorrow_hour",
        0,
        23,
        "Godzina (Europe/Warsaw), od której zawodnik widzi plan na jutro",
    ),
    bool_flag("offline", "Tryb offline aplikacji mobilnej"),
    bool_flag("widget", "Widget aplikacji mobilnej"),
    bool_flag(
        "maintenance_mode",
        "Tryb konserwacji: API zwraca 503 zwykłym użytkownikom",
    ),
    FlagDef {
        key: "maintenance_message",
        kind: FlagKind::Text,
        min: 0,
        max: 500,
        description: "Komunikat pokazywany w trybie konserwacji",
    },
    int_flag(
        "antispam_plan_request",
        0,
        100,
        "Limit próśb o plan dziennie na zawodnika (0 = blokada)",
    ),
    int_flag(
        "antispam_presence",
        0,
        100,
        "Limit zgłoszeń obecności dziennie na zawodnika (0 = blokada)",
    ),
    int_flag(
        "antispam_question",
        0,
        100,
        "Limit pytań do trenera dziennie na zawodnika (0 = blokada)",
    ),
    bool_flag(
        "weigh_in_reminders",
        "Przypomnienia o ważeniu 14/7/1 dzień przed zawodami",
    ),
    bool_flag("stats", "Statystyki zawodnika"),
    bool_flag("start_history", "Historia startów zawodnika"),
    bool_flag(
        "design_2_0",
        "Design system 2.0 (One UI x M3 Expressive, tokeny --ss) w aplikacjach",
    ),
    bool_flag(
        "quick_actions",
        "Długie przytrzymanie = szybkie akcje w aplikacjach (propozycja 14)",
    ),
    bool_flag(
        "widget_attendance",
        "Widget planu z obecnością w aplikacji zawodnika (propozycja 15)",
    ),
    bool_flag("onboarding", "Onboarding pierwszego uruchomienia aplikacji"),
    bool_flag(
        "competition_mode",
        "Tryb zawodów bez talerzy (same próby) w planie startu",
    ),
    bool_flag(
        "record_submissions",
        "Zgłoszenia rekordów zawodnika do akceptacji trenera",
    ),
    bool_flag(
        "departure_reminders",
        "Codziennie przypomnienia o wyjeździe na zawody T-7..T-1",
    ),
    bool_flag(
        "rest_timer_background",
        "Timer przerwy zawodnika działa po zgaszeniu ekranu (powiadomienie, bez nowych uprawnień)",
    ),
];

pub fn flag_def(key: &str) -> Option<&'static FlagDef> {
    FLAG_DEFS.iter().find(|def| def.key == key)
}

/// Wartość domyślna flagi (te same wartości seeduje migracja 024).
pub fn default_value(key: &str) -> Value {
    match key {
        "glass_default" | "maintenance_mode" => json!(false),
        "auto_absence_delay_hours" => json!(3),
        "plan_tomorrow_hour" => json!(18),
        "maintenance_message" => json!(""),
        "antispam_plan_request" => json!(1),
        "antispam_presence" => json!(3),
        "antispam_question" => json!(5),
        _ => json!(true),
    }
}

/// Czy wartość zgadza się z typem i zakresem flagi.
pub fn value_valid(def: &FlagDef, value: &Value) -> bool {
    match def.kind {
        FlagKind::Bool => value.is_boolean(),
        FlagKind::Int => value
            .as_i64()
            .is_some_and(|number| (def.min..=def.max).contains(&number)),
        FlagKind::Text => value
            .as_str()
            .is_some_and(|text| text.chars().count() <= usize::try_from(def.max).unwrap_or(500)),
    }
}

fn type_label_pl(def: &FlagDef) -> String {
    match def.kind {
        FlagKind::Bool => "wartość true albo false".into(),
        FlagKind::Int => format!("liczbę całkowitą od {} do {}", def.min, def.max),
        FlagKind::Text => format!("tekst do {} znaków", def.max),
    }
}

/// Walidacja całego PATCH-a przed zapisem: nieznany klucz albo zły typ
/// odrzuca całość (nic nie zapisuje się połowicznie).
pub fn validate_patch(values: &Map<String, Value>) -> Result<Vec<(String, Value)>, AppError> {
    if values.is_empty() {
        return Err(AppError::validation(
            "Podaj przynajmniej jedną flagę do zmiany".into(),
        ));
    }
    let mut prepared = Vec::with_capacity(values.len());
    for (key, value) in values {
        let Some(def) = flag_def(key) else {
            return Err(AppError::validation(format!("Nieznana flaga: {key}")));
        };
        if !value_valid(def, value) {
            return Err(AppError::validation(format!(
                "Flaga {key} ma mieć {}",
                type_label_pl(def)
            )));
        }
        let value = match def.kind {
            FlagKind::Text => json!(value.as_str().unwrap_or_default().trim()),
            _ => value.clone(),
        };
        prepared.push((key.clone(), value));
    }
    prepared.sort_by(|a, b| a.0.cmp(&b.0));
    Ok(prepared)
}

/// Pełna mapa flag: domyślne nadpisane wartościami z bazy (tylko znane
/// klucze i poprawne typy; reszta ignorowana).
pub async fn load_flags(state: &AppState) -> Result<Map<String, Value>, AppError> {
    let mut map = Map::new();
    for def in FLAG_DEFS {
        map.insert(def.key.into(), default_value(def.key));
    }
    let rows = dbq!(
        fetch_all,
        pool & state.pool,
        (String, sqlx::types::Json<Value>),
        "select key, value from feature_flags"
    )?;
    for (key, value) in rows {
        if let Some(def) = flag_def(&key)
            && value_valid(def, &value.0)
        {
            map.insert(key, value.0);
        }
    }
    Ok(map)
}

async fn flag_value(state: &AppState, key: &str) -> Value {
    let stored: Option<sqlx::types::Json<Value>> = dbq!(
        scalar_opt,
        pool & state.pool,
        "select value from feature_flags where key = $1",
        key
    )
    .ok()
    .flatten();
    match (flag_def(key), stored) {
        (Some(def), Some(value)) if value_valid(def, &value.0) => value.0,
        _ => default_value(key),
    }
}

pub async fn flag_bool(state: &AppState, key: &str) -> bool {
    flag_value(state, key)
        .await
        .as_bool()
        .unwrap_or_else(|| default_value(key).as_bool().unwrap_or(false))
}

pub async fn flag_i64(state: &AppState, key: &str) -> i64 {
    flag_value(state, key)
        .await
        .as_i64()
        .unwrap_or_else(|| default_value(key).as_i64().unwrap_or(0))
}

pub async fn flag_string(state: &AppState, key: &str) -> String {
    flag_value(state, key)
        .await
        .as_str()
        .map(str::to_string)
        .unwrap_or_default()
}

/// Godzina odblokowania planu na jutro z flagi (0–23, domyślnie 18).
pub async fn plan_tomorrow_hour(state: &AppState) -> u32 {
    u32::try_from(flag_i64(state, "plan_tomorrow_hour").await.clamp(0, 23)).unwrap_or(18)
}

/// Zapis flag w jednej transakcji razem z wpisem audytu
/// (action=update, entity=feature_flags, details={changes:{klucz:{from,to}}}).
pub async fn save_flags(
    state: &AppState,
    actor_id: Uuid,
    values: &Map<String, Value>,
) -> Result<Map<String, Value>, AppError> {
    let prepared = validate_patch(values)?;
    let before = load_flags(state).await?;
    let mut changes = Map::new();
    for (key, value) in &prepared {
        changes.insert(key.clone(), json!({ "from": before.get(key), "to": value }));
    }
    let mut tx = state.pool.begin().await?;
    for (key, value) in &prepared {
        dbq!(
            execute,
            tx tx,
            r#"insert into feature_flags (key, value, updated_by, updated_at)
               values ($1, $2, $3, now())
               on conflict (key) do update
               set value = excluded.value, updated_by = excluded.updated_by,
                   updated_at = now()"#,
            key,
            sqlx::types::Json(value.clone()),
            actor_id
        )?;
    }
    crate::access::audit_tx(
        &mut tx,
        actor_id,
        "update",
        "feature_flags",
        None,
        json!({ "changes": changes }),
    )
    .await?;
    tx.commit().await?;
    load_flags(state).await
}

/// Metadane flag do panelu superadmina (klucz, typ, domyślna, zakres, opis).
pub fn flag_definitions_json() -> Value {
    Value::Array(
        FLAG_DEFS
            .iter()
            .map(|def| {
                json!({
                    "key": def.key,
                    "type": def.kind.as_str(),
                    "default": default_value(def.key),
                    "min": (def.kind == FlagKind::Int).then_some(def.min),
                    "max": (def.kind != FlagKind::Bool).then_some(def.max),
                    "description": def.description,
                })
            })
            .collect(),
    )
}

/// Symulacja daty dla ręcznych zadań dev (Dev tools): offset względem
/// prawdziwego czasu, trzymany tylko w pamięci procesu (restart czyści).
/// Produkcyjne ticki w tle zawsze chodzą na prawdziwym czasie — offset
/// obowiązuje wyłącznie przy `POST /admin/dev/jobs/*` i jest jawnie
/// oznaczany w odpowiedziach (`simulated: true`).
#[derive(Clone, Debug, Serialize)]
pub struct DevClock {
    pub offset_seconds: i64,
    pub set_by: Uuid,
    pub set_at: chrono::DateTime<chrono::Utc>,
}

impl DevClock {
    pub fn effective_now(&self) -> chrono::DateTime<chrono_tz::Tz> {
        crate::rules::warsaw_now() + chrono::Duration::seconds(self.offset_seconds)
    }

    pub fn status_json(&self) -> Value {
        json!({
            "simulated": true,
            "offset_seconds": self.offset_seconds,
            "effective_now": self.effective_now().to_rfc3339(),
            "real_now": crate::rules::warsaw_now().to_rfc3339(),
            "set_by": self.set_by,
            "set_at": self.set_at,
            "warning": "Symulacja daty działa tylko dla ręcznych zadań dev; produkcyjne ticki chodzą na prawdziwym czasie.",
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn registry_matches_migration_defaults() {
        assert_eq!(FLAG_DEFS.len(), 26);
        for def in FLAG_DEFS {
            assert!(value_valid(def, &default_value(def.key)), "{}", def.key);
        }
        assert_eq!(default_value("plan_tomorrow_hour"), json!(18));
        assert_eq!(default_value("glass_default"), json!(false));
        assert_eq!(default_value("maintenance_message"), json!(""));
    }

    #[test]
    fn patch_validation_rejects_unknown_and_wrong_types() {
        let mut values = Map::new();
        values.insert("nie_ma_takiej".into(), json!(true));
        assert!(validate_patch(&values).is_err());

        let mut values = Map::new();
        values.insert("new_look".into(), json!("tak"));
        assert!(validate_patch(&values).is_err());

        let mut values = Map::new();
        values.insert("plan_tomorrow_hour".into(), json!(24));
        assert!(validate_patch(&values).is_err());

        let mut values = Map::new();
        values.insert("plan_tomorrow_hour".into(), json!(17.5));
        assert!(validate_patch(&values).is_err());

        let mut values = Map::new();
        values.insert("maintenance_message".into(), json!("  Przerwa  "));
        let prepared = validate_patch(&values).expect("ok");
        assert_eq!(prepared[0].1, json!("Przerwa"));
    }
}
