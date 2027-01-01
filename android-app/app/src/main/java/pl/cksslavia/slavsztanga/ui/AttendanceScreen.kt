package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.AttendanceMark
import pl.cksslavia.slavsztanga.data.AttendanceMe
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.OfflineStore
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AttendanceScreen(onBack: () -> Unit, model: AttendanceViewModel = hiltViewModel()) {
    val zone = ZoneId.of("Europe/Warsaw")
    val today = remember { LocalDate.now(zone) }
    var monthOffset by remember { mutableIntStateOf(0) }
    val month = remember(monthOffset) { YearMonth.from(today).plusMonths(monthOffset.toLong()) }
    val marksByDate = remember(model.marks) {
        model.marks.mapNotNull { mark -> runCatching { LocalDate.parse(mark.date) to mark }.getOrNull() }.toMap()
    }
    val monthMarks = remember(model.marks, month) {
        model.marks.filter { mark -> runCatching { YearMonth.from(LocalDate.parse(mark.date)) == month }.getOrDefault(false) }
    }
    val presentCount = monthMarks.count { it.present }
    val lateCount = monthMarks.count { it.present && it.late }
    val excusedCount = monthMarks.count { !it.present && it.excused }
    val absentCount = monthMarks.count { !it.present && !it.excused }
    val counted = presentCount + absentCount
    val frequency = if (counted == 0) null else presentCount.toFloat() / counted.toFloat()
    val monthLabel = remember(month) {
        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("pl")))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("pl")) else it.toString() }
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = nestedAboveBottomBarInsets(), topBar = { SubBar("Moja obecność", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (model.loading && model.streak == null) {
                SkeletonBlock(120.dp)
                SkeletonBlock(96.dp)
                SkeletonBlock(280.dp)
                SkeletonBlock(88.dp)
            } else if (model.error != null && model.streak == null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = premiumCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.EventAvailable, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp),
                        )
                        Text("Nie udało się wczytać obecności", fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                        Text(model.error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Button(onClick = { model.load() }, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text("Spróbuj ponownie", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            } else {
                // Hero: seria treningów
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.fillMaxWidth().background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                ),
                            ),
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)) {
                                Icon(
                                    Icons.Filled.Whatshot, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(12.dp).size(32.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AnimatedIntText(model.streak ?: 0, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(
                                        when (model.streak ?: 0) {
                                            1 -> "trening z rzędu"
                                            else -> "treningów z rzędu"
                                        },
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Medium, fontSize = 15.sp,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                                Text(
                                    when {
                                        (model.streak ?: 0) >= 10 -> "Świetna passa — tak trzymaj!"
                                        (model.streak ?: 0) >= 3 -> "Dobra seria. Kolejny trening ją wydłuży."
                                        (model.streak ?: 0) == 0 -> "Zacznij serię na najbliższym treningu."
                                        else -> "Seria rośnie z każdym treningiem."
                                    },
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                // Statystyki miesiąca + pierścień frekwencji
                CollapsibleHeader("attendance-month", "Ten miesiąc", subtitle = monthLabel) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = premiumCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                            val ringProgress by animateFloatAsState(
                                targetValue = frequency ?: 0f,
                                animationSpec = tween(800, easing = FastOutSlowInEasing),
                                label = "frequencyRing",
                            )
                            CircularProgressIndicator(
                                progress = { ringProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.size(96.dp),
                                color = successColor(),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeWidth = 10.dp,
                                strokeCap = StrokeCap.Round,
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    frequency?.let { "${(it * 100).toInt()}%" } ?: "—",
                                    fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                                )
                                Text("frekwencja", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Obecne", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$presentCount", fontWeight = FontWeight.Bold, color = successColor())
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Spóźnienia", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$lateCount", fontWeight = FontWeight.Bold, color = warningColor())
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Usprawiedliwione", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$excusedCount", fontWeight = FontWeight.Bold, color = infoColor())
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Nieobecne", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$absentCount", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            if (monthMarks.isEmpty()) {
                                Text(
                                    "Brak wpisów w tym miesiącu.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                // Kalendarz miesiąca
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = premiumCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { monthOffset -= 1 }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Poprzedni miesiąc")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    Icons.Filled.CalendarMonth, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
                                )
                                Text(monthLabel, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            }
                            IconButton(
                                onClick = { if (monthOffset < 0) monthOffset += 1 },
                                enabled = monthOffset < 0,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Następny miesiąc")
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { day ->
                                Text(
                                    day,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        val firstDay = month.atDay(1)
                        val leadingBlanks = firstDay.dayOfWeek.value - 1
                        val cells: List<LocalDate?> = List(leadingBlanks) { null } +
                            (1..month.lengthOfMonth()).map { month.atDay(it) }
                        cells.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                week.forEach { date ->
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (date != null) {
                                            val mark = marksByDate[date]
                                            val isToday = date == today
                                            Surface(
                                                shape = CircleShape,
                                                color = when {
                                                    mark != null -> attendanceColor(mark).copy(alpha = 0.18f)
                                                    else -> Color.Transparent
                                                },
                                                border = if (isToday) {
                                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                                } else null,
                                                modifier = Modifier.size(38.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            "${date.dayOfMonth}",
                                                            fontSize = 14.sp,
                                                            fontWeight = if (isToday || mark != null) FontWeight.Bold else FontWeight.Normal,
                                                            color = when {
                                                                mark != null -> attendanceColor(mark)
                                                                date.isAfter(today) -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                                else -> MaterialTheme.colorScheme.onSurface
                                                            },
                                                        )
                                                        if (mark != null) {
                                                            Box(
                                                                Modifier.size(5.dp).clip(CircleShape)
                                                                    .background(attendanceColor(mark)),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusBadge("Obecny", successColor())
                            StatusBadge("Spóźnienie", warningColor())
                            StatusBadge("Usprawiedliwiony", infoColor())
                            StatusBadge("Nieobecny", MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                }
                // Ostatnie wpisy / pusty stan
                CollapsibleHeader("attendance-recent", "Ostatnie wpisy", count = model.marks.size) {
                if (model.marks.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Icon(
                                    Icons.Filled.EventAvailable, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp).size(30.dp),
                                )
                            }
                            Text("Brak wpisów obecności", fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
                            Text(
                                "Gdy trener oznaczy Twoją obecność na treningu, wpisy, kalendarz i seria pojawią się tutaj.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center,
                            )
                            Button(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text("Wróć do treningu", fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                } else {
                    val recent = model.marks.sortedByDescending { it.date }.take(10)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            recent.forEachIndexed { index, mark ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(polishDate(mark.date), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text(
                                            runCatching {
                                                LocalDate.parse(mark.date)
                                                    .format(DateTimeFormatter.ofPattern("EEEE", Locale.forLanguageTag("pl")))
                                                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("pl")) else it.toString() }
                                            }.getOrDefault(""),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                        )
                                    }
                                    StatusBadge(attendanceLabel(mark), attendanceColor(mark))
                                }
                            }
                        }
                    }
                }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@HiltViewModel
class AttendanceViewModel @Inject constructor(
    private val api: SlavApi,
    private val offline: OfflineStore,
) : ViewModel() {
    var streak by mutableStateOf<Int?>(null)
    var marks by mutableStateOf<List<AttendanceMark>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)

    init { load() }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val fresh = api.attendance()
                offline.write("attendance", fresh)
                streak = fresh.streak
                marks = fresh.marks.orEmpty()
            } catch (_: Exception) {
                val hit = offline.read("attendance", AttendanceMe::class.java)
                if (hit != null) {
                    streak = hit.value.streak
                    marks = hit.value.marks.orEmpty()
                } else {
                    error = "Brak połączenia i brak zapisanej obecności offline."
                }
            }
            loading = false
        }
    }
}
