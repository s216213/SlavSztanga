package pl.cksslavia.slavsztanga.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import pl.cksslavia.slavsztanga.shared.R
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Czysta logika widgetu (testowalna): odliczanie i podsumowanie planu. */
object WidgetText {
    fun countdown(eventDateIso: String?, today: LocalDate): String? {
        val date = eventDateIso?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days < 0 -> null
            days == 0L -> "Zawody dzisiaj!"
            days == 1L -> "Zawody jutro"
            days in 2..4 -> "Zawody za $days dni"
            else -> "Zawody za $days dni"
        }
    }

    fun planSummary(planName: String?, exercises: List<String>): String {
        if (planName.isNullOrBlank() && exercises.isEmpty()) return "Brak zajęć na dziś"
        val head = planName?.takeIf { it.isNotBlank() } ?: "Trening"
        if (exercises.isEmpty()) return head
        val shown = exercises.take(3).joinToString(" · ")
        val more = if (exercises.size > 3) " +${exercises.size - 3}" else ""
        return "$head\n$shown$more"
    }

    /** Linia obecności widgetu: status dziś + seria treningów. */
    fun attendanceSummary(presentToday: Boolean?, streak: Int): String {
        val today = when (presentToday) {
            true -> "Obecność dziś: obecny"
            false -> "Obecność dziś: nieobecny"
            null -> "Obecność dziś: brak oznaczenia"
        }
        return if (streak > 0) "$today · seria $streak" else today
    }
}

/**
 * Cache widgetu: aplikacja zapisuje plan na dziś i najbliższe zawody po
 * wczytaniu danych; widget tylko renderuje (bez sieci i bez sesji).
 */
object WidgetCache {
    private const val PREFS = "slav_widget"

    /** Flaga widget: wyłączony widget pokazuje pusty komunikat. */
    fun applyWidgetFlag(
        context: Context,
        enabled: Boolean,
        attendanceEnabled: Boolean = true,
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("widget_enabled", enabled)
            .putBoolean("widget_attendance_enabled", attendanceEnabled)
            .apply()
        refresh(context)
    }

    fun attendanceEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("widget_attendance_enabled", true)

    fun saveAttendance(context: Context, presentToday: Boolean?, streak: Int) {
        if (!widgetEnabled(context) || !attendanceEnabled(context)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(
                "attendance",
                WidgetText.attendanceSummary(presentToday, streak),
            )
            .putString("attendance_date", LocalDate.now().toString())
            .apply()
        refresh(context)
    }

    fun widgetEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("widget_enabled", true)

    fun savePlan(context: Context, planName: String?, exercises: List<String>) {
        if (!widgetEnabled(context)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("plan", WidgetText.planSummary(planName, exercises))
            .putString("plan_date", LocalDate.now().toString())
            .apply()
        refresh(context)
    }

    fun saveEvent(context: Context, eventName: String?, eventDateIso: String?) {
        if (!widgetEnabled(context)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("event_name", eventName.orEmpty())
            .putString("event_date", eventDateIso.orEmpty())
            .apply()
        refresh(context)
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, PlanWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            PlanWidgetProvider().onUpdate(context, manager, ids)
        }
    }

    internal fun readAttendance(context: Context): String {
        if (!attendanceEnabled(context)) return ""
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val date = prefs.getString("attendance_date", "") ?: ""
        return if (date == LocalDate.now().toString()) {
            prefs.getString("attendance", "") ?: ""
        } else {
            ""
        }
    }

    internal fun read(context: Context): Triple<String, String, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val planDate = prefs.getString("plan_date", "") ?: ""
        val plan = if (planDate == LocalDate.now().toString()) {
            prefs.getString("plan", "") ?: ""
        } else {
            "Otwórz SlavSztangę, aby odświeżyć plan"
        }
        return Triple(
            plan.ifBlank { "Brak zajęć na dziś" },
            prefs.getString("event_name", "") ?: "",
            prefs.getString("event_date", "") ?: "",
        )
    }
}

/** Widget ekranu głównego: plan na dziś + odliczanie do zawodów. */
class PlanWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (!WidgetCache.widgetEnabled(context)) {
            for (id in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_plan)
                views.setTextViewText(R.id.widget_plan_text, "Widget wyłączony")
                views.setTextViewText(R.id.widget_event_text, "")
                views.setTextViewText(R.id.widget_attendance_text, "")
                appWidgetManager.updateAppWidget(id, views)
            }
            return
        }
        val (plan, eventName, eventDate) = WidgetCache.read(context)
        val countdown = WidgetText.countdown(eventDate, LocalDate.now())
        val eventLine = when {
            countdown != null && eventName.isNotBlank() -> "$countdown · $eventName"
            countdown != null -> countdown
            else -> "Brak zaplanowanych zawodów"
        }
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_plan)
            views.setTextViewText(R.id.widget_plan_text, plan)
            views.setTextViewText(R.id.widget_event_text, eventLine)
            views.setTextViewText(
                R.id.widget_attendance_text,
                WidgetCache.readAttendance(context),
            )
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (launch != null) {
                val pending = PendingIntent.getActivity(
                    context,
                    id,
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_root, pending)
            }
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}
