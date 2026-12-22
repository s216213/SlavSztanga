package pl.cksslavia.slavsztanga.update

import pl.cksslavia.slavsztanga.platform.VersionGate
import pl.cksslavia.slavsztanga.shared.BuildConfig
import java.net.HttpURLConnection
import java.net.URL

/** Wersje klienta z GET /health — wspólne dla startu i ręcznego sprawdzenia. */
data class ClientHealth(
    val minCode: Long?,
    val latestCode: Long?,
    val version: String?,
) {
    fun updateRequired(installedCode: Long): Boolean =
        minCode != null && VersionGate.updateRequired(installedCode, minCode)

    fun updateAvailable(installedCode: Long): Boolean =
        latestCode != null && VersionGate.updateAvailable(installedCode, latestCode)

    fun newerThan(installedCode: Long): Boolean =
        updateRequired(installedCode) || updateAvailable(installedCode)
}

fun readClientHealth(trainerApp: Boolean): ClientHealth? = runCatching {
    val url = URL(BuildConfig.API_BASE_URL.trimEnd('/') + "/health")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
    }
    try {
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        ClientHealth(
            minCode = VersionGate.minCodeFromHealth(body, trainerApp),
            latestCode = VersionGate.latestCodeFromHealth(body, trainerApp),
            version = VersionGate.platformVersionFromHealth(body),
        )
    } finally {
        connection.disconnect()
    }
}.getOrNull()
