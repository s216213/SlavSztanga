package pl.cksslavia.slavsztanga.trener

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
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

    @POST("api/v1/athletes")
    suspend fun createAthlete(@Body body: NewAthleteBody): CreatedAthleteOut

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
        @Query("include_archived") includeArchived: Boolean? = null,
    ): List<ExerciseRow>

    // Słownik ćwiczeń CRUD (staff). Ciała idą jawnym JSON-em, żeby
    // czyszczenie video_url/record_lift wysyłało null, a nie brak pola.
    // DELETE ćwiczenia używanego w planach/dzienniku zwraca 409
    // z komunikatem i sugestią archiwizacji.
    @POST("api/v1/exercises")
    suspend fun createExercise(@Body body: JsonObject): ExerciseRow

    @PATCH("api/v1/exercises/{id}")
    suspend fun patchExercise(@Path("id") id: String, @Body body: JsonObject): ExerciseRow

    @DELETE("api/v1/exercises/{id}")
    suspend fun deleteExercise(@Path("id") id: String)

    @POST("api/v1/exercises/{id}/archive")
    suspend fun archiveExercise(@Path("id") id: String): ExerciseRow

    @POST("api/v1/exercises/{id}/restore")
    suspend fun restoreExercise(@Path("id") id: String): ExerciseRow

    // Osiągnięcia CRUD trenera (staff): edycja, archiwum, trwałe
    // usunięcie tylko z archiwum. Reguła idzie jawnym JSON-em.
    @GET("api/v1/admin/achievements")
    suspend fun achievementDefs(
        @Query("include_archived") includeArchived: Boolean? = null,
    ): AchievementDefsOut

    @POST("api/v1/admin/achievements")
    suspend fun createAchievement(@Body body: JsonObject)

    @PATCH("api/v1/admin/achievements/{id}")
    suspend fun patchAchievement(@Path("id") id: String, @Body body: JsonObject)

    /** DELETE = archiwizacja po stronie backendu. */
    @DELETE("api/v1/admin/achievements/{id}")
    suspend fun archiveAchievement(@Path("id") id: String)

    @POST("api/v1/admin/achievements/{id}/restore")
    suspend fun restoreAchievement(@Path("id") id: String)

    @DELETE("api/v1/admin/achievements/{id}/permanent")
    suspend fun deleteAchievementPermanent(@Path("id") id: String)

    @GET("api/v1/tags")
    suspend fun tags(
        @Query("include_archived") includeArchived: Boolean? = null,
    ): List<TagRow>

    @POST("api/v1/tags")
    suspend fun createTag(@Body body: TagBody): TagRow

    @PATCH("api/v1/tags/{id}")
    suspend fun patchTag(@Path("id") id: String, @Body body: TagBody): TagRow

    /** DELETE tagu = archiwizacja po stronie backendu. */
    @DELETE("api/v1/tags/{id}")
    suspend fun archiveTag(@Path("id") id: String)

    @POST("api/v1/tags/{id}/restore")
    suspend fun restoreTag(@Path("id") id: String)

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

    @POST("api/v1/records")
    suspend fun addRecord(@Body body: AddRecordBody)

    @PATCH("api/v1/records/{id}")
    suspend fun editRecord(@Path("id") id: String, @Body body: EditRecordBody)

    /** Trwałe usunięcie rekordu zawodnika (backend: DELETE /records/{id}/permanent). */
    @DELETE("api/v1/records/{id}/permanent")
    suspend fun deleteRecord(@Path("id") id: String)

    @POST("api/v1/plans/{id}/assign")
    suspend fun assign(@Path("id") id: String, @Body body: AssignBody): AssignedOut

    @GET("api/v1/attendance")
    suspend fun attendance(@Query("date") date: String? = null): AttendanceOut

    @PUT("api/v1/attendance")
    suspend fun markAttendance(@Body body: AttendanceMarkBody)

    // Harmonogram treningów (automatyczne nieobecności po terminie).
    // GET parsuje TrainingScheduleLogic.parseList (tablica albo wrapper),
    // zapis idzie jawnym JSON-em, żeby group_id: null nie zniknęło.
    @GET("api/v1/training-schedule")
    suspend fun trainingSchedule(): JsonElement

    @POST("api/v1/training-schedule")
    suspend fun createTrainingSchedule(@Body body: JsonObject)

    @PATCH("api/v1/training-schedule/{id}")
    suspend fun patchTrainingSchedule(@Path("id") id: String, @Body body: JsonObject)

    @DELETE("api/v1/training-schedule/{id}")
    suspend fun deleteTrainingSchedule(@Path("id") id: String)

    @GET("api/v1/plans/{id}")
    suspend fun plan(@Path("id") id: String): PlanDetail

    @GET("api/v1/athletes/{id}/form")
    suspend fun athleteForm(@Path("id") id: String): AthleteForm

    @GET("api/v1/sessions/extra")
    suspend fun extraSessions(): ExtraSessionsOut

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
