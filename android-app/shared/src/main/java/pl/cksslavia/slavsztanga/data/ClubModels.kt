package pl.cksslavia.slavsztanga.data

import com.google.gson.annotations.SerializedName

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
    /** Ukryte konto — widoczne tylko dla superadmina. */
    val hidden: Boolean = false,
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
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_ids") val groupIds: List<String>? = null,
    @SerializedName("group_names") val groupNames: List<String>? = null,
    @SerializedName("weight_category") val weightCategory: String? = null,
    /** Ukryte konto — widoczne tylko dla superadmina. */
    val hidden: Boolean = false,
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
