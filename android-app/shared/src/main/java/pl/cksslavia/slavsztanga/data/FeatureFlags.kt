package pl.cksslavia.slavsztanga.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.cksslavia.slavsztanga.widget.WidgetCache
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Flagi funkcji z GET /api/v1/flags (mapa klucz -> wartość).
 * Domyślnie (brak odpowiedzi/cache) funkcje są włączone jak dotąd,
 * Glass nie jest domyślny, a przerwa techniczna jest wyłączona —
 * starszy backend bez endpointu nie zmienia zachowania aplikacji.
 */
data class FeatureFlags(
    val glassDefault: Boolean = false,
    val newLook: Boolean = true,
    val modals: Boolean = true,
    val autoAbsence: Boolean = true,
    val clubRecordNotification: Boolean = true,
    val weeklySummary: Boolean = true,
    val offline: Boolean = true,
    val widget: Boolean = true,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String? = null,
    val weighInReminders: Boolean = true,
    val stats: Boolean = true,
    val startHistory: Boolean = true,
    val restTimerBackground: Boolean = true,
    val design20: Boolean = true,
    val quickActions: Boolean = true,
    val widgetAttendance: Boolean = true,
    val onboarding: Boolean = true,
    val competitionMode: Boolean = true,
    val recordSubmissions: Boolean = true,
    val departureReminders: Boolean = true,
    /** Pozostałe klucze z mapy (np. nowe flagi backendu) bez utraty. */
    val extra: Map<String, String> = emptyMap(),
) {
    fun isEnabled(key: String): Boolean = when (key) {
        "glass_default" -> glassDefault
        "new_look" -> newLook
        "modals" -> modals
        "auto_absence" -> autoAbsence
        "club_record_notification" -> clubRecordNotification
        "weekly_summary" -> weeklySummary
        "offline" -> offline
        "widget" -> widget
        "maintenance_mode" -> maintenanceMode
        "weigh_in_reminders", "weigh_in", "weighin" -> weighInReminders
        "stats", "statistics" -> stats
        "start_history", "starts" -> startHistory
        "rest_timer_background" -> restTimerBackground
        "design_2_0" -> design20
        "quick_actions" -> quickActions
        "widget_attendance" -> widgetAttendance
        "onboarding" -> onboarding
        "competition_mode" -> competitionMode
        "record_submissions" -> recordSubmissions
        "departure_reminders" -> departureReminders
        else -> extra[key]?.let { parseFlagBool(it) } ?: true
    }
}

/** Czyste parsowanie kontraktu flag — tolerancyjne na kształt odpowiedzi. */
object FeatureFlagParser {
    private val known = setOf(
        "glass_default", "new_look", "modals", "auto_absence",
        "club_record_notification", "weekly_summary", "offline", "widget",
        "maintenance_mode", "maintenance_message", "weigh_in_reminders",
        "weigh_in", "weighin", "stats", "statistics", "start_history", "starts",
        "rest_timer_background", "design_2_0", "quick_actions",
        "widget_attendance", "onboarding", "competition_mode",
        "record_submissions", "departure_reminders",
    )

    /**
     * Akceptuje: płaską mapę, wrapper {flags:{...}} / {data:{...}},
     * wartości bool / "true"/"1" / 1 oraz obiekty {enabled:bool,value:...}.
     * Brak klucza = wartość domyślna z [FeatureFlags].
     */
    fun parse(json: JsonElement?, base: FeatureFlags = FeatureFlags()): FeatureFlags {
        val map = unwrap(json) ?: return base
        fun bool(vararg keys: String, fallback: Boolean): Boolean {
            for (key in keys) {
                val value = map.get(key) ?: continue
                flagBool(value)?.let { return it }
            }
            return fallback
        }
        val message = map.get("maintenance_message")?.let { flagText(it) }
            ?.takeIf { it.isNotBlank() } ?: base.maintenanceMessage
        val extra = base.extra.toMutableMap()
        for ((key, value) in map.entrySet()) {
            if (key !in known) extra[key] = flagText(value) ?: value.toString()
        }
        return FeatureFlags(
            glassDefault = bool("glass_default", fallback = base.glassDefault),
            newLook = bool("new_look", fallback = base.newLook),
            modals = bool("modals", fallback = base.modals),
            autoAbsence = bool("auto_absence", fallback = base.autoAbsence),
            clubRecordNotification = bool(
                "club_record_notification", fallback = base.clubRecordNotification,
            ),
            weeklySummary = bool("weekly_summary", fallback = base.weeklySummary),
            offline = bool("offline", fallback = base.offline),
            widget = bool("widget", fallback = base.widget),
            maintenanceMode = bool("maintenance_mode", fallback = base.maintenanceMode),
            maintenanceMessage = message,
            weighInReminders = bool(
                "weigh_in_reminders", "weigh_in", "weighin",
                fallback = base.weighInReminders,
            ),
            stats = bool("stats", "statistics", fallback = base.stats),
            startHistory = bool("start_history", "starts", fallback = base.startHistory),
            restTimerBackground = bool("rest_timer_background", fallback = base.restTimerBackground),
            design20 = bool("design_2_0", fallback = base.design20),
            quickActions = bool("quick_actions", fallback = base.quickActions),
            widgetAttendance = bool("widget_attendance", fallback = base.widgetAttendance),
            onboarding = bool("onboarding", fallback = base.onboarding),
            competitionMode = bool("competition_mode", fallback = base.competitionMode),
            recordSubmissions = bool("record_submissions", fallback = base.recordSubmissions),
            departureReminders = bool("departure_reminders", fallback = base.departureReminders),
            extra = extra,
        )
    }

    private fun unwrap(json: JsonElement?): JsonObject? {
        if (json == null || !json.isJsonObject) return null
        val obj = json.asJsonObject
        for (key in listOf("flags", "data", "features")) {
            val inner = obj.get(key)
            if (inner != null && inner.isJsonObject) return inner.asJsonObject
        }
        return obj
    }

    private fun flagBool(value: JsonElement): Boolean? = when {
        value.isJsonPrimitive && value.asJsonPrimitive.isBoolean -> value.asBoolean
        value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> value.asDouble != 0.0
        value.isJsonPrimitive && value.asJsonPrimitive.isString ->
            parseFlagBool(value.asString)
        value.isJsonObject -> {
            val obj = value.asJsonObject
            listOf("enabled", "value", "on").firstNotNullOfOrNull { key ->
                obj.get(key)?.let { flagBool(it) }
            }
        }
        else -> null
    }

    private fun flagText(value: JsonElement): String? = when {
        value.isJsonPrimitive && value.asJsonPrimitive.isString -> value.asString
        value.isJsonObject -> listOf("message", "value", "text")
            .firstNotNullOfOrNull { key -> value.asJsonObject.get(key)?.let { flagText(it) } }
        else -> null
    }
}

internal fun parseFlagBool(raw: String): Boolean? = when (raw.trim().lowercase()) {
    "true", "1", "yes", "on", "tak" -> true
    "false", "0", "no", "off", "nie" -> false
    else -> null
}

/**
 * Bieżące flagi obu aplikacji: cache offline w preferencjach (przetrwa
 * restart i brak sieci), odświeżane przy starcie i przy odświeżaniu
 * ekranów głównych. Błąd pobrania zostawia cache — nigdy nie blokuje UI.
 */
@Singleton
class FlagStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gson: Gson,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(loadCached())
    val flags = state.asStateFlow()

    val current: FeatureFlags get() = state.value

    private fun loadCached(): FeatureFlags {
        val raw = prefs.getString(KEY_JSON, null) ?: return FeatureFlags()
        val json = runCatching { gson.fromJson(raw, JsonElement::class.java) }.getOrNull()
        return FeatureFlagParser.parse(json)
    }

    /** Pobiera flagi; przy błędzie (offline/stary backend) zostaje cache. */
    suspend fun refresh(api: SlavApi): FeatureFlags {
        val json = runCatching { api.flags() }.getOrNull() ?: return current
        val parsed = FeatureFlagParser.parse(json)
        prefs.edit().putString(KEY_JSON, gson.toJson(json)).apply()
        state.value = parsed
        WidgetCache.applyWidgetFlag(context, parsed.widget, parsed.widgetAttendance)
        return parsed
    }

    companion object {
        private const val PREFS = "slav_flags"
        private const val KEY_JSON = "flags_json"

        /** Odczyt bez DI (widget, SyncWorker, start aplikacji). */
        fun cached(context: Context): FeatureFlags {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_JSON, null) ?: return FeatureFlags()
            val json = runCatching {
                Gson().fromJson(raw, JsonElement::class.java)
            }.getOrNull()
            return FeatureFlagParser.parse(json)
        }
    }
}
