package pl.cksslavia.slavsztanga.trener

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import retrofit2.http.PATCH
import retrofit2.http.GET

/**
 * Termin z harmonogramu treningów: po jego zakończeniu backend oznacza
 * automatyczną nieobecność zawodnikom bez oznaczenia obecności.
 * [weekday] 1 = poniedziałek … 7 = niedziela, godziny „HH:MM",
 * [groupId] null = termin całego klubu.
 */
data class TrainingScheduleEntry(
    val id: String = "",
    @SerializedName("club_id") val clubId: String = "",
    @SerializedName("group_id") val groupId: String? = null,
    val weekday: Int = 1,
    @SerializedName("start_time") val startTime: String = "",
    @SerializedName("end_time") val endTime: String = "",
    val active: Boolean = true,
)

data class TrainingScheduleBody(
    @SerializedName("club_id") val clubId: String,
    @SerializedName("group_id") val groupId: String? = null,
    val weekday: Int,
    @SerializedName("start_time") val startTime: String,
    @SerializedName("end_time") val endTime: String,
    val active: Boolean = true,
)

/**
 * Jawny JSON ciała zapisu: Gson pomija pola null, a przy edycji przejście
 * z grupy na cały klub wymaga wysłania `group_id: null` (inaczej PATCH
 * mógłby potraktować brak pola jako „bez zmiany").
 */
fun TrainingScheduleBody.toJsonObject(): JsonObject = JsonObject().apply {
    addProperty("club_id", clubId)
    if (groupId == null) add("group_id", JsonNull.INSTANCE) else addProperty("group_id", groupId)
    addProperty("weekday", weekday)
    addProperty("start_time", startTime)
    addProperty("end_time", endTime)
    addProperty("active", active)
}

/** Czysta logika harmonogramu: etykiety, walidacja PL i parsowanie listy. */
object TrainingScheduleLogic {
    private val timePattern = Regex("""^(\d{1,2}):(\d{2})$""")

    fun weekdayLabel(weekday: Int): String = when (weekday) {
        1 -> "Poniedziałek"
        2 -> "Wtorek"
        3 -> "Środa"
        4 -> "Czwartek"
        5 -> "Piątek"
        6 -> "Sobota"
        7 -> "Niedziela"
        else -> "Dzień $weekday"
    }

    fun weekdayShortLabel(weekday: Int): String = when (weekday) {
        1 -> "Pon"
        2 -> "Wt"
        3 -> "Śr"
        4 -> "Czw"
        5 -> "Pt"
        6 -> "Sob"
        7 -> "Ndz"
        else -> "$weekday"
    }

    /** „9:05" -> „09:05"; null, gdy to nie jest poprawna godzina. */
    fun normalizeTime(value: String): String? {
        val match = timePattern.matchEntire(value.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return "%02d:%02d".format(hour, minute)
    }

    /** Godzina z API do wyświetlenia/edycji („15:00:00" -> „15:00"). */
    fun displayTime(value: String): String = normalizeTime(value.take(5)) ?: value

    /**
     * Pierwszy błąd walidacji po polsku albo null, gdy termin jest poprawny.
     * [groupClubId] to klub wybranej grupy (null = cały klub albo klub
     * grupy nieznany po stronie klienta — wtedy rozstrzyga backend).
     */
    fun validate(
        clubId: String?,
        groupClubId: String?,
        weekday: Int,
        startTime: String,
        endTime: String,
    ): String? {
        if (clubId.isNullOrBlank()) return "Wybierz klub."
        if (groupClubId != null && groupClubId != clubId) {
            return "Wybrana grupa nie należy do wybranego klubu."
        }
        if (weekday !in 1..7) return "Wybierz dzień tygodnia."
        val start = normalizeTime(startTime)
            ?: return "Godzina rozpoczęcia musi mieć format GG:MM, np. 15:00."
        val end = normalizeTime(endTime)
            ?: return "Godzina zakończenia musi mieć format GG:MM, np. 18:00."
        if (end <= start) {
            return "Godzina zakończenia musi być późniejsza niż godzina rozpoczęcia."
        }
        return null
    }

    fun sorted(entries: List<TrainingScheduleEntry>): List<TrainingScheduleEntry> =
        entries.sortedWith(
            compareBy<TrainingScheduleEntry> { it.weekday }
                .thenBy { displayTime(it.startTime) }
                .thenBy { it.clubId }
                .thenBy { it.groupId.orEmpty() },
        )

    /**
     * Lista terminów z odpowiedzi GET: goła tablica albo obiekt z tablicą
     * pod kluczem entries/schedule/items/data. Ręczne parsowanie pilnuje
     * wartości domyślnych (np. brak `active` = aktywny), których Gson przy
     * refleksji na data class nie stosuje.
     */
    fun parseList(json: JsonElement?): List<TrainingScheduleEntry> {
        val array = when {
            json == null || json.isJsonNull -> return emptyList()
            json.isJsonArray -> json.asJsonArray
            json.isJsonObject -> listOf("entries", "schedule", "items", "data")
                .firstNotNullOfOrNull { key ->
                    json.asJsonObject.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
                } ?: return emptyList()
            else -> return emptyList()
        }
        return sorted(
            array.mapNotNull { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val id = obj.stringOrNull("id") ?: return@mapNotNull null
                TrainingScheduleEntry(
                    id = id,
                    clubId = obj.stringOrNull("club_id").orEmpty(),
                    groupId = obj.stringOrNull("group_id"),
                    weekday = obj.intOrNull("weekday") ?: 1,
                    startTime = obj.stringOrNull("start_time").orEmpty(),
                    endTime = obj.stringOrNull("end_time").orEmpty(),
                    active = obj.booleanOrNull("active") ?: true,
                )
            },
        )
    }

    private fun JsonObject.stringOrNull(name: String): String? =
        get(name)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asString }.getOrNull() }

    private fun JsonObject.intOrNull(name: String): Int? =
        get(name)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.booleanOrNull(name: String): Boolean? =
        get(name)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asBoolean }.getOrNull() }
}
