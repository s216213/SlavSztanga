package pl.cksslavia.slavsztanga.ui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Timer przerwy przeżywa zgaszenie ekranu bez nowych uprawnień Play:
 * zapisujemy moment końca i pokazujemy zwykłe powiadomienie.
 */
object RestTimerStore {
    private const val PREFS = "rest-timer"
    private const val KEY_END = "end_at"
    private const val KEY_ITEM = "item_id"
    const val CHANNEL = "rest"
    private const val NOTE_ID = 1901

    fun start(context: Context, itemId: String, seconds: Int) {
        val end = System.currentTimeMillis() + seconds * 1000L
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_END, end)
            .putString(KEY_ITEM, itemId)
            .apply()
        notify(context, seconds)
    }

    fun remainingSeconds(context: Context, itemId: String): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_ITEM, "") != itemId) return 0
        val left = ((prefs.getLong(KEY_END, 0L) - System.currentTimeMillis()) / 1000L).toInt()
        return left.coerceAtLeast(0)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        NotificationManagerCompat.from(context).cancel(NOTE_ID)
    }

    fun notify(context: Context, secondsLeft: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Przerwa", NotificationManager.IMPORTANCE_LOW),
        )
        val text = if (secondsLeft <= 0) "Przerwa skończona" else "Zostało ${secondsLeft}s"
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Przerwa między seriami")
            .setContentText(text)
            .setOngoing(secondsLeft > 0)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTE_ID, note) }
    }
}
