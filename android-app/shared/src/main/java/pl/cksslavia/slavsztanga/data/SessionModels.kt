package pl.cksslavia.slavsztanga.data

import com.google.gson.annotations.SerializedName

data class LoginBody(val login: String, val password: String)

data class PasswordBody(
    // null przy wymuszonej zmianie hasła tymczasowego (must_change_password);
    // Gson pomija pole w JSON. Zwykła zmiana hasła wymaga obecnego.
    @SerializedName("current_password") val currentPassword: String?,
    @SerializedName("new_password") val newPassword: String,
)

data class UserDto(
    val id: String,
    val login: String,
    @SerializedName("display_name") val displayName: String,
    val role: String = "athlete",
    /** Wszystkie role konta (multi-role); puste w starym API = tylko role. */
    val roles: List<String> = emptyList(),
    @SerializedName("must_change_password") val mustChangePassword: Boolean,
)

data class SessionDto(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("refresh_token") val refreshToken: String,
    @SerializedName("must_change_password") val mustChangePassword: Boolean,
    val user: UserDto,
)

data class ScheduleItem(
    @SerializedName("item_id") val itemId: String,
    @SerializedName("exercise_id") val exerciseId: String,
    @SerializedName("exercise_name") val exerciseName: String,
    val sets: Int,
    val reps: Int,
    @SerializedName("load_type") val loadType: String,
    @SerializedName("load_value") val loadValue: Double,
    @SerializedName("resolved_kg") val resolvedKg: Double?,
    @SerializedName("set_loads") val setLoads: List<Double> = emptyList(),
    @SerializedName("set_load_types") val setLoadTypes: List<String> = emptyList(),
    @SerializedName("set_reps") val setReps: List<Int> = emptyList(),
    @SerializedName("set_resolved_kg") val setResolvedKg: List<Double?> = emptyList(),
    @SerializedName("source_name") val sourceName: String? = null,
    val notes: String,
    /** Sekcja planu dnia: "warmup" albo "main" (stare API = main). */
    val section: String = "main",
    /** Ostatni zalogowany wynik tego ćwiczenia sprzed dziś. */
    val previous: PreviousResult? = null,
)

data class PreviousResult(
    val date: String,
    @SerializedName("weight_kg") val weightKg: Double,
    val reps: Int,
    val rir: Double? = null,
)

data class ScheduleSession(
    @SerializedName("assignment_id") val assignmentId: String,
    val date: String,
    @SerializedName("plan_name") val planName: String,
    @SerializedName("plan_notes") val planNotes: String,
    val items: List<ScheduleItem>,
    // Etap A: miejsce/typ/godzina sesji (brak w starym API = klub).
    @SerializedName("location_type") val locationType: String? = null,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("session_type") val sessionType: String? = null,
    @SerializedName("starts_at_time") val startsAtTime: String? = null,
    val source: String? = null,
    @SerializedName("confirmation_status") val confirmationStatus: String? = null,
)

/** Wpis harmonogramu treningów klubu/grupy (ustala trener). */
data class TrainingScheduleEntry(
    val id: String,
    @SerializedName("club_id") val clubId: String,
    @SerializedName("club_name") val clubName: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    val weekday: Int,
    @SerializedName("start_time") val startTime: String,
    @SerializedName("end_time") val endTime: String,
    val active: Boolean = true,
)

data class TrainingScheduleList(val schedule: List<TrainingScheduleEntry> = emptyList())

data class ScheduleOut(
    @SerializedName("empty_message") val emptyMessage: String?,
    val sessions: List<ScheduleSession>,
)

data class NewSet(
    @SerializedName("exercise_id") val exerciseId: String,
    @SerializedName("set_index") val setIndex: Int,
    val reps: Int,
    @SerializedName("weight_kg") val weightKg: Double,
    val rpe: Double?,
    val rir: Double? = null,
    val skipped: Boolean,
    val success: Boolean = true,
    val notes: String = "",
)

data class NewLog(
    @SerializedName("client_id") val clientId: String,
    val date: String,
    @SerializedName("assignment_id") val assignmentId: String?,
    val wellbeing: Int?,
    val notes: String?,
    val sets: List<NewSet>,
    val title: String? = null,
)

data class SyncBody(val logs: List<NewLog>)

/** Wynik pojedynczego wpisu kolejki offline z POST /sync. */
data class SyncResult(
    @SerializedName("client_id") val clientId: String?,
    val status: String = "ok",
    val code: String? = null,
    val error: String? = null,
)

data class SyncResponse(val results: List<SyncResult> = emptyList())

// --- Kolejka zapisu trenera offline (plan, przypisanie, obecność) ---

data class PlanSaveBody(
    val name: String,
    val kind: String = "day",
    val notes: String = "",
    @SerializedName("client_id") val clientId: String? = null,
    @SerializedName("base_updated_at") val baseUpdatedAt: String? = null,
)

data class PlanItemSaveBody(
    @SerializedName("exercise_id") val exerciseId: String,
    val sets: Int,
    val reps: Int,
    @SerializedName("load_type") val loadType: String,
    @SerializedName("load_value") val loadValue: Double,
    @SerializedName("percent_basis") val percentBasis: String? = null,
    @SerializedName("percent_exercise_id") val percentExerciseId: String? = null,
    val notes: String = "",
    val tempo: String = "",
    @SerializedName("complex_key") val complexKey: String = "",
    @SerializedName("set_loads") val setLoads: List<Double>? = null,
    @SerializedName("set_load_types") val setLoadTypes: List<String>? = null,
    @SerializedName("set_reps") val setReps: List<Int>? = null,
    val section: String = "main",
)

data class PlanItemsSaveBody(
    val items: List<PlanItemSaveBody>,
    @SerializedName("base_updated_at") val baseUpdatedAt: String? = null,
)

data class PlanSaveResult(
    val id: String,
    @SerializedName("updated_at") val updatedAt: String? = null,
)

/** Zapis planu w kolejce: planId null = nowy plan (clientId idempotencji). */
data class QueuedPlanSave(
    val planId: String?,
    val clientId: String,
    val body: PlanSaveBody,
    val items: List<PlanItemSaveBody>,
    val baseUpdatedAt: String? = null,
)

data class QueuedPlanAssign(
    val planId: String,
    val clientId: String,
    val date: String,
    @SerializedName("athlete_ids") val athleteIds: List<String>,
    @SerializedName("group_id") val groupId: String? = null,
)

data class AssignSaveBody(
    val date: String,
    @SerializedName("athlete_ids") val athleteIds: List<String>,
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("client_id") val clientId: String? = null,
)

data class AttendanceSaveMark(
    @SerializedName("athlete_id") val athleteId: String,
    val present: Boolean,
    val late: Boolean = false,
    val excused: Boolean = false,
    @SerializedName("assignment_id") val assignmentId: String? = null,
)

data class AttendanceSaveBody(val date: String, val marks: List<AttendanceSaveMark>)

/** Zestaw ról konta; stare API bez pola roles = rola główna. */
fun accountRoles(role: String, roles: List<String>): List<String> =
    if (roles.isNotEmpty()) roles else listOf(role)

/** Etykieta ról, np. „Superadmin · Trener · Zawodnik”. */
fun accountRolesLabel(role: String, roles: List<String>): String =
    accountRoles(role, roles).joinToString(" · ") {
        when (it) {
            "superadmin" -> "Superadmin"
            "coach" -> "Trener"
            "athlete" -> "Zawodnik"
            else -> it
        }
    }
