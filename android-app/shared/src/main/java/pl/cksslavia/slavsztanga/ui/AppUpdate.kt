package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cksslavia.slavsztanga.platform.installedVersionCode
import pl.cksslavia.slavsztanga.shared.BuildConfig
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.update.PlayStore
import pl.cksslavia.slavsztanga.update.UpdateInfo
import pl.cksslavia.slavsztanga.update.UpdatePromptPolicy
import pl.cksslavia.slavsztanga.update.UpdatePromptStore
import pl.cksslavia.slavsztanga.update.readClientHealth

private data class UpdateOffer(
    val required: Boolean,
    val remoteVersion: String?,
    val notes: String?,
    val pending: UpdateInfo?,
    val promptKey: String,
)

private enum class UpdatePhase {
    Idle,
    AwaitingSettings,
    Downloading,
    Installing,
    Started,
    Failed,
}

/**
 * Samo sprawdzenie aktualizacji przy starcie (obie aplikacje).
 * Kod poniżej min_client blokuje pracę; nowszy latest_client pokazuje
 * okienko z „Zaktualizuj” i „Później” (drzemka 24 h). Brak sieci = brak okienka.
 * Wariant Play otwiera Google Play zamiast pobierać APK.
 */
@Composable
fun RequiredUpdateGate(trainerApp: Boolean, updater: AppUpdater) {
    val context = LocalContext.current
    val store = remember { UpdatePromptStore(context) }
    var offer by remember { mutableStateOf<UpdateOffer?>(null) }

    LaunchedEffect(trainerApp) {
        val installed = installedVersionCode(context)
        val health = withContext(Dispatchers.IO) { readClientHealth(trainerApp) } ?: return@LaunchedEffect
        val required = health.updateRequired(installed)
        val available = health.updateAvailable(installed)
        val key = UpdatePromptPolicy.promptKey(health.version, health.latestCode ?: 0L)
        val next = when {
            required -> UpdateOffer(
                required = true,
                remoteVersion = health.version,
                notes = null,
                pending = null,
                promptKey = key,
            )
            available && store.shouldShow(key) -> UpdateOffer(
                required = false,
                remoteVersion = health.version,
                notes = null,
                pending = null,
                promptKey = key,
            )
            else -> null
        } ?: return@LaunchedEffect
        if (!next.required) delay(450)
        offer = next
        // Wariant Play nie pyta GitHuba i nie pobiera APK — tylko /health.
        if (BuildConfig.IS_PLAY_BUILD) return@LaunchedEffect
        val info = try {
            updater.checkForUpdate()
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            null
        }
        if (offer?.promptKey == next.promptKey) {
            offer = offer?.copy(
                remoteVersion = health.version ?: info?.version,
                notes = info?.notes,
                pending = info,
            )
        }
    }

    offer?.let { current ->
        UpdateOfferDialog(
            offer = current,
            localVersion = updater.currentVersionName(),
            updater = updater,
            onDismiss = { offer = null },
            onSnooze = {
                store.snooze(current.promptKey)
                offer = null
            },
        )
    }
}

@Composable
private fun UpdateOfferDialog(
    offer: UpdateOffer,
    localVersion: String,
    updater: AppUpdater,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val playBuild = BuildConfig.IS_PLAY_BUILD
    var phase by remember { mutableStateOf(UpdatePhase.Idle) }
    var status by remember { mutableStateOf<String?>(null) }
    val busy = phase == UpdatePhase.Downloading || phase == UpdatePhase.Installing

    DisposableEffect(lifecycleOwner, phase, playBuild) {
        if (playBuild) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && phase == UpdatePhase.AwaitingSettings) {
                phase = UpdatePhase.Idle
                if (updater.canRequestPackageInstalls()) status = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val colors = MaterialTheme.colorScheme
    val remote = offer.remoteVersion?.takeIf { it.isNotBlank() && it != localVersion }

    fun startInstall() {
        if (busy) return
        if (playBuild) {
            try {
                PlayStore.openListing(context)
                status = "Otwieram Google Play…"
            } catch (err: Exception) {
                phase = UpdatePhase.Failed
                status = "Nie udało się otworzyć Google Play. Spróbuj ponownie."
            }
            return
        }
        scope.launch {
            try {
                runUpdate(updater, context, offer.pending) { next, message ->
                    phase = next
                    status = message
                }
            } catch (err: CancellationException) {
                throw err
            } catch (err: Exception) {
                phase = UpdatePhase.Failed
                status = err.message ?: "Aktualizacja nie powiodła się. Spróbuj ponownie."
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (busy) return@Dialog
            if (offer.required && phase != UpdatePhase.Started) return@Dialog
            if (!offer.required && phase != UpdatePhase.Started) onSnooze() else onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !busy && (!offer.required || phase == UpdatePhase.Started),
            dismissOnClickOutside = !busy && (!offer.required || phase == UpdatePhase.Started),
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
                            when {
                                offer.required -> "Ta wersja nie współpracuje już z serwerem"
                                playBuild -> "Nowa wersja jest dostępna w Google Play"
                                else -> "Nowa wersja jest gotowa do instalacji"
                            },
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }

                if (remote != null) {
                    VersionJump(local = localVersion, remote = remote)
                }

                Text(
                    when {
                        playBuild && offer.required ->
                            "Zaktualizuj aplikację w Google Play, aby kontynuować. Treningi, sesja i ustawienia zostają na tym telefonie."
                        playBuild ->
                            "W Google Play jest nowsza wersja tej aplikacji. Aktualizacja zostawia treningi, sesję i ustawienia na tym telefonie."
                        offer.required ->
                            "Zaktualizuj aplikację, aby kontynuować. Treningi, sesja i ustawienia zostają na tym telefonie."
                        else ->
                            "Na serwerze jest nowsza wersja tej aplikacji. Aktualizacja zostawia treningi, sesję i ustawienia na tym telefonie."
                    },
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )

                offer.notes?.let { notes ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "Co nowego",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant,
                            )
                            Text(notes, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }

                status?.let { message ->
                    val statusColor = when (phase) {
                        UpdatePhase.Failed -> colors.error
                        UpdatePhase.Started -> successColor()
                        UpdatePhase.AwaitingSettings -> warningColor()
                        else -> colors.onSurfaceVariant
                    }
                    Text(
                        message,
                        color = statusColor,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (phase == UpdatePhase.Started) onDismiss() else startInstall()
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = Pill,
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            when {
                                playBuild && phase == UpdatePhase.Failed -> "Spróbuj ponownie"
                                playBuild -> "Aktualizuj w Google Play"
                                phase == UpdatePhase.Downloading -> "Pobieram…"
                                phase == UpdatePhase.Installing -> "Otwieram instalator…"
                                phase == UpdatePhase.Started -> "Zamknij"
                                phase == UpdatePhase.AwaitingSettings -> "Otwórz ustawienia"
                                phase == UpdatePhase.Failed -> "Spróbuj ponownie"
                                else -> "Zaktualizuj"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (phase != UpdatePhase.Started) {
                        OutlinedButton(
                            onClick = { if (offer.required) onDismiss() else onSnooze() },
                            enabled = !busy,
                            shape = Pill,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                        ) {
                            Text("Później", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            if (offer.required) {
                                "„Później” ukryje ten komunikat do następnego uruchomienia."
                            } else {
                                "„Później” ukryje przypomnienie na 24 godziny."
                            },
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionJump(local: String, remote: String) {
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

private suspend fun runUpdate(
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
