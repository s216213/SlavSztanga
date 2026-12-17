package pl.cksslavia.slavsztanga.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val tag: String,
    val notes: String? = null,
)

private data class GhRelease(
    @SerializedName("tag_name") val tagName: String?,
    val body: String?,
    val assets: List<GhAsset>?,
)

private data class GhAsset(
    val name: String?,
    @SerializedName("browser_download_url") val browserDownloadUrl: String?,
    val url: String?,
)

/**
 * Sprawdza GitHub Release i zapisuje APK w prywatnym katalogu aplikacji.
 * Samą instalację oddaje systemowi przez [Intent.ACTION_VIEW]. Aplikacja
 * nie instaluje paczki sama, nie ładuje z niej kodu i nie woła powłoki.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gson: Gson,
    private val config: UpdateConfig,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Katalog tylko na pobrany APK: zewnętrzne pliki aplikacji
     * (`Android/data/<pakiet>/files/Download`), a gdy pamięć zewnętrzna
     * jest niedostępna — prywatny `files/updates`.
     */
    private val updatesDir: File
        get() = (context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, LEGACY_UPDATES_DIR)).also { it.mkdirs() }

    fun currentVersionName(): String = config.versionName

    fun pendingApk(): File = File(updatesDir, PENDING_APK)

    /** Usuń pobrany APK po udanej instalacji / restarcie. */
    fun cleanupDownloadedApk() {
        apkStorageDirs().forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val name = file.name
                if (name.endsWith(".apk", ignoreCase = true) || name.endsWith(".partial")) {
                    file.delete()
                }
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun settingsIntentForUnknownSources(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        val repo = config.repo.trim()
        if (repo.isEmpty() || !repo.contains('/')) return@withContext null
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .apply {
                val token = config.token.trim()
                if (token.isNotEmpty()) header("Authorization", "Bearer $token")
            }
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val body = response.body?.string().orEmpty()
            val release = gson.fromJson(body, GhRelease::class.java) ?: return@withContext null
            val tag = release.tagName?.trim().orEmpty()
            val remote = tag.removePrefix("v").trim()
            if (remote.isEmpty() || !isNewer(remote, config.versionName)) return@withContext null
            val wanted = config.apkName
            val asset = release.assets.orEmpty().firstOrNull { it.name == wanted }
                ?: return@withContext null
            val token = config.token.trim()
            val url = if (token.isNotEmpty() && !asset.url.isNullOrBlank()) {
                asset.url
            } else {
                asset.browserDownloadUrl
            } ?: return@withContext null
            UpdateInfo(
                version = remote,
                downloadUrl = url,
                tag = tag,
                notes = releaseNotesExcerpt(release.body),
            )
        }
    }

    suspend fun download(info: UpdateInfo): File = withContext(Dispatchers.IO) {
        cleanupDownloadedApk()
        val target = pendingApk()
        val partial = File(target.parentFile, "$PENDING_APK.partial")
        try {
            val request = Request.Builder()
                .url(info.downloadUrl)
                .header("Accept", "application/octet-stream")
                .apply {
                    val token = config.token.trim()
                    if (token.isNotEmpty()) header("Authorization", "Bearer $token")
                }
                .get()
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Pobieranie APK nie powiodło się (${response.code})")
                val body = response.body ?: error("Pusta odpowiedź APK")
                partial.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            if (partial.length() < 1024) {
                error("Pobrany plik APK jest za mały")
            }
            if (target.exists() && !target.delete()) {
                error("Nie udało się zastąpić poprzedniego APK")
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
            }
            target
        } finally {
            if (partial.exists()) partial.delete()
        }
    }

    /**
     * Otwiera systemowy instalator. Użytkownik sam potwierdza instalację
     * z nieznanego źródła — aplikacja nie zatwierdza jej w tle.
     */
    fun install(apk: File) {
        require(apk.exists()) { "Brak pliku APK" }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Kontekst aplikacji, nie Activity — bez tej flagi system odrzuca startActivity.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun apkStorageDirs(): List<File> {
        val external = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val legacy = File(context.filesDir, LEGACY_UPDATES_DIR)
        return listOfNotNull(external, legacy).distinctBy { it.absolutePath }
    }

    companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
        private const val PENDING_APK = "pending.apk"
        private const val LEGACY_UPDATES_DIR = "updates"

        /** Krótki opis z treści release: bez nagłówków, pogrubień i linków. */
        fun releaseNotesExcerpt(body: String?, maxChars: Int = 280): String? {
            if (maxChars < 1 || body.isNullOrBlank()) return null
            val clean = body
                .replace(Regex("""\[([^\]\n]+)\]\([^)\n]+\)"""), "$1")
                .replace(Regex("""(?m)^#{1,6}\s*"""), "")
                .replace(Regex("""[*_`>]+"""), "")
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .trim()
            if (clean.isEmpty()) return null
            if (clean.length <= maxChars) return clean
            return clean.take(maxChars).trimEnd() + "…"
        }

        fun isNewer(remote: String, local: String): Boolean {
            val a = remote.split('.').mapNotNull { it.toIntOrNull() }
            val b = local.split('.').mapNotNull { it.toIntOrNull() }
            val n = maxOf(a.size, b.size)
            for (i in 0 until n) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
