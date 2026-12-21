package pl.cksslavia.slavsztanga.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.AthleteLite
import pl.cksslavia.slavsztanga.data.MonthlyReport
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.util.deltaLabel
import pl.cksslavia.slavsztanga.util.monthLabel
import pl.cksslavia.slavsztanga.util.monthOptions
import pl.cksslavia.slavsztanga.util.percentLabel
import java.io.File
import java.time.YearMonth
import javax.inject.Inject

/**
 * Raport miesięczny zawodnika (pozycja 8), wspólny dla aplikacji
 * zawodnika (własny) i trenera (wybór zawodnika). Podgląd i PDF liczy
 * backend; plik zapisujemy w pamięci aplikacji i otwieramy/udostępniamy
 * przez FileProvider.
 */

@HiltViewModel
class MonthlyReportViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var athletes by mutableStateOf<List<AthleteLite>>(emptyList())
    var athleteId by mutableStateOf<String?>(null)
    var month by mutableStateOf(YearMonth.now())
    var report by mutableStateOf<MonthlyReport?>(null)
    var loading by mutableStateOf(true)
    var downloading by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var savedFile by mutableStateOf<File?>(null)

    fun start(coach: Boolean) {
        viewModelScope.launch {
            loading = true
            try {
                if (coach) {
                    athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                    if (athleteId == null) athleteId = athletes.firstOrNull()?.userId
                } else if (athleteId == null) {
                    athleteId = api.me().user.id
                }
                loadSummary()
            } catch (e: Exception) {
                message = ApiErrors.message(e)
                loading = false
            }
        }
    }

    fun selectAthlete(id: String) {
        athleteId = id
        savedFile = null
        viewModelScope.launch { loadSummary() }
    }

    fun selectMonth(value: YearMonth) {
        month = value
        savedFile = null
        viewModelScope.launch { loadSummary() }
    }

    private suspend fun loadSummary() {
        val id = athleteId ?: run {
            loading = false
            return
        }
        loading = true
        try {
            report = api.monthlyReportSummary(id, month.toString())
            message = null
        } catch (e: Exception) {
            report = null
            message = ApiErrors.message(e)
        } finally {
            loading = false
        }
    }

    fun download(context: Context) {
        val id = athleteId ?: return
        if (downloading) return
        viewModelScope.launch {
            downloading = true
            try {
                val body = api.monthlyReportPdf(id, month.toString())
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.filesDir, "reports").apply { mkdirs() }
                    val name = "raport-${report?.athleteName?.lowercase()?.replace(" ", "-") ?: "zawodnik"}-$month.pdf"
                    File(dir, name).also { target ->
                        body.byteStream().use { input ->
                            target.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }
                savedFile = file
                message = "Raport PDF zapisany w aplikacji."
                openPdf(context, file)
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                downloading = false
            }
        }
    }
}

private fun pdfUri(context: Context, file: File) =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

private fun openPdf(context: Context, file: File) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(pdfUri(context, file), "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.getOrNull()
}

private fun sharePdf(context: Context, file: File) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, pdfUri(context, file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Udostępnij raport PDF"))
    }.getOrNull()
}

@Composable
private fun ReportCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

private fun kgLabel(value: Double?): String =
    value?.let {
        (if (it % 1.0 == 0.0) it.toInt().toString() else it.toString().replace(".", ",")) + " kg"
    } ?: "—"

@Composable
private fun ReportKpi(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(
                Modifier
                    .width(18.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
fun MonthlyReportCard(
    coach: Boolean,
    model: MonthlyReportViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    LaunchedEffect(coach) { model.start(coach) }
    ReportCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text("Raport miesięczny", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(
                    "Frekwencja, rekordy, Sinclair i wykresy — PDF z serwera.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        if (coach && model.athletes.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                model.athletes.forEach { athlete ->
                    FilterChip(
                        selected = model.athleteId == athlete.userId,
                        onClick = { model.selectAthlete(athlete.userId) },
                        label = { Text(athlete.displayName) },
                    )
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            monthOptions(12).forEach { option ->
                FilterChip(
                    selected = model.month == option,
                    onClick = { model.selectMonth(option) },
                    label = { Text(monthLabel(option)) },
                )
            }
        }

        model.message?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (model.loading && model.report == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Liczenie raportu…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }

        val report = model.report
        if (report != null) {
            Text(
                "${report.athleteName} · ${report.monthLabel}" +
                    (report.groupName?.let { " · $it" } ?: "") +
                    (report.weightCategory?.let { " · kategoria $it kg" } ?: ""),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportKpi(
                    "Frekwencja",
                    percentLabel(report.attendanceRate),
                    "${report.present + report.late} obecności · ${report.plannedSessions} planów",
                    Modifier.weight(1f),
                )
                ReportKpi(
                    "Dwubój",
                    kgLabel(report.totalKg),
                    deltaLabel(report.totalDeltaKg, " kg"),
                    Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportKpi(
                    "Sinclair",
                    report.sinclair?.let { "%.2f".format(it).replace(".", ",") } ?: "—",
                    deltaLabel(report.sinclairDelta, " pkt"),
                    Modifier.weight(1f),
                )
                ReportKpi(
                    "Objętość",
                    "${report.volumeKg.toInt()} kg",
                    "${report.loggedSessions} sesji · ${report.sets} serii",
                    Modifier.weight(1f),
                )
            }
            Text(
                "Obecności ${report.present + report.late} (spóźnienia ${report.late}) · " +
                    "usprawiedliwione ${report.excused} · nieobecności ${report.absent} · " +
                    "zaliczone serie ${percentLabel(report.successRate)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            LinearProgressIndicator(
                progress = { (report.attendanceRate ?: 0.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics {
                        contentDescription = "Frekwencja ${percentLabel(report.attendanceRate)}"
                    },
            )
            Text(
                "Rwanie ${kgLabel(report.snatchKg)} · podrzut ${kgLabel(report.cleanAndJerkKg)} · " +
                    "masa ciała ${kgLabel(report.bodyWeightKg)}",
                fontSize = 13.sp,
            )
            if (report.recordsInMonth.isEmpty()) {
                Text(
                    "Brak nowych rekordów w tym miesiącu.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            } else {
                report.recordsInMonth.forEach { record ->
                    Text(
                        "● ${record.liftLabel}: ${kgLabel(record.weightKg)} (${record.achievedOn})",
                        fontSize = 13.sp,
                        color = successColor(),
                    )
                }
            }

            Text("Objętość tygodniowa", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            val maxVolume = (report.weeks.maxOfOrNull { it.volumeKg } ?: 1.0).coerceAtLeast(1.0)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .semantics {
                        contentDescription = "Objętość tygodniowa: " +
                            report.weeks.joinToString { "${it.label}: ${it.volumeKg.toInt()} kg" }
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                report.weeks.forEach { week ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            week.volumeKg.toInt().toString(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.7f)
                                .height((64 * (week.volumeKg / maxVolume)).dp.coerceAtLeast(3.dp))
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
                        )
                        Text(week.label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
            if (report.sinclairPoints.size > 1) {
                Text("Dwubój i Sinclair", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                GradientLineChart(
                    values = report.sinclairPoints.map { it.totalKg },
                    chartDescription = "Dwubój: ostatni ${kgLabel(report.totalKg)}, " +
                        "Sinclair ${report.sinclair?.let { "%.1f".format(it) } ?: "—"} pkt",
                    heightDp = 130,
                )
            }
            Text(
                "Gotowość: ${report.readinessCheckins} check-inów" +
                    (report.readinessAvgScore?.let { " · średnio ${it.toInt()}/100" } ?: "") +
                    (report.readinessAvgSleepHours?.let {
                        " · sen ${it.toString().replace(".", ",")} h"
                    } ?: "") +
                    " · alerty: ${report.readinessAlerts}",
                color = if (report.readinessAlerts > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 13.sp,
            )
            report.topExercises.take(4).forEach { exercise ->
                Row(Modifier.fillMaxWidth()) {
                    Text(exercise.name, Modifier.weight(1f), fontSize = 13.sp)
                    Text(
                        "${exercise.sets} serii · maks. ${kgLabel(exercise.bestKg)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                enabled = report != null && !model.downloading,
                onClick = { model.download(context) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                Text(if (model.downloading) " Generuję PDF…" else " Pobierz PDF", fontWeight = FontWeight.Bold)
            }
            model.savedFile?.let { file ->
                OutlinedButton(
                    onClick = { sharePdf(context, file) },
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Udostępnij raport PDF")
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
