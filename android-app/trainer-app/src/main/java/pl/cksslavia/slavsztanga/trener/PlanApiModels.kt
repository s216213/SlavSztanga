package pl.cksslavia.slavsztanga.trener

import com.google.gson.annotations.SerializedName

data class GroupRow(val id: String, val name: String)

data class PlanItemRow(
    val id: String = "",
    @SerializedName("exercise_id") val exerciseId: String = "",
    @SerializedName("exercise_name") val exerciseName: String = "",
    val category: String = "",
    @SerializedName("record_lift") val recordLift: String? = null,
    val sets: Int = 0,
    val reps: Int = 0,
    @SerializedName("load_type") val loadType: String = "",
    @SerializedName("load_value") val loadValue: Double = 0.0,
    @SerializedName("percent_basis") val percentBasis: String? = null,
    @SerializedName("percent_exercise_id") val percentExerciseId: String? = null,
    @SerializedName("percent_exercise_name") val sourceName: String? = null,
    @SerializedName("rest_seconds") val restSeconds: Int = 0,
    val notes: String = "",
    val tempo: String = "",
    @SerializedName("complex_key") val complexKey: String = "",
    @SerializedName("set_loads") val setLoads: List<Double> = emptyList(),
    @SerializedName("set_load_types") val setLoadTypes: List<String> = emptyList(),
    @SerializedName("set_reps") val setReps: List<Int> = emptyList(),
    val section: String = "main",
)

data class PlanDetail(
    val id: String,
    val name: String,
    val kind: String = "day",
    val notes: String = "",
    val archived: Boolean = false,
    @SerializedName("updated_at") val updatedAt: String? = null,
    val items: List<PlanItemRow> = emptyList(),
)

data class PlanBody(
    val name: String,
    val kind: String = "day",
    val notes: String = "",
    @SerializedName("client_id") val clientId: String? = null,
    @SerializedName("base_updated_at") val baseUpdatedAt: String? = null,
)

data class PlanItemBody(
    @SerializedName("exercise_id") val exerciseId: String,
    val sets: Int,
    val reps: Int,
    @SerializedName("load_type") val loadType: String,
    @SerializedName("load_value") val loadValue: Double,
    @SerializedName("percent_basis") val percentBasis: String? = null,
    @SerializedName("percent_exercise_id") val percentExerciseId: String? = null,
    @SerializedName("rest_seconds") val restSeconds: Int = 0,
    val notes: String = "",
    val tempo: String = "",
    @SerializedName("complex_key") val complexKey: String = "",
    @SerializedName("set_loads") val setLoads: List<Double>? = null,
    @SerializedName("set_load_types") val setLoadTypes: List<String>? = null,
    @SerializedName("set_reps") val setReps: List<Int>? = null,
    val section: String = "main",
)

data class PlanItemsBody(
    val items: List<PlanItemBody>,
    @SerializedName("base_updated_at") val baseUpdatedAt: String? = null,
)

data class CopyBody(val name: String? = null)

data class TagRow(val id: String, val name: String, val archived: Boolean = false)

data class TagBody(val name: String)

data class ExerciseRow(
    val id: String,
    val name: String,
    val description: String = "",
    val category: String = "",
    @SerializedName("video_url") val videoUrl: String? = null,
    @SerializedName("record_lift") val recordLift: String? = null,
    val archived: Boolean = false,
    val tags: List<TagRow> = emptyList(),
)

data class TemplateDayRow(
    val weekday: Int,
    @SerializedName("plan_id") val planId: String,
    @SerializedName("plan_name") val planName: String = "",
)

data class WeekTemplateRow(
    val id: String,
    val name: String,
    val days: List<TemplateDayRow> = emptyList(),
)

data class TemplateDayBody(val weekday: Int, @SerializedName("plan_id") val planId: String)

data class WeekTemplateBody(val name: String, val days: List<TemplateDayBody>)

data class WeekAssignBody(
    @SerializedName("week_start") val weekStart: String,
    @SerializedName("athlete_ids") val athleteIds: List<String>,
    @SerializedName("group_id") val groupId: String? = null,
)

data class CopyWeekBody(val from: String, @SerializedName("athlete_ids") val athleteIds: List<String>)

data class AssignedOut(val assigned: Int = 0, val copied: Int = 0)

data class RecordsCurrent(
    val snatch: Double? = null,
    @SerializedName("clean_and_jerk") val cleanAndJerk: Double? = null,
    @SerializedName("back_squat") val backSquat: Double? = null,
    @SerializedName("front_squat") val frontSquat: Double? = null,
    val deadlift: Double? = null,
) {
    fun asMap(): Map<String, Double> = listOfNotNull(
        snatch?.let { "snatch" to it },
        cleanAndJerk?.let { "clean_and_jerk" to it },
        backSquat?.let { "back_squat" to it },
        frontSquat?.let { "front_squat" to it },
        deadlift?.let { "deadlift" to it },
    ).toMap()
}

data class RecordHistoryRow(
    val id: String = "",
    val lift: String = "",
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    @SerializedName("achieved_on") val achievedOn: String = "",
    val archived: Boolean = false,
)

data class RecordsOut(
    val current: RecordsCurrent = RecordsCurrent(),
    val history: List<RecordHistoryRow> = emptyList(),
)

data class FormCurrent(
    val snatch: Double? = null,
    @SerializedName("clean_and_jerk") val cleanAndJerk: Double? = null,
    val total: Double? = null,
    @SerializedName("body_weight_kg") val bodyWeightKg: Double? = null,
    val sinclair: Double? = null,
)

data class RecentPr(
    val lift: String = "",
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    @SerializedName("achieved_on") val achievedOn: String = "",
)

data class FormTrendPoint(
    val month: String = "",
    val total: Double? = null,
    val sinclair: Double? = null,
)

data class FormHeatmapMark(
    val date: String = "",
    val present: Boolean = false,
    val late: Boolean = false,
    val excused: Boolean = false,
    val auto: Boolean = false,
)

data class FormAttendance(
    val heatmap: List<FormHeatmapMark> = emptyList(),
)

data class AthleteForm(
    @SerializedName("display_name") val displayName: String = "",
    val current: FormCurrent = FormCurrent(),
    @SerializedName("recent_prs") val recentPrs: List<RecentPr> = emptyList(),
    val trend: List<FormTrendPoint> = emptyList(),
    val attendance: FormAttendance = FormAttendance(),
)
