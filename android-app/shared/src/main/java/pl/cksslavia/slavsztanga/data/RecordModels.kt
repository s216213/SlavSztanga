package pl.cksslavia.slavsztanga.data

import com.google.gson.annotations.SerializedName

data class PrCandidate(
    val lift: String,
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("previous_kg") val previousKg: Double? = null,
    @SerializedName("log_set_id") val logSetId: String,
)

data class Earned(val id: String, val name: String, val description: String)

data class LogWrite(
    @SerializedName("pr_candidates") val prCandidates: List<PrCandidate>?,
    val achievements: List<Earned>?,
)

data class RecordsCurrent(
    val snatch: Double?,
    @SerializedName("clean_and_jerk") val cleanAndJerk: Double?,
    val total: Double?,
    @SerializedName("back_squat") val backSquat: Double?,
    @SerializedName("front_squat") val frontSquat: Double?,
    val deadlift: Double?,
    val clean: Double? = null,
    val jerk: Double? = null,
    @SerializedName("power_snatch") val powerSnatch: Double? = null,
    @SerializedName("body_weight_kg") val bodyWeightKg: Double?,
    val sinclair: Double?,
    val sex: String? = null,
)

data class RecordHistory(
    val id: String,
    val lift: String,
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("achieved_on") val achievedOn: String,
    val archived: Boolean = false,
)

data class RecordsView(val current: RecordsCurrent, val history: List<RecordHistory>)

data class RankRow(
    val rank: Int,
    @SerializedName("athlete_id") val athleteId: String? = null,
    @SerializedName("display_name") val displayName: String,
    /** Ukryte konto — backend zwraca je tylko superadminowi (badge „Ukryte”). */
    val hidden: Boolean = false,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("group_ids") val groupIds: List<String>? = null,
    @SerializedName("group_names") val groupNames: List<String>? = null,
    val snatch: Double? = null,
    @SerializedName("clean_and_jerk") val cleanAndJerk: Double? = null,
    val sinclair: Double?,
    val total: Double?,
)

data class RankResponse(val rows: List<RankRow>)

data class LogComment(
    val id: String,
    @SerializedName("author_name") val authorName: String,
    val body: String,
    @SerializedName("created_at") val createdAt: String = "",
)

data class LogSet(
    val id: String = "",
    @SerializedName("exercise_id") val exerciseId: String = "",
    @SerializedName("exercise_name") val exerciseName: String = "",
    @SerializedName("set_index") val setIndex: Int = 0,
    val reps: Int = 0,
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    val rpe: Double? = null,
    val skipped: Boolean = false,
    val success: Boolean = true,
    val notes: String = "",
)

data class WorkoutLog(
    val id: String,
    val date: String,
    val notes: String,
    val comments: List<LogComment>? = null,
    val title: String? = null,
    @SerializedName("location_type") val locationType: String? = null,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("session_type") val sessionType: String? = null,
    @SerializedName("starts_at_time") val startsAtTime: String? = null,
    val sets: List<LogSet> = emptyList(),
)

data class Medal(
    val id: String,
    val name: String,
    val description: String,
    val category: String = "",
    val earned: Boolean,
    @SerializedName("earned_at") val earnedAt: String? = null,
    val progress: Double = 0.0,
    val target: Double = 1.0,
)

data class MedalList(val achievements: List<Medal> = emptyList())

data class ProgressSession(
    val date: String,
    @SerializedName("volume_kg") val volumeKg: Double = 0.0,
)

data class ProgressRecord(
    val lift: String,
    val date: String,
    val kg: Double = 0.0,
)

data class SinclairPoint(
    val date: String,
    @SerializedName("total_kg") val totalKg: Double = 0.0,
    val sinclair: Double? = null,
)

data class ProgressView(
    val sessions: List<ProgressSession> = emptyList(),
    val records: List<ProgressRecord>? = emptyList(),
    @SerializedName("sinclair_history") val sinclairHistory: List<SinclairPoint>? = emptyList(),
    val attendance: List<AttendanceMark>? = emptyList(),
)

data class AttendanceMark(
    val date: String,
    val present: Boolean,
    val late: Boolean = false,
    val excused: Boolean = false,
    @SerializedName("assignment_id") val assignmentId: String? = null,
    @SerializedName("location_type") val locationType: String? = null,
    /** true = nieobecność oznaczona automatycznie po treningu z harmonogramu. */
    val auto: Boolean = false,
)

data class AttendanceMe(val streak: Int, val marks: List<AttendanceMark>? = emptyList())

data class WeightBody(
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("recorded_on") val recordedOn: String,
)

data class DeviceBody(val token: String, val platform: String = "android", val app: String = "athlete")

data class ConfirmBody(@SerializedName("log_set_id") val logSetId: String)


data class MeUser(
    val id: String,
    val login: String,
    @SerializedName("display_name") val displayName: String,
    val role: String,
    val sex: String? = null,
    @SerializedName("has_athlete_profile") val hasAthleteProfile: Boolean = false,
)

data class MeAthlete(
    @SerializedName("user_id") val userId: String,
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("plan_visibility") val planVisibility: String = "today_and_tomorrow_after_18",
    @SerializedName("display_name") val displayName: String = "",
    val login: String = "",
    val sex: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_ids") val groupIds: List<String>? = null,
    @SerializedName("group_names") val groupNames: List<String>? = null,
    @SerializedName("birth_date") val birthDate: String? = null,
    @SerializedName("training_days") val trainingDays: String = "",
)

data class ClubMembership(
    @SerializedName("club_id") val clubId: String,
    @SerializedName("club_name") val clubName: String = "",
    @SerializedName("club_role") val clubRole: String = "athlete",
)

data class MeView(
    val user: MeUser,
    val athlete: MeAthlete? = null,
    val modes: List<String> = emptyList(),
    val clubs: List<ClubMembership> = emptyList(),
)

// --- Panel klubu (1.3.0): trenerzy, grupy, zawodnicy, role klubowe ---

/** Zgłoszenie rekordu do akceptacji trenera (9 oficjalnych bojów). */
data class RecordSubmission(
    val id: String,
    @SerializedName("athlete_id") val athleteId: String,
    @SerializedName("display_name") val displayName: String = "",
    val lift: String,
    @SerializedName("lift_label") val liftLabel: String? = null,
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("achieved_on") val achievedOn: String,
    val note: String = "",
    val status: String = "pending",
    @SerializedName("decision_note") val decisionNote: String = "",
)

data class RecordSubmissionsView(
    val submissions: List<RecordSubmission> = emptyList(),
)

data class RecordSubmissionBody(
    @SerializedName("athlete_id") val athleteId: String? = null,
    val lift: String,
    @SerializedName("weight_kg") val weightKg: Double,
    @SerializedName("achieved_on") val achievedOn: String,
    val note: String? = null,
)

data class RecordSubmissionDecisionBody(
    val decision: String,
    val note: String? = null,
)
