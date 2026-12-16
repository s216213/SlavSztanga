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
)

data class AssignBody(val date: String, @SerializedName("athlete_ids") val athleteIds: List<String>)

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
    @SerializedName("exercise_name") val exerciseName: String = "",
    val sets: Int = 0,
    val reps: Int = 0,
    @SerializedName("load_type") val loadType: String = "",
    @SerializedName("load_value") val loadValue: Double = 0.0,
    @SerializedName("percent_exercise_name") val sourceName: String? = null,
    @SerializedName("rest_seconds") val restSeconds: Int = 0,
    val notes: String = "",
)

data class PlanDetail(
    val id: String,
    val name: String,
    val notes: String = "",
    val items: List<PlanItemRow> = emptyList(),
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

data class AthleteForm(
    @SerializedName("display_name") val displayName: String = "",
    val current: FormCurrent = FormCurrent(),
    @SerializedName("recent_prs") val recentPrs: List<RecentPr> = emptyList(),
)

interface TrainerApi {
    @GET("api/v1/dashboard")
    suspend fun dashboard(@Query("date") date: String? = null): DashboardOut

    @GET("api/v1/alerts")
    suspend fun alerts(): AlertsOut

    @GET("api/v1/athletes")
    suspend fun athletes(): List<AthleteRow>

    @GET("api/v1/plans")
    suspend fun plans(): List<PlanRow>

    @POST("api/v1/plans/{id}/assign")
    suspend fun assign(@Path("id") id: String, @Body body: AssignBody)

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
