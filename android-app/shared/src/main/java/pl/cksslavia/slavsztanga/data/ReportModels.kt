package pl.cksslavia.slavsztanga.data

import com.google.gson.annotations.SerializedName

data class ProgressionProposal(
    val id: String = "",
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("athlete_name") val athleteName: String = "",
    @SerializedName("exercise_id") val exerciseId: String = "",
    @SerializedName("exercise_name") val exerciseName: String = "",
    @SerializedName("current_kg") val currentKg: Double = 0.0,
    @SerializedName("proposed_kg") val proposedKg: Double = 0.0,
    @SerializedName("delta_kg") val deltaKg: Double = 0.0,
    @SerializedName("delta_percent") val deltaPercent: Double = 0.0,
    val direction: String = "hold",
    val rationale: String = "",
    @SerializedName("success_sets") val successSets: Int = 0,
    @SerializedName("failed_sets") val failedSets: Int = 0,
    @SerializedName("success_rate") val successRate: Double = 0.0,
    val status: String = "pending",
    @SerializedName("applied_assignments") val appliedAssignments: Int = 0,
)

data class ProgressionList(val proposals: List<ProgressionProposal> = emptyList())

data class ProgressionDecisionResult(
    val proposal: ProgressionProposal? = null,
    @SerializedName("applied_assignments") val appliedAssignments: Int = 0,
)

data class GenerateProgressionBody(
    @SerializedName("athlete_id") val athleteId: String? = null,
)

// --- Raport miesięczny zawodnika (pozycja 8) ---

data class ReportRecord(
    val lift: String = "",
    @SerializedName("lift_label") val liftLabel: String = "",
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    @SerializedName("achieved_on") val achievedOn: String = "",
)

data class ReportWeek(
    val label: String = "",
    @SerializedName("volume_kg") val volumeKg: Double = 0.0,
    val sessions: Int = 0,
    val present: Int = 0,
)

data class ReportTopExercise(
    val name: String = "",
    val sets: Int = 0,
    @SerializedName("volume_kg") val volumeKg: Double = 0.0,
    @SerializedName("best_kg") val bestKg: Double = 0.0,
)

data class ReportSinclairPoint(
    val date: String = "",
    @SerializedName("total_kg") val totalKg: Double = 0.0,
    val sinclair: Double? = null,
)

data class MonthlyReport(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("athlete_name") val athleteName: String = "",
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("weight_category") val weightCategory: String? = null,
    val month: String = "",
    @SerializedName("month_label") val monthLabel: String = "",
    @SerializedName("planned_sessions") val plannedSessions: Int = 0,
    val present: Int = 0,
    val late: Int = 0,
    val excused: Int = 0,
    val absent: Int = 0,
    @SerializedName("attendance_rate") val attendanceRate: Double? = null,
    @SerializedName("logged_sessions") val loggedSessions: Int = 0,
    @SerializedName("volume_kg") val volumeKg: Double = 0.0,
    val sets: Int = 0,
    val reps: Int = 0,
    @SerializedName("success_rate") val successRate: Double? = null,
    @SerializedName("records_in_month") val recordsInMonth: List<ReportRecord> = emptyList(),
    @SerializedName("snatch_kg") val snatchKg: Double? = null,
    @SerializedName("clean_and_jerk_kg") val cleanAndJerkKg: Double? = null,
    @SerializedName("total_kg") val totalKg: Double? = null,
    @SerializedName("total_delta_kg") val totalDeltaKg: Double? = null,
    @SerializedName("body_weight_kg") val bodyWeightKg: Double? = null,
    val sinclair: Double? = null,
    @SerializedName("sinclair_delta") val sinclairDelta: Double? = null,
    @SerializedName("sinclair_points") val sinclairPoints: List<ReportSinclairPoint> = emptyList(),
    val weeks: List<ReportWeek> = emptyList(),
    @SerializedName("top_exercises") val topExercises: List<ReportTopExercise> = emptyList(),
)


// --- Etap A: sesje z miejscem ---

data class OwnSessionItem(
    @SerializedName("exercise_id") val exerciseId: String,
    val sets: Int,
    val reps: Int,
    @SerializedName("load_type") val loadType: String = "kg",
    @SerializedName("load_value") val loadValue: Double = 0.0,
)

data class OwnSessionBody(
    val date: String,
    val title: String? = null,
    @SerializedName("location_type") val locationType: String,
    @SerializedName("location_name") val locationName: String = "",
    @SerializedName("session_type") val sessionType: String,
    @SerializedName("starts_at_time") val startsAtTime: String? = null,
    val items: List<OwnSessionItem> = emptyList(),
)

data class OwnSessionResult(
    @SerializedName("assignment_id") val assignmentId: String? = null,
    @SerializedName("confirmation_status") val confirmationStatus: String? = null,
    val duplicate: Boolean = false,
)

data class SessionRow(
    @SerializedName("assignment_id") val assignmentId: String,
    @SerializedName("athlete_id") val athleteId: String? = null,
    @SerializedName("display_name") val displayName: String? = null,
    val date: String,
    @SerializedName("plan_name") val planName: String,
    @SerializedName("location_type") val locationType: String? = null,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("session_type") val sessionType: String? = null,
    @SerializedName("starts_at_time") val startsAtTime: String? = null,
    val source: String? = null,
    @SerializedName("confirmation_status") val confirmationStatus: String? = null,
    @SerializedName("has_log") val hasLog: Boolean = false,
)

data class SessionList(val sessions: List<SessionRow> = emptyList())

data class ConfirmSessionBody(val status: String)

data class ExerciseLite(
    val id: String,
    val name: String,
    val category: String? = null,
)

data class LocationStat(
    @SerializedName("location_type") val locationType: String,
    @SerializedName("location_label") val locationLabel: String,
    @SerializedName("planned_sessions") val plannedSessions: Int = 0,
    @SerializedName("completed_sessions") val completedSessions: Int = 0,
    @SerializedName("completion_percent") val completionPercent: Double = 0.0,
    @SerializedName("volume_kg") val volumeKg: Double = 0.0,
    @SerializedName("attendance_marked") val attendanceMarked: Int = 0,
    @SerializedName("attendance_present") val attendancePresent: Int = 0,
    @SerializedName("attendance_percent") val attendancePercent: Double = 0.0,
)

data class LocationStats(
    @SerializedName("by_location") val byLocation: List<LocationStat> = emptyList(),
)

// --- Etap B: program treningowy ---

data class MyProgramBlock(
    val id: String,
    val kind: String,
    @SerializedName("kind_label") val kindLabel: String,
    val name: String,
    @SerializedName("start_week") val startWeek: Int,
    @SerializedName("end_week") val endWeek: Int,
    val goal: String = "",
)

data class MyProgram(
    val id: String,
    val name: String,
    val weeks: Int,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date") val endDate: String,
    val visibility: String = "14_days",
    @SerializedName("current_week") val currentWeek: Int,
    @SerializedName("week_goal") val weekGoal: String = "",
    val block: MyProgramBlock? = null,
    @SerializedName("next_test_date") val nextTestDate: String? = null,
    @SerializedName("days_to_test") val daysToTest: Int? = null,
)

data class MyProgramResponse(val program: MyProgram? = null)

data class ProgramSummary(
    val id: String,
    val name: String,
    val weeks: Int,
    val status: String,
    @SerializedName("athlete_name") val athleteName: String? = null,
    @SerializedName("athlete_id") val athleteId: String? = null,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("current_week") val currentWeek: Int? = null,
    @SerializedName("target_event_name") val targetEventName: String? = null,
)

data class ProgramList(val programs: List<ProgramSummary> = emptyList())

data class ProgramRealizationWeek(
    @SerializedName("week_no") val weekNo: Int,
    val planned: Int = 0,
    val done: Int = 0,
    val missed: Int = 0,
    val upcoming: Int = 0,
)

data class ProgramRealization(
    @SerializedName("program_id") val programId: String,
    val name: String,
    val planned: Int = 0,
    val done: Int = 0,
    val missed: Int = 0,
    @SerializedName("extra_sessions") val extraSessions: Int = 0,
    @SerializedName("completion_percent") val completionPercent: Double = 0.0,
    @SerializedName("week_rows") val weekRows: List<ProgramRealizationWeek> = emptyList(),
)
