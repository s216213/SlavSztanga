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
)

data class ScheduleSession(
    @SerializedName("assignment_id") val assignmentId: String,
    val date: String,
    @SerializedName("plan_name") val planName: String,
    @SerializedName("plan_notes") val planNotes: String,
    val items: List<ScheduleItem>,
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
)

data class SyncBody(val logs: List<NewLog>)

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

data class MeView(
    val user: MeUser,
    val athlete: MeAthlete? = null,
    val modes: List<String> = emptyList(),
)

data class BodyWeightEntry(
    @SerializedName("recorded_on") val recordedOn: String,
    @SerializedName("weight_kg") val weightKg: Double,
)

data class BodyWeightList(val entries: List<BodyWeightEntry> = emptyList())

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
)

data class NotificationList(val notifications: List<NotificationRow>)

data class ReadBody(val ids: List<String>? = null)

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
