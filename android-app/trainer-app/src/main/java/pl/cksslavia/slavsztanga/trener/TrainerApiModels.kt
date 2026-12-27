package pl.cksslavia.slavsztanga.trener

import com.google.gson.annotations.SerializedName

data class DashSummary(
    val total: Int = 0,
    @SerializedName("not_started") val notStarted: Int = 0,
    @SerializedName("in_progress") val inProgress: Int = 0,
    val finished: Int = 0,
    val absent: Int = 0,
)

data class DashAthlete(
    @SerializedName("athlete_id") val athleteId: String,
    @SerializedName("display_name") val displayName: String,
    @SerializedName("has_plan") val hasPlan: Boolean = false,
    @SerializedName("exercise_count") val exerciseCount: Int = 0,
    val logged: Boolean = false,
    val present: Boolean? = null,
    val wellbeing: Int? = null,
    val status: String = "",
    @SerializedName("sets_planned") val setsPlanned: Int = 0,
    @SerializedName("sets_done") val setsDone: Int = 0,
    @SerializedName("volume_kg") val volumeKg: Double = 0.0,
)

data class DashboardOut(
    val date: String = "",
    val summary: DashSummary = DashSummary(),
    val athletes: List<DashAthlete> = emptyList(),
)

data class AthleteRow(
    @SerializedName("user_id") val userId: String,
    @SerializedName("display_name") val displayName: String,
    @SerializedName("coach_id") val coachId: String? = null,
    val login: String = "",
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_ids") val groupIds: List<String>? = null,
    @SerializedName("group_names") val groupNames: List<String>? = null,
    /** Ukryte konto — backend zwraca flagę tylko superadminowi. */
    val hidden: Boolean = false,
)

data class PlanRow(
    val id: String,
    val name: String,
    val kind: String = "day",
    val notes: String = "",
    val archived: Boolean = false,
    @SerializedName("item_count") val itemCount: Int = 0,
    @SerializedName("updated_at") val updatedAt: String? = null,
)

data class NewAthleteBody(
    val login: String,
    @SerializedName("display_name") val displayName: String,
    val sex: String,
    @SerializedName("birth_date") val birthDate: String? = null,
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_ids") val groupIds: List<String> = emptyList(),
)

data class CreatedAthleteOut(
    val user: CreatedAthleteUser? = null,
    @SerializedName("temporary_password") val temporaryPassword: String = "",
)

data class CreatedAthleteUser(
    val id: String = "",
    val login: String = "",
    @SerializedName("display_name") val displayName: String = "",
)

data class AssignBody(
    val date: String,
    @SerializedName("athlete_ids") val athleteIds: List<String>,
    @SerializedName("group_id") val groupId: String? = null,
)

data class WeeklySummaryRow(
    @SerializedName("week_start") val weekStart: String = "",
    val summary: String = "",
    @SerializedName("created_at") val createdAt: String? = null,
)

data class WeeklySummaryOut(val summaries: List<WeeklySummaryRow> = emptyList())

/** Zawodnicy wyciszeni przez trenera (bez powiadomień od nich). */
data class MutedAthletesOut(
    @SerializedName("athlete_ids") val athleteIds: List<String> = emptyList(),
)

data class MutedBody(val muted: Boolean)

/** Trener uzupełnia rekord zawodnika (backend: POST /records). */
data class AddRecordBody(
    @SerializedName("athlete_id") val athleteId: String,
    val lift: String,
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("achieved_on") val achievedOn: String,
)

/** Trener edytuje stary rekord zawodnika (backend: PATCH /records/{id}). */
data class EditRecordBody(
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("achieved_on") val achievedOn: String,
)

/** Wkład jednego zawodnika w sumę Sinclair drużyny. */
data class TeamSinclairRow(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    val sinclair: Double? = null,
    val total: Double? = null,
    @SerializedName("body_weight_kg") val bodyWeightKg: Double? = null,
)

/** Suma Sinclair drużyny: suma pkt sklasyfikowanych zawodników. */
data class TeamSinclairOut(
    @SerializedName("total_sinclair") val totalSinclair: Double = 0.0,
    @SerializedName("classified_count") val classifiedCount: Int = 0,
    @SerializedName("athletes_count") val athletesCount: Int = 0,
    val rows: List<TeamSinclairRow> = emptyList(),
)

data class AlertRow(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    val kind: String = "",
    val severity: String = "",
    val title: String = "",
    val detail: String = "",
)

data class AlertsOut(val alerts: List<AlertRow> = emptyList())

data class AttendanceRow(
    @SerializedName("athlete_id") val athleteId: String,
    @SerializedName("display_name") val displayName: String,
    val present: Boolean? = null,
    val late: Boolean? = null,
    val excused: Boolean? = null,
    /** true = nieobecność oznaczona automatycznie po treningu z harmonogramu. */
    val auto: Boolean = false,
)

data class AttendanceOut(val date: String = "", val marks: List<AttendanceRow> = emptyList())

data class AttendanceMark(
    @SerializedName("athlete_id") val athleteId: String,
    val present: Boolean,
    val late: Boolean = false,
    val excused: Boolean = false,
)

data class AttendanceMarkBody(val date: String, val marks: List<AttendanceMark>)

data class ExtraExerciseRow(
    @SerializedName("exercise_name") val exerciseName: String = "",
    val sets: Int = 0, val reps: Int = 0,
    @SerializedName("load_type") val loadType: String = "kg",
    @SerializedName("load_value") val loadValue: Double = 0.0,
)
data class ExtraPerformedRow(
    @SerializedName("exercise_name") val exerciseName: String = "",
    @SerializedName("set_index") val setIndex: Int = 0,
    val reps: Int = 0,
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    val skipped: Boolean = false, val success: Boolean = true,
)
data class ExtraSessionRow(
    @SerializedName("display_name") val displayName: String = "",
    val date: String = "",
    @SerializedName("plan_name") val planName: String = "",
    @SerializedName("location_label") val locationLabel: String = "",
    @SerializedName("location_name") val locationName: String = "",
    @SerializedName("session_type_label") val sessionTypeLabel: String = "",
    @SerializedName("starts_at_time") val startsAtTime: String? = null,
    @SerializedName("confirmation_status") val confirmationStatus: String = "",
    val exercises: List<ExtraExerciseRow> = emptyList(),
    @SerializedName("performed_sets") val performedSets: List<ExtraPerformedRow> = emptyList(),
)
data class ExtraSessionsOut(val sessions: List<ExtraSessionRow> = emptyList())
