package pl.cksslavia.slavsztanga.trener

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import pl.cksslavia.slavsztanga.shared.BuildConfig
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.PATCH
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import javax.inject.Singleton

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
    val login: String = "",
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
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
)

data class AttendanceOut(val date: String = "", val marks: List<AttendanceRow> = emptyList())

data class AttendanceMark(
    @SerializedName("athlete_id") val athleteId: String,
    val present: Boolean,
    val late: Boolean = false,
    val excused: Boolean = false,
)

data class AttendanceMarkBody(val date: String, val marks: List<AttendanceMark>)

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
    val section: String = "main",
)

data class PlanItemsBody(
    val items: List<PlanItemBody>,
    @SerializedName("base_updated_at") val baseUpdatedAt: String? = null,
)

data class CopyBody(val name: String? = null)

data class TagRow(val id: String, val name: String, val archived: Boolean = false)

data class ExerciseRow(
    val id: String,
    val name: String,
    val description: String = "",
    val category: String = "",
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

data class RecordsOut(val current: RecordsCurrent = RecordsCurrent())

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

interface TrainerApi {
    @GET("api/v1/dashboard")
    suspend fun dashboard(@Query("date") date: String? = null): DashboardOut

    @GET("api/v1/coach/weekly-summary")
    suspend fun weeklySummary(): WeeklySummaryOut

    @GET("api/v1/coach/muted-athletes")
    suspend fun mutedAthletes(): MutedAthletesOut

    @POST("api/v1/coach/muted-athletes/{id}")
    suspend fun setMutedAthlete(@Path("id") id: String, @Body body: MutedBody)

    @GET("api/v1/coach/team-sinclair")
    suspend fun teamSinclair(): TeamSinclairOut

    @GET("api/v1/alerts")
    suspend fun alerts(): AlertsOut

    @GET("api/v1/athletes")
    suspend fun athletes(): List<AthleteRow>

    @GET("api/v1/plans")
    suspend fun plans(@Query("include_archived") includeArchived: Boolean? = null): List<PlanRow>

    @POST("api/v1/plans")
    suspend fun createPlan(@Body body: PlanBody): PlanDetail

    @PATCH("api/v1/plans/{id}")
    suspend fun patchPlan(@Path("id") id: String, @Body body: PlanBody): PlanDetail

    @DELETE("api/v1/plans/{id}")
    suspend fun archivePlan(@Path("id") id: String)

    @POST("api/v1/plans/{id}/restore")
    suspend fun restorePlan(@Path("id") id: String)

    @PUT("api/v1/plans/{id}/items")
    suspend fun replacePlanItems(@Path("id") id: String, @Body body: PlanItemsBody): PlanDetail

    @POST("api/v1/plans/{id}/copy")
    suspend fun copyPlan(@Path("id") id: String, @Body body: CopyBody): PlanDetail

    @GET("api/v1/exercises")
    suspend fun exercises(
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("tags") tags: String? = null,
    ): List<ExerciseRow>

    @GET("api/v1/tags")
    suspend fun tags(): List<TagRow>

    @GET("api/v1/week-templates")
    suspend fun weekTemplates(): List<WeekTemplateRow>

    @POST("api/v1/week-templates")
    suspend fun createWeekTemplate(@Body body: WeekTemplateBody)

    @PATCH("api/v1/week-templates/{id}")
    suspend fun patchWeekTemplate(@Path("id") id: String, @Body body: WeekTemplateBody)

    @DELETE("api/v1/week-templates/{id}")
    suspend fun deleteWeekTemplate(@Path("id") id: String)

    @POST("api/v1/week-templates/{id}/copy")
    suspend fun copyWeekTemplate(@Path("id") id: String, @Body body: CopyBody)

    @POST("api/v1/week-templates/{id}/assign")
    suspend fun assignWeekTemplate(@Path("id") id: String, @Body body: WeekAssignBody): AssignedOut

    @POST("api/v1/assignments/copy-week")
    suspend fun copyWeek(@Body body: CopyWeekBody): AssignedOut

    @GET("api/v1/records")
    suspend fun records(@Query("athlete_id") athleteId: String): RecordsOut

    @POST("api/v1/plans/{id}/assign")
    suspend fun assign(@Path("id") id: String, @Body body: AssignBody): AssignedOut

    @GET("api/v1/attendance")
    suspend fun attendance(@Query("date") date: String? = null): AttendanceOut

    @PUT("api/v1/attendance")
    suspend fun markAttendance(@Body body: AttendanceMarkBody)

    @GET("api/v1/plans/{id}")
    suspend fun plan(@Path("id") id: String): PlanDetail

    @GET("api/v1/athletes/{id}/form")
    suspend fun athleteForm(@Path("id") id: String): AthleteForm

    @GET("api/v1/groups")
    suspend fun groups(): List<GroupRow>
}

@Module
@InstallIn(SingletonComponent::class)
object TrainerModule {
    @Provides
    @Singleton
    fun trainerApi(client: OkHttpClient, gson: Gson): TrainerApi =
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL.trimEnd('/') + "/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(TrainerApi::class.java)
}
