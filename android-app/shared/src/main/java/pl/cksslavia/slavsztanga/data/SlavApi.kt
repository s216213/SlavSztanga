package pl.cksslavia.slavsztanga.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.PUT
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import okhttp3.ResponseBody
import retrofit2.http.Query
import retrofit2.http.Streaming

interface SlavApi {
    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginBody): SessionDto

    @POST("api/v1/auth/change-password")
    suspend fun changePassword(@Body body: PasswordBody): SessionDto

    @GET("api/v1/schedule")
    suspend fun schedule(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("as_athlete") asAthlete: Boolean = true,
    ): ScheduleOut

    /** Harmonogram treningów zawodnika (klub/grupa, ustala trener). */
    @GET("api/v1/training-schedule/mine")
    suspend fun myTrainingSchedule(): TrainingScheduleList

    @POST("api/v1/logs")
    suspend fun createLog(@Body body: NewLog): LogWrite

    @POST("api/v1/sync")
    suspend fun sync(@Body body: SyncBody): SyncResponse

    // Kolejka zapisu trenera offline (SyncWorker w module shared).
    @POST("api/v1/plans")
    suspend fun createPlanQueued(@Body body: PlanSaveBody): PlanSaveResult

    @PATCH("api/v1/plans/{id}")
    suspend fun patchPlanQueued(
        @Path("id") id: String,
        @Body body: PlanSaveBody,
    ): PlanSaveResult

    @PUT("api/v1/plans/{id}/items")
    suspend fun replacePlanItemsQueued(
        @Path("id") id: String,
        @Body body: PlanItemsSaveBody,
    ): PlanSaveResult

    @POST("api/v1/plans/{id}/assign")
    suspend fun assignPlanQueued(
        @Path("id") id: String,
        @Body body: AssignSaveBody,
    )

    @PUT("api/v1/attendance")
    suspend fun markAttendanceQueued(@Body body: AttendanceSaveBody)

    @GET("api/v1/records")
    suspend fun records(): RecordsView

    @POST("api/v1/records/confirm")
    suspend fun confirm(@Body body: ConfirmBody): LogWrite

    /** Edycja własnego rekordu (ciężar i data). */
    @PATCH("api/v1/records/{id}")
    suspend fun editRecord(@Path("id") id: String, @Body body: EditRecordBody)

    /** Trwałe usunięcie własnego rekordu (backend: DELETE /records/{id}/permanent). */
    @DELETE("api/v1/records/{id}/permanent")
    suspend fun deleteRecord(@Path("id") id: String)

    @GET("api/v1/me")
    suspend fun me(): MeView

    /** Flagi funkcji (mapa); parsuje FeatureFlagParser, cache w FlagStore. */
    @GET("api/v1/flags")
    suspend fun flags(): JsonElement

    /** Historia startów zawodnika (własna albo podopiecznego trenera). */
    @GET("api/v1/athletes/{id}/starts")
    suspend fun athleteStarts(@Path("id") id: String): JsonElement

    /** Dodanie historycznego startu przez trenera. */
    @POST("api/v1/athletes/{id}/starts")
    suspend fun createAthleteStart(
        @Path("id") id: String,
        @Body body: JsonObject,
    ): JsonElement

    /** Statystyki premium zawodnika (serie, rekordy, porównania). */
    @GET("api/v1/athletes/{id}/stats")
    suspend fun athleteStats(@Path("id") id: String): JsonElement

    @GET("api/v1/body-weight")
    suspend fun bodyWeights(): BodyWeightList

    @POST("api/v1/body-weight")
    suspend fun bodyWeight(@Body body: WeightBody)

    @DELETE("api/v1/body-weight")
    suspend fun deleteBodyWeight(@Query("recorded_on") recordedOn: String)

    @POST("api/v1/body-weight/target")
    suspend fun bodyWeightTarget(@Body body: WeightTargetBody)

    @GET("api/v1/ranking")
    suspend fun ranking(): RankResponse

    @GET("api/v1/logs")
    suspend fun logs(): List<WorkoutLog>

    /** Czyści całą historię treningów (backend wymaga confirm=true, audyt). */
    @DELETE("api/v1/logs")
    suspend fun clearLogs(@Query("confirm") confirm: Boolean = true)

    @GET("api/v1/me/achievements")
    suspend fun achievements(): MedalList

    /** Osiągnięcia zawodnika dla trenera (backend pilnuje dostępu). */
    @GET("api/v1/athletes/{id}/achievements")
    suspend fun athleteAchievements(@Path("id") id: String): MedalList

    @GET("api/v1/progress")
    suspend fun progress(@Query("athlete_id") athleteId: String? = null): ProgressView

    @GET("api/v1/attendance/me")
    suspend fun attendance(): AttendanceMe

    @POST("api/v1/devices")
    suspend fun device(@Body body: DeviceBody)

    @POST("api/v1/devices/unregister")
    suspend fun unregisterDevice(@Body body: DeviceBody)

    @GET("api/v1/notifications")
    suspend fun notifications(@Query("audience") audience: String? = null): NotificationList

    @POST("api/v1/notifications/read")
    suspend fun readNotifications(@Body body: ReadBody)

    @DELETE("api/v1/notifications/{id}")
    suspend fun deleteNotification(@Path("id") id: String)

    @POST("api/v1/notifications/{id}/restore")
    suspend fun restoreNotification(@Path("id") id: String)

    @POST("api/v1/notifications/delete-read")
    suspend fun deleteReadNotifications(@Query("audience") audience: String? = null): DeleteReadResult

    @POST("api/v1/messages/plan-request")
    suspend fun planRequest(@Body body: PlanRequestBody): MessageResult

    @POST("api/v1/messages/presence")
    suspend fun presence(@Body body: PresenceBody): MessageResult

    @POST("api/v1/messages/question")
    suspend fun question(@Body body: QuestionBody): MessageResult

    @POST("api/v1/messages/reminder")
    suspend fun reminder(@Body body: ReminderBody): MessageResult

    @POST("api/v1/messages/announcement")
    suspend fun announcement(@Body body: AnnouncementBody): MessageResult

    @GET("api/v1/events")
    suspend fun events(): EventList

    @GET("api/v1/events/{id}")
    suspend fun event(@Path("id") id: String): SportEvent

    @POST("api/v1/events")
    suspend fun createEvent(@Body body: EventBody): EventSaveResult

    @PATCH("api/v1/events/{id}")
    suspend fun updateEvent(@Path("id") id: String, @Body body: EventBody): EventSaveResult

    @DELETE("api/v1/events/{id}")
    suspend fun deleteEvent(@Path("id") id: String)

    @PATCH("api/v1/events/{id}/departure")
    suspend fun setDeparture(
        @Path("id") id: String,
        @Body body: pl.cksslavia.slavsztanga.data.DepartureBody,
    ): EventSaveResult

    @POST("api/v1/events/{id}/confirm")
    suspend fun confirmEntry(@Path("id") id: String, @Body body: ConfirmEntryBody)

    @POST("api/v1/events/{id}/entries")
    suspend fun addEntries(@Path("id") id: String, @Body body: AddEntriesBody)

    @PATCH("api/v1/events/{id}/entries/{athleteId}")
    suspend fun updateEntry(
        @Path("id") id: String,
        @Path("athleteId") athleteId: String,
        @Body body: EntryUpdateBody,
    )

    /** Zawodnik prosi o cofnięcie własnego zgłoszenia (push do trenera). */
    @POST("api/v1/events/{id}/withdraw")
    suspend fun requestWithdrawal(@Path("id") id: String)

    /** Trener zatwierdza (usuwa zgłoszenie) albo odrzuca prośbę zawodnika. */
    @POST("api/v1/events/{id}/entries/{athleteId}/withdrawal-decision")
    suspend fun withdrawalDecision(
        @Path("id") id: String,
        @Path("athleteId") athleteId: String,
        @Body body: WithdrawalDecisionBody,
    )

    /** Trener cofa zgłoszenie od razu (push do zawodnika). */
    @DELETE("api/v1/events/{id}/entries/{athleteId}")
    suspend fun deleteEntry(
        @Path("id") id: String,
        @Path("athleteId") athleteId: String,
    )

    // Uczestnicy bez konta (staff): dodaj / edytuj / usuń.
    // Eventy obu aplikacji idą przez SlavApi (shared), TrainerApi ich nie ma.
    @POST("api/v1/events/{id}/external-participants")
    suspend fun addExternalParticipant(
        @Path("id") id: String,
        @Body body: ExternalParticipantBody,
    )

    @PATCH("api/v1/events/{id}/external-participants/{pid}")
    suspend fun updateExternalParticipant(
        @Path("id") id: String,
        @Path("pid") pid: String,
        @Body body: ExternalParticipantBody,
    )

    @DELETE("api/v1/events/{id}/external-participants/{pid}")
    suspend fun deleteExternalParticipant(
        @Path("id") id: String,
        @Path("pid") pid: String,
    )

    @GET("api/v1/athletes")
    suspend fun athletes(): List<AthleteLite>

    @GET("api/v1/groups")
    suspend fun groups(): List<GroupLite>

    @POST("api/v1/groups")
    suspend fun createGroup(@Body body: GroupBody): GroupLite

    @PATCH("api/v1/groups/{id}")
    suspend fun renameGroup(@Path("id") id: String, @Body body: GroupBody): GroupLite

    @DELETE("api/v1/groups/{id}")
    suspend fun deleteGroup(@Path("id") id: String): GroupDeleteResult

    // Panel klubu: lista klubów konta, szczegóły (zakres wg roli
    // klubowej egzekwuje backend), konta trenerskie i członkostwa.
    @GET("api/v1/clubs")
    suspend fun clubs(): ClubList

    @GET("api/v1/clubs/{id}")
    suspend fun club(@Path("id") id: String): ClubDetail

    @POST("api/v1/clubs/{id}/coaches")
    suspend fun createClubCoach(
        @Path("id") id: String,
        @Body body: NewClubCoachBody,
    ): CreatedClubAccount

    @POST("api/v1/clubs/{id}/members")
    suspend fun addClubMember(@Path("id") id: String, @Body body: ClubMemberBody)

    @PATCH("api/v1/clubs/{id}/members/{userId}")
    suspend fun patchClubMember(
        @Path("id") id: String,
        @Path("userId") userId: String,
        @Body body: ClubMemberBody,
    )

    @DELETE("api/v1/clubs/{id}/members/{userId}")
    suspend fun removeClubMember(@Path("id") id: String, @Path("userId") userId: String)

    @PUT("api/v1/groups/{id}/members")
    suspend fun setGroupMembers(
        @Path("id") id: String,
        @Body body: GroupMembersBody,
    ): GroupLite

    // --- Etap 2: plan startu, progresja ---

    @GET("api/v1/events/{id}/start-plans")
    suspend fun startPlans(@Path("id") id: String): StartPlansResponse

    @PUT("api/v1/events/{id}/entries/{athleteId}/start-plan")
    suspend fun saveStartPlan(
        @Path("id") id: String,
        @Path("athleteId") athleteId: String,
        @Body body: StartPlanBody,
    ): StartPlanSaveResult

    @POST("api/v1/progression/generate")
    suspend fun generateProgression(@Body body: GenerateProgressionBody)

    @GET("api/v1/progression/proposals")
    suspend fun progressionProposals(
        @Query("status") status: String = "pending",
    ): ProgressionList

    @POST("api/v1/progression/proposals/{id}/accept")
    suspend fun acceptProposal(@Path("id") id: String): ProgressionDecisionResult

    @POST("api/v1/progression/proposals/{id}/reject")
    suspend fun rejectProposal(@Path("id") id: String): ProgressionDecisionResult

    // --- Raport miesięczny (pozycja 8) ---

    @GET("api/v1/athletes/{id}/monthly-report/summary")
    suspend fun monthlyReportSummary(
        @Path("id") id: String,
        @Query("month") month: String,
    ): MonthlyReport

    // --- Etap A: sesje z miejscem ---

    @POST("api/v1/sessions/own")
    suspend fun ownSession(@Body body: OwnSessionBody): OwnSessionResult

    @GET("api/v1/sessions/pending")
    suspend fun pendingSessions(): SessionList

    @PATCH("api/v1/assignments/{id}/confirm")
    suspend fun confirmSession(
        @Path("id") id: String,
        @Body body: ConfirmSessionBody,
    )

    @GET("api/v1/sessions")
    suspend fun sessions(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("location_type") locationType: String? = null,
        @Query("athlete_id") athleteId: String? = null,
    ): SessionList

    @GET("api/v1/stats/by-location")
    suspend fun statsByLocation(
        @Query("athlete_id") athleteId: String? = null,
    ): LocationStats

    @GET("api/v1/exercises")
    suspend fun exercises(): List<ExerciseLite>

    // --- Etap B: program treningowy ---

    @GET("api/v1/programs/me/current")
    suspend fun myProgram(): MyProgramResponse

    @GET("api/v1/programs")
    suspend fun programs(): ProgramList

    /** Szkic programu usuwany na stałe, opublikowany archiwizowany. */
    @DELETE("api/v1/programs/{id}")
    suspend fun deleteProgram(@Path("id") id: String)

    @GET("api/v1/programs/{id}/realization")
    suspend fun programRealization(@Path("id") id: String): ProgramRealization

    @Streaming
    @GET("api/v1/athletes/{id}/monthly-report")
    suspend fun monthlyReportPdf(
        @Path("id") id: String,
        @Query("month") month: String,
    ): ResponseBody
}
