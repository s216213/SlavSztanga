package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.platform.installedVersionCode
import pl.cksslavia.slavsztanga.update.readClientHealth
import pl.cksslavia.slavsztanga.data.AttendanceMe
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.MeView
import pl.cksslavia.slavsztanga.data.RecordsView
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.OfflineStore
import pl.cksslavia.slavsztanga.util.WeekLoad
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/**
 * Raport miesięczny i kalkulator talerzy jako osobne ekrany podrzędne
 * Profilu. Wcześniej karty żyły tylko na usuniętym ekranie gotowości,
 * więc zawodnik stracił do nich dostęp; same karty (:shared) bez zmian.
 */
@Composable
fun MonthlyReportScreen(onBack: () -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Raport miesięczny", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MonthlyReportCard(coach = false)
        }
    }
}

@Composable
fun PlateCalculatorScreen(onBack: () -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Kalkulator talerzy", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PlateCalculatorCard()
        }
    }
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    val session: SessionStore,
    private val api: SlavApi,
    private val offline: OfflineStore,
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var me by mutableStateOf<MeView?>(null)

    /** Wylogowanie wyrejestrowuje token FCM tego konta w tej aplikacji. */
    fun logout() {
        val token = session.pushToken()
        viewModelScope.launch {
            if (token != null) {
                runCatching { api.unregisterDevice(DeviceBody(token, app = "athlete")) }
            }
            // Cache odczytu znika przy wylogowaniu; kolejka zapisu zostaje
            // per konto i wyśle się po ponownym zalogowaniu tego konta.
            offline.clearCacheOnLogout()
            session.clear()
        }
    }
    var records by mutableStateOf<RecordsView?>(null)
    var attendance by mutableStateOf<AttendanceMe?>(null)
    var loading by mutableStateOf(true)
    var loadError by mutableStateOf<String?>(null)
    var updateMessage by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)
    var playUpdateOffer by mutableStateOf<PlayManualUpdateOffer?>(null)

    fun dismissPlayUpdate() {
        playUpdateOffer = null
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            loadError = null
            try {
                me = api.me().also { offline.write("me", it) }
            } catch (_: Exception) {
                me = offline.read("me", MeView::class.java)?.value
                if (me == null) loadError = "Brak połączenia i brak danych profilu offline."
            }
            records = runCatching { api.records().also { offline.write("records", it) } }
                .getOrElse { offline.read("records", RecordsView::class.java)?.value }
            attendance = runCatching { api.attendance().also { offline.write("attendance", it) } }
                .getOrElse { offline.read("attendance", AttendanceMe::class.java)?.value }
            loading = false
        }
    }

    fun checkAndInstall() {
        viewModelScope.launch {
            updating = true
            updateMessage = null
            playUpdateOffer = null
            try {
                if (BuildConfig.IS_PLAY_BUILD) {
                    val health = withContext(Dispatchers.IO) { readClientHealth(trainerApp = false) }
                    if (health == null) {
                        updateMessage = "Nie udało się sprawdzić aktualizacji. Sprawdź połączenie i spróbuj ponownie."
                        return@launch
                    }
                    val installed = installedVersionCode(context)
                    if (!health.newerThan(installed)) {
                        updateMessage = "Masz najnowszą wersję."
                        return@launch
                    }
                    playUpdateOffer = PlayManualUpdateOffer(
                        required = health.updateRequired(installed),
                        remoteVersion = health.version,
                    )
                    return@launch
                }
                if (!updater.canRequestPackageInstalls()) {
                    updateMessage = "Zezwól na instalację z tej aplikacji w ustawieniach."
                    context.startActivity(updater.settingsIntentForUnknownSources())
                    return@launch
                }
                val info = updater.checkForUpdate()
                if (info == null) {
                    updateMessage = "Masz najnowszą wersję."
                    return@launch
                }
                updateMessage = "Pobieram ${info.version}…"
                val apk = updater.download(info)
                updateMessage = "Instaluję ${info.version}…"
                updater.install(apk)
            } catch (err: Exception) {
                updateMessage = err.message ?: "Aktualizacja nie powiodła się"
            } finally {
                updating = false
            }
        }
    }
}

@Composable
fun AchievementsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadMedals() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Osiągnięcia", onBack) }) { padding ->
        AchievementsList(
            medals = model.medals,
            loading = model.loading,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
}

internal fun volumeLabel(volumeKg: Double): String =
    if (volumeKg >= 1000.0) String.format(Locale("pl"), "%.1f t", volumeKg / 1000.0)
    else "${volumeKg.toInt()} kg"

internal fun shortDate(date: LocalDate): String =
    String.format(Locale.US, "%02d.%02d", date.dayOfMonth, date.monthValue)

@Composable
internal fun WeeklyBars(weeks: List<WeekLoad>) {
    val reducedMotion = rememberReducedMotion()
    val maxVolume = weeks.maxOfOrNull { it.volumeKg }?.coerceAtLeast(1.0) ?: 1.0
    val description = "Obciążenie tygodniowe: " + weeks.joinToString { week ->
        "${shortDate(week.weekStart)} ${volumeLabel(week.volumeKg)}"
    }
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        weeks.forEachIndexed { index, week ->
            val fraction = (week.volumeKg / maxVolume).toFloat().coerceIn(0.04f, 1f)
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = if (reducedMotion) tween(0) else tween(650, delayMillis = index * 60),
                label = "weekBar",
            )
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    volumeLabel(week.volumeKg),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
                Box(
                    Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height((120f * animatedFraction).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(
                                if (index == weeks.lastIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                },
                            ),
                    )
                }
                Text(
                    shortDate(week.weekStart),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
