package pl.cksslavia.slavsztanga.data

import com.google.gson.annotations.SerializedName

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
    @SerializedName("departure_at") val departureAt: String? = null,
    @SerializedName("departure_place") val departurePlace: String = "",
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
    /**
     * Wybrani odbiorcy przy visibility=selected. Backend zwraca ich
     * tylko staffowi w szczegółach; na liście pole może nie występować
     * (Gson zostawia null mimo wartości domyślnej) — czytać przez orEmpty().
     */
    val audience: List<EventAudienceMember>? = emptyList(),
    /**
     * Uczestnicy bez konta. Staff widzi zawsze, zgłoszony zawodnik też
     * (żeby wiedział, kto jedzie); pozostałym backend zwraca pustą listę.
     */
    @SerializedName("external_participants")
    val externalParticipants: List<ExternalParticipant>? = emptyList(),
)

/** Odbiorca wydarzenia o widoczności „Tylko wybrani" (tylko staff). */
data class EventAudienceMember(
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
)

/** Uczestnik wydarzenia bez konta w platformie (np. z innego klubu). */
data class ExternalParticipant(
    val id: String = "",
    @SerializedName("event_id") val eventId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    @SerializedName("group_label") val groupLabel: String? = null,
    @SerializedName("weight_category") val weightCategory: String? = null,
    val note: String? = null,
)

/** Dodanie/edycja zewnętrznego uczestnika (staff); pusty string czyści pole. */
data class ExternalParticipantBody(
    @SerializedName("display_name") val displayName: String,
    @SerializedName("group_label") val groupLabel: String = "",
    @SerializedName("weight_category") val weightCategory: String = "",
    val note: String = "",
)

data class EventEntry(
    @SerializedName("event_id") val eventId: String = "",
    @SerializedName("athlete_id") val athleteId: String = "",
    @SerializedName("display_name") val displayName: String = "",
    val sex: String? = null,
    @SerializedName("birth_date") val birthDate: String? = null,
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
    /** Prośba zawodnika o cofnięcie zgłoszenia; null = brak prośby. */
    @SerializedName("withdrawal_requested_at") val withdrawalRequestedAt: String? = null,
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
    /**
     * Odbiorcy przy visibility=selected (min. 1, pilnuje formularz
     * i backend). Przy innej widoczności wysyłamy pustą listę,
     * żeby zmiana z „Tylko wybrani" czyściła poprzedni wybór.
     */
    @SerializedName("audience_athlete_ids")
    val audienceAthleteIds: List<String> = emptyList(),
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

/** Decyzja trenera o prośbie zawodnika o cofnięcie zgłoszenia. */
data class WithdrawalDecisionBody(val approve: Boolean)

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
    /** Ukryte konto — backend pokazuje je tylko superadminowi. */
    val hidden: Boolean = false,
    @SerializedName("weight_category") val weightCategory: String? = null,
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("group_id") val groupId: String? = null,
    @SerializedName("group_ids") val groupIds: List<String>? = null,
    @SerializedName("group_names") val groupNames: List<String>? = null,
)

// --- Etap 2: plan startu, progresja ---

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

/** Godzina wyjazdu na zawody; pusty string czyści (Gson pomija null). */
data class DepartureBody(
    @SerializedName("departure_at") val departureAt: String,
    @SerializedName("departure_place") val departurePlace: String = "",
)
