package pl.cksslavia.slavsztanga.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pl.cksslavia.slavsztanga.shared.R
import javax.inject.Inject
import javax.inject.Singleton

private const val CHANNEL_ID = "alerts"

class FcmPushRegistrar @Inject constructor() : PushRegistrar {
    override fun start(onToken: (String) -> Unit) {
        tokenCallback = onToken
        fetchToken(onToken, attempt = 0)
    }

    private fun fetchToken(onToken: (String) -> Unit, attempt: Int) {
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener(onToken)
            .addOnFailureListener {
                // Pobranie tokenu potrafi paść przejściowo (brak sieci przy
                // starcie) — bez ponowienia telefon nigdy się nie rejestrował
                // i Dev tools twierdziły, że konto nie ma aplikacji.
                if (attempt < 3) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        { fetchToken(onToken, attempt + 1) },
                        5_000L * (attempt + 1),
                    )
                }
            }
    }

    companion object {
        @Volatile
        var tokenCallback: ((String) -> Unit)? = null
    }
}

class SlavFirebaseService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // Rotacja tokenu FCM: bez tego backend trzymał martwy token,
        // wysyłka kończyła się UNREGISTERED i token znikał z bazy.
        FcmPushRegistrar.tokenCallback?.invoke(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"] ?: return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Powiadomienia", NotificationManager.IMPORTANCE_HIGH),
        )
        val notificationId = (System.currentTimeMillis() and 0x7fffffff).toInt()
        val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NEW_TASK
            NotificationDeepLink.putExtras(this, message.data)
            // Unikalny data URI: bez niego PendingIntenty różnych
            // powiadomień nadpisywały się nawzajem i kliknięcie nie
            // przenosiło do aplikacji / gubiło deep link.
            data = android.net.Uri.parse(
                "slavsztanga://notification/$notificationId/${message.data["kind"].orEmpty()}",
            )
        }
        val pending = launch?.let { intent ->
            PendingIntent.getActivity(
                this,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pending)
            .build()
        manager.notify(notificationId, notification)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PushModule {
    @Binds
    @Singleton
    abstract fun bind(impl: FcmPushRegistrar): PushRegistrar
}
