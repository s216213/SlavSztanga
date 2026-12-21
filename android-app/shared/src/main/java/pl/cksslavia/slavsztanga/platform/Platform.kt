package pl.cksslavia.slavsztanga.platform

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import pl.cksslavia.slavsztanga.shared.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Logika kompatybilności wersji (testowalna bez Androida). */
object VersionGate {
    /** Czy zainstalowany kod jest starszy niż minimalny z /health. */
    fun updateRequired(installedCode: Long, minCode: Long): Boolean =
        minCode > 0 && installedCode in 1 until minCode

    /** Wyciąga minimalny kod właściwej aplikacji z odpowiedzi /health. */
    fun minCodeFromHealth(healthJson: String, trainerApp: Boolean): Long? {
        // Parsowanie ręczne: org.json w testach jednostkowych jest stubem,
        // a odpowiedź /health ma stabilny, prosty kształt.
        val minClient = Regex(""""min_client"\s*:\s*\{([^}]*)\}""")
            .find(healthJson)?.groupValues?.get(1) ?: return null
        val key = if (trainerApp) {
            "trainer_android_version_code"
        } else {
            "athlete_android_version_code"
        }
        return Regex(""""$key"\s*:\s*(\d+)""")
            .find(minClient)?.groupValues?.get(1)?.toLongOrNull()
            ?.takeIf { it > 0 }
    }
}

fun installedVersionCode(context: Context): Long = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }
}.getOrDefault(0)

/**
 * Własny crash reporting: crash zapisuje się do pliku i wysyła przy
 * następnym starcie aplikacji (backend: POST /api/v1/crash-reports,
 * panel Dev tools superadmina). Bez zewnętrznej usługi.
 */
object CrashReporter {
    private const val FILE_NAME = "pending-crash.json"

    fun install(context: Context, appKind: String) {
        val appContext = context.applicationContext
        sendPending(appContext, appKind)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val payload = JSONObject()
                    .put("app", appKind)
                    .put("app_version", BuildConfig.VERSION_NAME)
                    .put("version_code", installedVersionCode(appContext))
                    .put(
                        "platform",
                        "Android ${Build.VERSION.RELEASE} (${Build.MANUFACTURER} ${Build.MODEL})",
                    )
                    .put("message", (error.message ?: error.javaClass.simpleName).take(500))
                    .put("stack", error.stackTraceToString().take(20_000))
                File(appContext.filesDir, FILE_NAME).writeText(payload.toString())
            }.getOrNull()
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    private fun sendPending(context: Context, appKind: String) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return
        thread(name = "crash-report") {
            runCatching {
                val body = file.readText()
                // Raport z innej aplikacji (wspólny katalog nie występuje,
                // ale zabezpieczamy się przed pomyłką rodzaju).
                if (JSONObject(body).optString("app") != appKind) return@thread
                val url = URL(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/v1/crash-reports")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode in 200..299) {
                    file.delete()
                }
                connection.disconnect()
            }.getOrNull()
        }
    }
}
