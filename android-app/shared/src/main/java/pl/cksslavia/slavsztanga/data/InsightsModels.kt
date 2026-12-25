package pl.cksslavia.slavsztanga.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject

/**
 * Modele historii startów, statystyk i ważenia.
 * Endpointy: GET/POST /api/v1/athletes/{id}/starts,
 * GET /api/v1/athletes/{id}/stats. Parsowanie jest tolerancyjne
 * (tablica albo wrapper, aliasy pól), jak harmonogram treningów —
 * drobna różnica kształtu backendu nie wywala ekranu.
 */

data class AthleteStart(
    val id: String = "",
    val date: String = "",
    val competition: String = "",
    val category: String? = null,
    val snatchAttempts: List<Double?> = emptyList(),
    val cleanAndJerkAttempts: List<Double?> = emptyList(),
    val snatchKg: Double? = null,
    val cleanAndJerkKg: Double? = null,
    val totalKg: Double? = null,
    val bodyWeightKg: Double? = null,
    val place: Int? = null,
    val sinclair: Double? = null,
    val notes: String = "",
) {
    /** Wynik dwuboju: z pola albo suma najlepszych prób. */
    val total: Double?
        get() = totalKg ?: run {
            val snatch = snatchKg ?: snatchAttempts.filterNotNull().maxOrNull()
            val jerk = cleanAndJerkKg ?: cleanAndJerkAttempts.filterNotNull().maxOrNull()
            if (snatch != null && jerk != null) snatch + jerk else null
        }
}

data class StatPoint(val date: String = "", val value: Double = 0.0)

data class StatRecord(
    val lift: String = "",
    val kg: Double? = null,
    val date: String? = null,
)

data class StatComparison(
    val label: String = "",
    val value: Double? = null,
    val delta: Double? = null,
    val unit: String = "",
)

data class AthleteStats(
    val sinclair: List<StatPoint> = emptyList(),
    val total: List<StatPoint> = emptyList(),
    val snatch: List<StatPoint> = emptyList(),
    val cleanAndJerk: List<StatPoint> = emptyList(),
    val attendance: List<StatPoint> = emptyList(),
    val volume: List<StatPoint> = emptyList(),
    val records: List<StatRecord> = emptyList(),
    val comparisons: List<StatComparison> = emptyList(),
    val currentSinclair: Double? = null,
    val currentTotal: Double? = null,
    val attendancePercent: Double? = null,
    val streak: Int? = null,
    val bodyWeightKg: Double? = null,
    val weightCategory: String? = null,
) {
    val isEmpty: Boolean
        get() = listOf(sinclair, total, snatch, cleanAndJerk, attendance, volume)
            .all { it.isEmpty() } && records.isEmpty() && comparisons.isEmpty() &&
            currentSinclair == null && currentTotal == null
}

/** Status masy względem kategorii wagowej (ważenie). */
enum class WeighStatus { IN_CATEGORY, CLOSE, OVER, NO_CATEGORY, NO_WEIGHT }

data class WeighAssessment(
    val status: WeighStatus,
    /** Limit kategorii w kg; null dla kategorii otwartej (+110) i braku. */
    val limitKg: Double?,
    /** Masa minus limit: ujemna = zapas, dodatnia = nadwyżka. */
    val deltaKg: Double?,
) {
    val label: String
        get() = when (status) {
            WeighStatus.IN_CATEGORY -> "W kategorii"
            WeighStatus.CLOSE -> "Blisko limitu"
            WeighStatus.OVER -> "Powyżej kategorii"
            WeighStatus.NO_CATEGORY -> "Brak kategorii"
            WeighStatus.NO_WEIGHT -> "Brak pomiaru"
        }
}

object WeighLogic {
    /** "65", "65 kg", "U20 M 65 kg" -> 65; "+110" -> null (kategoria otwarta). */
    fun categoryLimit(category: String?): Double? {
        val raw = category?.trim().orEmpty()
        if (raw.isEmpty() || raw.startsWith("+")) return null
        val numbers = Regex("""\d+(?:[.,]\d+)?""").findAll(raw)
            .mapNotNull { it.value.replace(',', '.').toDoubleOrNull() }
            .filter { it in 30.0..200.0 }
            .toList()
        // Kategoria to zwykle ostatnia sensowna liczba ("U20 M 65 kg" -> 65).
        return numbers.lastOrNull()
    }

    fun assess(bodyWeightKg: Double?, category: String?): WeighAssessment {
        val limit = categoryLimit(category)
        if (bodyWeightKg == null) return WeighAssessment(WeighStatus.NO_WEIGHT, limit, null)
        if (limit == null) {
            val open = category?.trim()?.startsWith("+") == true
            return WeighAssessment(
                if (open) WeighStatus.IN_CATEGORY else WeighStatus.NO_CATEGORY,
                null, null,
            )
        }
        val delta = bodyWeightKg - limit
        val status = when {
            delta > 0.0 -> WeighStatus.OVER
            delta >= -1.0 -> WeighStatus.CLOSE
            else -> WeighStatus.IN_CATEGORY
        }
        return WeighAssessment(status, limit, delta)
    }
}

object InsightsParser {
    fun parseStarts(json: JsonElement?): List<AthleteStart> {
        val rows = rows(json, listOf("starts", "items", "data", "history"))
        return rows.mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            AthleteStart(
                id = obj.text("id") ?: "",
                date = obj.text("date", "competition_date", "starts_on", "held_on") ?: "",
                competition = obj.text("competition", "name", "event_name", "title") ?: "",
                category = obj.text("category", "weight_category"),
                snatchAttempts = obj.attempts("snatch_attempts", "snatch"),
                cleanAndJerkAttempts = obj.attempts(
                    "clean_and_jerk_attempts", "clean_and_jerk", "jerk_attempts",
                ),
                snatchKg = obj.number("snatch_kg", "snatch_result_kg", "best_snatch_kg"),
                cleanAndJerkKg = obj.number(
                    "clean_and_jerk_kg", "jerk_kg", "best_clean_and_jerk_kg",
                ),
                totalKg = obj.number("total_kg", "total", "result_kg"),
                bodyWeightKg = obj.number("body_weight_kg", "bodyweight_kg", "mass_kg"),
                place = obj.number("place", "position", "rank")?.toInt(),
                sinclair = obj.number("sinclair", "sinclair_points"),
                notes = obj.text("notes", "note") ?: "",
            )
        }.sortedByDescending { it.date }
    }

    fun parseStats(json: JsonElement?): AthleteStats {
        val root = unwrap(json) ?: return AthleteStats()
        val series = root.obj("series", "charts", "history") ?: root
        val summary = root.obj("summary", "current", "totals") ?: root
        return AthleteStats(
            sinclair = series.points("sinclair", "sinclair_history"),
            total = series.points("total", "total_history", "dwuboj"),
            snatch = series.points("snatch", "snatch_history"),
            cleanAndJerk = series.points("clean_and_jerk", "cleanAndJerk", "jerk"),
            attendance = series.points("attendance", "attendance_history"),
            volume = series.points("volume", "volume_history", "tonnage"),
            records = parseRecords(root),
            comparisons = parseComparisons(root),
            currentSinclair = summary.number("sinclair", "current_sinclair", "sinclair_points"),
            currentTotal = summary.number("total_kg", "total", "current_total_kg"),
            attendancePercent = summary.number(
                "attendance_percent", "attendance_pct", "attendance",
            ),
            streak = summary.number("streak", "attendance_streak")?.toInt(),
            bodyWeightKg = summary.number("body_weight_kg", "bodyweight_kg")
                ?: root.number("body_weight_kg"),
            weightCategory = summary.text("weight_category", "category")
                ?: root.text("weight_category", "category"),
        )
    }

    private fun parseRecords(root: JsonObject): List<StatRecord> {
        val array = root.array("records", "personal_records", "prs")
        if (array != null) {
            return array.mapNotNull { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject
                    ?: return@mapNotNull null
                StatRecord(
                    lift = obj.text("lift", "name", "exercise") ?: "",
                    kg = obj.number("kg", "weight_kg", "value"),
                    date = obj.text("date", "achieved_on"),
                )
            }.filter { it.lift.isNotBlank() }
        }
        // Forma obiektowa: {records:{snatch:84,clean_and_jerk:98,total:182}}
        val obj = root.obj("records", "current_records") ?: return emptyList()
        return listOf("snatch", "clean_and_jerk", "total", "back_squat", "front_squat", "deadlift")
            .mapNotNull { lift -> obj.number(lift, "${lift}_kg")?.let { StatRecord(lift, it) } }
    }

    private fun parseComparisons(root: JsonObject): List<StatComparison> {
        val array = root.array("comparisons", "comparison", "deltas")
        if (array != null) {
            return array.mapNotNull { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject
                    ?: return@mapNotNull null
                StatComparison(
                    label = obj.text("label", "name", "title") ?: "",
                    value = obj.number("value", "current"),
                    delta = obj.number("delta", "change", "difference"),
                    unit = obj.text("unit") ?: "",
                )
            }.filter { it.label.isNotBlank() }
        }
        val obj = root.obj("comparisons", "comparison") ?: return emptyList()
        return obj.entrySet().mapNotNull { (key, value) ->
            val number = value.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
                ?.takeIf { it.isNumber }?.asDouble ?: return@mapNotNull null
            StatComparison(label = key, delta = number)
        }
    }

    private fun rows(json: JsonElement?, keys: List<String>): List<JsonElement> = when {
        json == null -> emptyList()
        json.isJsonArray -> json.asJsonArray.toList()
        json.isJsonObject -> keys.firstNotNullOfOrNull { key ->
            json.asJsonObject.get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.toList()
        } ?: emptyList()
        else -> emptyList()
    }

    private fun unwrap(json: JsonElement?): JsonObject? {
        if (json == null || !json.isJsonObject) return null
        val obj = json.asJsonObject
        return obj.obj("stats", "data") ?: obj
    }

    private fun JsonObject.obj(vararg keys: String): JsonObject? =
        keys.firstNotNullOfOrNull { key ->
            get(key)?.takeIf { it.isJsonObject }?.asJsonObject
        }

    private fun JsonObject.array(vararg keys: String): JsonArray? =
        keys.firstNotNullOfOrNull { key ->
            get(key)?.takeIf { it.isJsonArray }?.asJsonArray
        }

    private fun JsonObject.text(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            get(key)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
                ?.takeIf { it.isString }?.asString?.takeIf { it.isNotBlank() }
        }

    private fun JsonObject.number(vararg keys: String): Double? =
        keys.firstNotNullOfOrNull { key ->
            val value = get(key)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
                ?: return@firstNotNullOfOrNull null
            when {
                value.isNumber -> value.asDouble
                value.isString -> value.asString.replace(',', '.').toDoubleOrNull()
                else -> null
            }
        }

    /** Próby: [80, 84, null] albo [{weight_kg:80,success:true}, ...]. */
    private fun JsonObject.attempts(vararg keys: String): List<Double?> {
        val array = array(*keys) ?: return emptyList()
        return array.map { element ->
            when {
                element.isJsonNull -> null
                element.isJsonPrimitive && element.asJsonPrimitive.isNumber ->
                    element.asDouble
                element.isJsonObject -> element.asJsonObject
                    .number("weight_kg", "kg", "value")
                else -> null
            }
        }
    }

    /** Punkty serii: [{date,value|kg|...}] albo gołe liczby. */
    private fun JsonObject.points(vararg keys: String): List<StatPoint> {
        val array = array(*keys) ?: return emptyList()
        return array.mapNotNull { element ->
            when {
                element.isJsonPrimitive && element.asJsonPrimitive.isNumber ->
                    StatPoint(value = element.asDouble)
                element.isJsonObject -> {
                    val obj = element.asJsonObject
                    val value = obj.number(
                        "value", "kg", "sinclair", "total_kg", "volume_kg",
                        "percent", "attendance_percent", "weight_kg",
                    ) ?: return@mapNotNull null
                    StatPoint(
                        date = obj.text("date", "month", "week_start", "label") ?: "",
                        value = value,
                    )
                }
                else -> null
            }
        }
    }
}
