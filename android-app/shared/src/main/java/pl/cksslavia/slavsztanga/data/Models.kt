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
    @SerializedName("rest_seconds") val restSeconds: Int = 0,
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
    @SerializedName("rest_seconds") val restSeconds: Int = 0,
    val notes: String = "",
    val tempo: String = "",
    @SerializedName("complex_key") val complexKey: String = "",
    @SerializedName("set_loads") val setLoads: List<Double>? = null,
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
    @SerializedName("display_name") val displayName: String,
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
)

data class Medal(
    val id: String,
    val name: String,
    val description: String,
    val earned: Boolean,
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

data class ClubCounts(
    val coaches: Int = 0,
    val athletes: Int = 0,
    val groups: Int = 0,
)

data class ClubRow(
    val id: String,
    val name: String = "",
    val city: String = "",
    val address: String = "",
    val description: String = "",
    @SerializedName("my_role") val myRole: String? = null,
    val counts: ClubCounts? = null,
)

data class ClubList(val clubs: List<ClubRow> = emptyList())

data class ClubCoach(
    @SerializedName("user_id") val userId: String,
    val login: String = "",
    @SerializedName("display_name") val displayName: String = "",
    val role: String = "coach",
    @SerializedName("club_role") val clubRole: String = "coach",
    val blocked: Boolean = false,
    @SerializedName("athlete_count") val athleteCount: Int = 0,
    @SerializedName("group_count") val groupCount: Int = 0,
)

data class ClubGroup(
    val id: String,
    @SerializedName("coach_id") val coachId: String = "",
    @SerializedName("coach_name") val coachName: String = "",
    val name: String = "",
    @SerializedName("athlete_count") val athleteCount: Int = 0,
)

data class ClubAthlete(
    @SerializedName("user_id") val userId: String,
    val login: String = "",
    @SerializedName("display_name") val displayName: String = "",
    @SerializedName("coach_id") val coachId: String = "",
    @SerializedName("coach_name") val coachName: String = "",
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("weight_category") val weightCategory: String? = null,
)

data class ClubDetail(
    val club: ClubRow,
    val counts: ClubCounts = ClubCounts(),
    @SerializedName("can_manage") val canManage: Boolean = false,
    val coaches: List<ClubCoach> = emptyList(),
    val groups: List<ClubGroup> = emptyList(),
    val athletes: List<ClubAthlete> = emptyList(),
)

data class NewClubCoachBody(
    val login: String,
    @SerializedName("display_name") val displayName: String,
    @SerializedName("club_role") val clubRole: String = "coach",
)

data class ClubMemberBody(
    val login: String? = null,
    @SerializedName("club_role") val clubRole: String,
)

data class CreatedClubAccount(
    val user: UserDto,
    @SerializedName("temporary_password") val temporaryPassword: String = "",
)

data class BodyWeightEntry(
    @SerializedName("recorded_on") val recordedOn: String,
    @SerializedName("weight_kg") val weightKg: Double,
)

data class BodyWeightList(
    val entries: List<BodyWeightEntry> = emptyList(),
    @SerializedName("target_weight_kg") val targetWeightKg: Double? = null,
)

data class WeightTargetBody(
    @SerializedName("target_weight_kg") val targetWeightKg: Double?,
)

data class NotificationRow(
    val id: String,
    val kind: String,
    val title: String,
    val body: String,
    @SerializedName("entity_type") val entityType: String? = null,
    @SerializedName("entity_id") val entityId: String? = null,
    @SerializedName("deep_link") val deepLink: String? = null,
    @SerializedName("read_at") val readAt: String? = null,
    @SerializedName("created_at") val createdAt: String = "",
    // Rola odbiorcy: "athlete" albo "coach" (null = starszy backend bez rozdzielenia).
    val audience: String? = null,
)

data class NotificationUnread(
    val athlete: Int = 0,
    val coach: Int = 0,
    val total: Int = 0,
)

data class NotificationList(
    val notifications: List<NotificationRow>,
    val unread: NotificationUnread? = null,
)

// ids = null + audience = oznacz wszystkie nieprzeczytane tylko tej roli;
// same ids = konkretne powiadomienia.
data class ReadBody(val ids: List<String>? = null, val audience: String? = null)

data class DeleteReadResult(val ok: Boolean = true, val deleted: Int = 0)

data class PlanRequestBody(val date: String? = null, val note: String? = null)

data class PresenceBody(val present: Boolean, val date: String? = null, val note: String? = null)

data class WellbeingBody(val score: Int? = null, val note: String? = null)

data class QuestionBody(val body: String)

data class ReminderBody(
    @SerializedName("athlete_id") val athleteId: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
    val title: String? = null,
    val body: String,
)

data class AnnouncementBody(
    @SerializedName("group_id") val groupId: String? = null,
    val title: String,
    val body: String,
)

data class MessageResult(
    val ok: Boolean = true,
    val recipients: Int? = null,
    @SerializedName("self_coach") val selfCoach: Boolean = false,
    @SerializedName("push_devices") val pushDevices: Int = 0,
    @SerializedName("push_accepted") val pushAccepted: Int = 0,
    @SerializedName("push_error") val pushError: String? = null,
)

// --- Zawody i wydarzenia ---

data class SportEvent(
    val id: String,
    @SerializedName("coach_id") val coachId: String = "",
    val name: String = "",
    val kind: String = "competition",
    @SerializedName("starts_at") val startsAt: String = "",
    @SerializedName("ends_at") val endsAt: String? = null,
    val location: String = "",
    val organizer: String = "",
    val description: String = "",
    val url: String? = null,
    @SerializedName("registration_deadline") val registrationDeadline: String? = null,
    val categories: String = "",
    val status: String = "draft",
    val visibility: String = "all",
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("coach_name") val coachName: String = "",
    @SerializedName("entries_count") val entriesCount: Int = 0,
    @SerializedName("confirmed_count") val confirmedCount: Int = 0,
    @SerializedName("my_entry_status") val myEntryStatus: String? = null,
    @SerializedName("can_manage") val canManage: Boolean = false,
    val entries: List<EventEntry> = emptyList(),
)

data class EventEntry(
    @SerializedName("event_id") val eventId: String = "",
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    val status: String = "invited",
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("weight_category_profile") val weightCategoryProfile: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("declared_snatch_kg") val declaredSnatchKg: Double? = null,
    @SerializedName("declared_clean_and_jerk_kg") val declaredCleanAndJerkKg: Double? = null,
    @SerializedName("body_weight_kg") val bodyWeightKg: Double? = null,
    @SerializedName("snatch_kg") val snatchKg: Double? = null,
    @SerializedName("clean_and_jerk_kg") val cleanAndJerkKg: Double? = null,
    @SerializedName("total_kg") val totalKg: Double? = null,
    val sinclair: Double? = null,
    val place: Int? = null,
    val note: String = "",
)

data class EventList(val events: List<SportEvent> = emptyList())

data class EventSaveResult(val event: SportEvent, val notified: Int = 0)

data class EventBody(
    val name: String,
    val kind: String,
    @SerializedName("starts_at") val startsAt: String,
    @SerializedName("ends_at") val endsAt: String? = null,
    val location: String = "",
    val organizer: String = "",
    val description: String = "",
    val url: String? = null,
    @SerializedName("registration_deadline") val registrationDeadline: String? = null,
    val categories: String = "",
    val status: String = "published",
    val visibility: String = "all",
    @SerializedName("group_id") val groupId: String? = null,
)

data class GroupLite(
    val id: String,
    val name: String = "",
    @SerializedName("coach_id") val coachId: String? = null,
    @SerializedName("coach_name") val coachName: String? = null,
    @SerializedName("club_id") val clubId: String? = null,
    @SerializedName("athlete_count") val athleteCount: Int = 0,
    @SerializedName("athlete_ids") val athleteIds: List<String>? = emptyList(),
)

data class GroupBody(val name: String)

data class GroupMembersBody(@SerializedName("athlete_ids") val athleteIds: List<String>)

data class GroupDeleteResult(val ok: Boolean = true, @SerializedName("detached_athletes") val detachedAthletes: Int = 0)

data class ConfirmEntryBody(
    val present: Boolean,
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("declared_snatch_kg") val declaredSnatchKg: Double? = null,
    @SerializedName("declared_clean_and_jerk_kg") val declaredCleanAndJerkKg: Double? = null,
)

data class AddEntriesBody(
    @SerializedName("athlete_ids") val athleteIds: List<String>,
    val status: String = "registered",
)

data class EntryUpdateBody(
    val status: String? = null,
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("declared_snatch_kg") val declaredSnatchKg: Double? = null,
    @SerializedName("declared_clean_and_jerk_kg") val declaredCleanAndJerkKg: Double? = null,
    @SerializedName("body_weight_kg") val bodyWeightKg: Double? = null,
    @SerializedName("snatch_kg") val snatchKg: Double? = null,
    @SerializedName("clean_and_jerk_kg") val cleanAndJerkKg: Double? = null,
    val place: Int? = null,
)

data class AthleteLite(
    @SerializedName("user_id") val userId: String,
    @SerializedName("display_name") val displayName: String = "",
    val login: String = "",
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
)

// --- Etap 2: plan startu, progresja, gotowość ---

data class StartStep(
    val lift: String = "snatch",
    val kind: String = "attempt",
    @SerializedName("sort_order") val sortOrder: Int = 1,
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    val reps: Int = 1,
    @SerializedName("minutes_before") val minutesBefore: Int? = null,
    val note: String = "",
)

data class WarmupSuggestion(
    @SerializedName("weight_kg") val weightKg: Double = 0.0,
    val reps: Int = 1,
    @SerializedName("minutes_before") val minutesBefore: Int = 10,
)

data class AttemptSuggestion(
    val lift: String = "snatch",
    @SerializedName("record_kg") val recordKg: Double? = null,
    @SerializedName("recent_form_kg") val recentFormKg: Double? = null,
    @SerializedName("base_kg") val baseKg: Double? = null,
    @SerializedName("attempts_kg") val attemptsKg: List<Double> = emptyList(),
    val warmup: List<WarmupSuggestion> = emptyList(),
    val rationale: String = "",
)

data class StartPlan(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    @SerializedName("bar_kg") val barKg: Double = 20.0,
    @SerializedName("collar_kg") val collarKg: Double = 2.5,
    val notes: String = "",
    val saved: Boolean = false,
    val steps: List<StartStep> = emptyList(),
    val suggestions: List<AttemptSuggestion> = emptyList(),
)

data class StartPlansResponse(
    @SerializedName("event_id") val eventId: String = "",
    @SerializedName("can_manage") val canManage: Boolean = false,
    val plans: List<StartPlan> = emptyList(),
)

data class StartStepBody(
    val lift: String,
    val kind: String,
    @SerializedName("weight_kg") val weightKg: Double,
    val reps: Int = 1,
    @SerializedName("minutes_before") val minutesBefore: Int? = null,
    val note: String = "",
)

data class StartPlanBody(
    @SerializedName("bar_kg") val barKg: Double,
    @SerializedName("collar_kg") val collarKg: Double,
    val notes: String = "",
    val steps: List<StartStepBody> = emptyList(),
)

data class StartPlanSaveResult(val plan: StartPlan)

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

data class ReadinessCheckin(
    val id: String = "",
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("athlete_name") val athleteName: String = "",
    @SerializedName("checkin_date") val checkinDate: String = "",
    @SerializedName("sleep_hours") val sleepHours: Double = 0.0,
    @SerializedName("sleep_quality") val sleepQuality: Int = 3,
    val pain: Int = 1,
    val fatigue: Int = 1,
    val score: Int = 0,
    val note: String? = null,
    val alert: Boolean = false,
    @SerializedName("alert_reasons") val alertReasons: List<String> = emptyList(),
)

data class ReadinessMe(
    @SerializedName("athlete_id") val athleteId: String = "",
    val today: ReadinessCheckin? = null,
    val history: List<ReadinessCheckin> = emptyList(),
)

data class CheckinBody(
    val date: String? = null,
    @SerializedName("sleep_hours") val sleepHours: Double,
    @SerializedName("sleep_quality") val sleepQuality: Int,
    val pain: Int,
    val fatigue: Int,
    val note: String = "",
)

data class CheckinResult(
    val checkin: ReadinessCheckin,
    @SerializedName("notified_coach") val notifiedCoach: Boolean = false,
)

data class AthleteReadiness(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    @SerializedName("group_name") val groupName: String? = null,
    val latest: ReadinessCheckin? = null,
    @SerializedName("average_score") val averageScore: Double? = null,
    val checkins: Int = 0,
    val history: List<ReadinessCheckin> = emptyList(),
)

data class AthletesReadiness(val athletes: List<AthleteReadiness> = emptyList())

data class ReadinessAlert(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    val detail: String = "",
    val date: String? = null,
)

data class ReadinessAlerts(val alerts: List<ReadinessAlert> = emptyList())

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
    @SerializedName("readiness_checkins") val readinessCheckins: Int = 0,
    @SerializedName("readiness_avg_score") val readinessAvgScore: Double? = null,
    @SerializedName("readiness_avg_sleep_hours") val readinessAvgSleepHours: Double? = null,
    @SerializedName("readiness_alerts") val readinessAlerts: Int = 0,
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
