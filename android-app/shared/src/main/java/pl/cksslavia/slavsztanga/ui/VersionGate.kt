package pl.cksslavia.slavsztanga.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cksslavia.slavsztanga.platform.VersionGate
import pl.cksslavia.slavsztanga.platform.installedVersionCode
import pl.cksslavia.slavsztanga.shared.BuildConfig
import pl.cksslavia.slavsztanga.update.AppUpdater
import java.net.HttpURLConnection
import java.net.URL

/**
 * Komunikat wymaganej aktualizacji: gdy zainstalowany versionCode jest
 * starszy niż minimalny obsługiwany przez backend (GET /health,
 * min_client), aplikacja pokazuje blokujący dialog z przyciskiem
 * istniejącego updatera. Brak sieci = brak blokady (offline działa).
 */
@Composable
fun RequiredUpdateGate(trainerApp: Boolean, updater: AppUpdater) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var required by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val minCode = withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(BuildConfig.API_BASE_URL.trimEnd('/') + "/health")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                VersionGate.minCodeFromHealth(body, trainerApp)
            }.getOrNull()
        }
        if (minCode != null) {
            required = VersionGate.updateRequired(installedVersionCode(context), minCode)
        }
    }

    if (!required) return
    AlertDialog(
        onDismissRequest = { /* wymagana aktualizacja: dialogu nie da się zamknąć */ },
        title = { Text("Wymagana aktualizacja") },
        text = {
            Text(
                message
                    ?: "Ta wersja SlavSztangi jest już za stara i nie współpracuje " +
                    "z serwerem. Zaktualizuj aplikację, aby kontynuować — " +
                    "Twoje dane i sesja zostają na miejscu.",
            )
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        message = try {
                            if (!updater.canRequestPackageInstalls()) {
                                context.startActivity(updater.settingsIntentForUnknownSources())
                                "Zezwól na instalację z tej aplikacji w ustawieniach i wróć tutaj."
                            } else {
                                val info = updater.checkForUpdate()
                                if (info == null) {
                                    "Nie znaleziono nowszej wersji. Spróbuj ponownie za chwilę."
                                } else {
                                    message = "Pobieram ${info.version}…"
                                    val apk = updater.download(info)
                                    message = "Instaluję ${info.version}…"
                                    updater.install(apk)
                                    "Instalacja rozpoczęta. Po niej otwórz aplikację ponownie."
                                }
                            }
                        } catch (err: Exception) {
                            err.message ?: "Aktualizacja nie powiodła się. Spróbuj ponownie."
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(if (busy) "Chwila…" else "Sprawdź aktualizację") }
        },
        dismissButton = {
            TextButton(onClick = { required = false }) { Text("Później") }
        },
    )
}
