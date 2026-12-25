package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.BuildConfig

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailingText: String? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = when {
                danger -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.outline
                    danger -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.padding(9.dp).size(22.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    danger -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (trailingText != null) {
            Text(trailingText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ProfileMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onChangePassword: () -> Unit,
    onHistory: () -> Unit,
    onRanking: () -> Unit,
    onAchievements: () -> Unit,
    onProgress: () -> Unit,
    onMonthlyReport: () -> Unit,
    onPlateCalculator: () -> Unit,
    onEvents: () -> Unit = onRanking,
    onStats: () -> Unit = onProgress,
    onStarts: () -> Unit = onEvents,
    onWeighIn: () -> Unit = onProgress,
    model: ProfileViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { model.load() }
    val me = model.me
    val athlete = me?.athlete
    val displayName = me?.user?.displayName?.takeIf { it.isNotBlank() } ?: athlete?.displayName?.takeIf { it.isNotBlank() } ?: "Zawodnik"
    val initials = displayName.split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "Z" }
    val roleLabel = when (me?.user?.role) {
        "superadmin" -> if (me.user.hasAthleteProfile) "Superadmin i zawodnik" else "Superadmin"
        "coach" -> if (me.user.hasAthleteProfile) "Trener i zawodnik" else "Trener"
        "athlete" -> "Zawodnik"
        else -> "Konto zawodnika"
    }
    val visibilityLabel = when (athlete?.planVisibility) {
        "today_only" -> "Plan widoczny tylko na dziś."
        "full_week" -> "Plan widoczny na cały tydzień."
        else -> "Plan na jutro pojawia się po 18:00."
    }
    val attendance = model.attendance
    val marks = attendance?.marks.orEmpty()
    val attendancePercent = if (marks.isEmpty()) null else {
        (marks.count { it.present } * 100.0 / marks.size).toInt()
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Profil", onBack, showBack = false) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (model.loading && me == null) {
                SkeletonBlock(150.dp)
                SkeletonBlock(92.dp)
                SkeletonBlock(250.dp)
                SkeletonBlock(170.dp)
            } else {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                    Text(
                                        initials,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 24.sp,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(displayName, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                                    me?.user?.login?.takeIf { it.isNotBlank() }?.let { login ->
                                        Text("@$login", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                    }
                                    Text(roleLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                athlete?.weightCategory?.takeIf { it.isNotBlank() }?.let { category ->
                                    InfoChip("Kategoria $category kg", emphasized = true)
                                }
                                model.records?.current?.bodyWeightKg?.let { body ->
                                    InfoChip("Masa ${kgText(body)}")
                                }
                                pl.cksslavia.slavsztanga.util.AthleteGroups.names(athlete?.groupNames, athlete?.groupName).forEach { group ->
                                    InfoChip(group)
                                }
                            }
                            if (model.loadError != null) {
                                Text(
                                    model.loadError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            ProfileMetric("Dwubój", kgText(model.records?.current?.total), Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(46.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)))
                            ProfileMetric("Sinclair", decimalText(model.records?.current?.sinclair), Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(46.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)))
                            ProfileMetric(
                                "Seria",
                                attendance?.streak?.let { "$it" } ?: "—",
                                Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Frekwencja", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            Text(
                                attendancePercent?.let { "$it%" } ?: "Brak danych",
                                fontWeight = FontWeight.Bold,
                                color = if (attendancePercent == null) MaterialTheme.colorScheme.onSurfaceVariant else successColor(),
                            )
                        }
                    }
                }

                CollapsibleHeader("profile-training", "Trening") {
                Column {
                SectionTitle("Trening", "Twoje wyniki, historia i rywalizacja")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        ProfileMenuRow(Icons.Filled.History, "Historia", "Zapisane treningi i komentarze trenera", onHistory)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.TrendingUp, "Postępy", "Obciążenie, rekordy i trend dwuboju", onProgress)
                        // Flagi: statystyki/starty/ważenie ukryte, gdy wyłączone.
                        val flags = LocalFeatureFlags.current
                        if (flags.stats) {
                            HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            ProfileMenuRow(Icons.Filled.BarChart, "Statystyki", "Sinclair, dwubój, obecność i objętość", onStats)
                        }
                        if (flags.startHistory) {
                            HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            ProfileMenuRow(Icons.Filled.EmojiEvents, "Historia startów", "Zawody, próby, wynik i miejsce", onStarts)
                        }
                        if (flags.weighInReminders) {
                            HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            ProfileMenuRow(Icons.Filled.MonitorWeight, "Ważenie", "Wpisz masę i sprawdź kategorię", onWeighIn)
                        }
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.EmojiEvents, "Osiągnięcia", "Medale i postępy do kolejnych celów", onAchievements)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.Leaderboard, "Ranking", "Porównanie dwuboju i Sinclair", onRanking)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.EmojiEvents, "Zawody", "Kalendarz, zgłoszenia, wyniki i odliczanie", onEvents)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.PictureAsPdf, "Raport miesięczny", "Frekwencja, rekordy i Sinclair — podgląd i PDF", onMonthlyReport)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.Calculate, "Kalkulator talerzy", "Talerze na jedną stronę sztangi na pomoście", onPlateCalculator)
                    }
                }
                }
                }

                CollapsibleHeader("profile-account", "Konto") {
                Column {
                SectionTitle("Konto", "Bezpieczeństwo i aplikacja")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        ProfileMenuRow(Icons.Filled.Lock, "Zmień hasło", "Ustaw nowe hasło do konta", onChangePassword)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(
                            icon = Icons.Filled.Update,
                            title = if (model.updating) "Aktualizacja…" else "Sprawdź aktualizację",
                            subtitle = if (BuildConfig.IS_PLAY_BUILD) {
                                "Sprawdź aktualizację w Google Play"
                            } else {
                                "Pobierz najnowszą wersję aplikacji"
                            },
                            onClick = { model.checkAndInstall() },
                            enabled = !model.updating,
                            trailingText = BuildConfig.VERSION_NAME,
                        )
                    }
                }
                }
                }
                model.updateMessage?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            message,
                            modifier = Modifier.padding(14.dp),
                            color = if (message.contains("nie powiodła") || message.contains("Nie udało")) MaterialTheme.colorScheme.error else successColor(),
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                        )
                    }
                }

                SectionTitle("Wygląd", "Motyw aplikacji na tym telefonie")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Motyw", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        ThemeModeSelector()
                        Text("Akcent aplikacji", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        AccentSelector()
                        Text("Styl interfejsu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        StyleSelector()
                        Text(
                            "Systemowy podąża za ustawieniem telefonu. Motyw i akcent zapisują się na tym urządzeniu i działają od razu.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProfileMenuRow(
                        icon = Icons.Filled.Logout,
                        title = "Wyloguj się",
                        subtitle = "Zakończ sesję na tym urządzeniu",
                        onClick = { model.logout() },
                        danger = true,
                    )
                }

                Text(
                    "$visibilityLabel Wersja ${BuildConfig.VERSION_NAME}.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
    model.playUpdateOffer?.let { offer ->
        PlayManualUpdateDialog(
            offer = offer,
            localVersion = BuildConfig.VERSION_NAME,
            onDismiss = { model.dismissPlayUpdate() },
        )
    }
}
