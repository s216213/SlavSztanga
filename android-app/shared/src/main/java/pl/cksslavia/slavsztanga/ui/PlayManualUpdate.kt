package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.update.PlayStore
import pl.cksslavia.slavsztanga.update.UpdateInfo

@Composable
internal fun VersionJump(local: String, remote: String) {
    if (remote.isBlank()) return
    val showFrom = local.isNotBlank() && local != remote
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showFrom) {
            VersionChip(local, emphasized = false)
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        VersionChip(remote, emphasized = true)
    }
}

@Composable
private fun VersionChip(text: String, emphasized: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = Pill,
        color = if (emphasized) colors.primaryContainer else colors.surfaceVariant,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = if (emphasized) colors.onPrimaryContainer else colors.onSurfaceVariant,
        )
    }
}

/** Ręczne „Sprawdź aktualizację” w wariancie Play — okno z kartą sklepu. */
data class PlayManualUpdateOffer(
    val required: Boolean,
    val remoteVersion: String?,
)

@Composable
fun PlayManualUpdateDialog(
    offer: PlayManualUpdateOffer,
    localVersion: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var status by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val remote = offer.remoteVersion?.takeIf { it.isNotBlank() && it != localVersion }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(SlavTokens.CardRadiusLarge),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.65f)),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(SlavTokens.SectionSpacing),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (offer.required) colors.errorContainer else colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = if (offer.required) colors.error else colors.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (offer.required) "Wymagana aktualizacja" else "Dostępna aktualizacja",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                        )
                        Text(
                            "Nowa wersja jest dostępna w Google Play",
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }

                if (remote != null) {
                    VersionJump(local = localVersion, remote = remote)
                }

                Text(
                    if (offer.required) {
                        "Zaktualizuj aplikację w Google Play, aby kontynuować. Treningi, sesja i ustawienia zostają na tym telefonie."
                    } else {
                        "W Google Play jest nowsza wersja tej aplikacji. Aktualizacja zostawia treningi, sesję i ustawienia na tym telefonie."
                    },
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )

                status?.let { message ->
                    Text(
                        message,
                        color = if (failed) colors.error else colors.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            try {
                                PlayStore.openListing(context)
                                failed = false
                                status = "Otwieram Google Play…"
                            } catch (_: Exception) {
                                failed = true
                                status = "Nie udało się otworzyć Google Play. Spróbuj ponownie."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = Pill,
                    ) {
                        Text("Otwórz Google Play", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Text("Zamknij", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

internal suspend fun runUpdate(
    updater: AppUpdater,
    context: Context,
    pending: UpdateInfo?,
    onPhase: (UpdatePhase, String?) -> Unit,
) {
    if (!updater.canRequestPackageInstalls()) {
        onPhase(
            UpdatePhase.AwaitingSettings,
            "Zezwól na instalację z tej aplikacji w ustawieniach i wróć tutaj.",
        )
        context.startActivity(updater.settingsIntentForUnknownSources())
        return
    }
    val info = pending ?: updater.checkForUpdate()
    if (info == null) {
        onPhase(
            UpdatePhase.Failed,
            "Nie znaleziono pliku aktualizacji. Spróbuj ponownie za chwilę.",
        )
        return
    }
    onPhase(UpdatePhase.Downloading, "Pobieram wersję ${info.version}…")
    val apk = updater.download(info)
    onPhase(UpdatePhase.Installing, "Otwieram instalator systemu dla wersji ${info.version}…")
    updater.install(apk)
    onPhase(
        UpdatePhase.Started,
        "Potwierdź instalację w oknie systemu. Potem otwórz aplikację ponownie.",
    )
}
