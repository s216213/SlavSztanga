package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.util.Sessions
import pl.cksslavia.slavsztanga.ui.premiumCardBorder
import pl.cksslavia.slavsztanga.ui.premiumCardElevation
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.ui.CollapsibleHeader
import java.time.LocalDate
import java.time.ZoneId

internal fun androidx.compose.foundation.lazy.LazyListScope.dayTab(
    model: TrainerViewModel,
    openInbox: () -> Unit,
    openPlans: () -> Unit,
) {
    val dash = model.dashboard
    item {
        var newAthlete by remember { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Dzień trenera", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { model.shiftDay(-1) }, shape = Pill, modifier = Modifier.height(48.dp)) { Text("←") }
                Text(polishDate(LocalDate.parse(model.dayDate)), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { model.shiftDay(1) }, shape = Pill, modifier = Modifier.height(48.dp)) { Text("→") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { model.salaMode = !model.salaMode }, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Text(if (model.salaMode) "Szczegóły dnia" else "Tryb Sala", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { model.markAllPresent() }, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Text("Wszyscy obecni", fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(onClick = { model.createdPassword = null; newAthlete = true }, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Nowy zawodnik", fontWeight = FontWeight.Bold)
            }
            if (newAthlete) {
                NewAthleteSheet(model) { newAthlete = false }
            }
            model.assignAthleteId?.let { athleteId ->
                AssignPlanSheet(model, athleteId) { model.assignAthleteId = null }
            }
        }
    }
    if (dash == null) {
        item {
            EmptyState(
                Icons.Filled.CalendarMonth,
                "Brak danych dnia",
                "Nie udało się wczytać podsumowania. Pociągnij w dół, żeby odświeżyć.",
                "Odśwież",
            ) { model.refresh() }
        }
        return
    }
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Skończyło", dash.summary.finished, Modifier.weight(1f))
            StatCard("W trakcie", dash.summary.inProgress, Modifier.weight(1f))
            StatCard("Do zrobienia", dash.summary.total - dash.summary.finished - dash.summary.inProgress, Modifier.weight(1f))
        }
    }
    val unreadRequests = model.requests.filter { it.readAt == null }
    val queueCount = unreadRequests.size + model.pendingSessions.size + model.alerts.size
    if (!model.salaMode && queueCount > 0) {
        item {
            Text("Do zrobienia ($queueCount)", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
    }
    if (!model.salaMode && unreadRequests.isNotEmpty()) {
        item {
            CollapsibleHeader("trainer-day-requests", "Prośby i zgłoszenia", count = unreadRequests.size) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            unreadRequests.take(5).forEach { request ->
            Card(onClick = openInbox) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(request.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            request.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
            }
        }
    }
    if (!model.salaMode && model.pendingSessions.isNotEmpty()) {
        item {
            CollapsibleHeader("trainer-day-pending", "Sesje pozaklubowe do potwierdzenia", count = model.pendingSessions.size) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            model.pendingSessions.forEach { row ->
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${row.displayName ?: "Zawodnik"} · ${row.planName}",
                        fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    )
                    Text(
                        "${row.date} · " + Sessions.badge(
                            row.locationType, row.locationName, row.startsAtTime,
                        ) + " · " + Sessions.sessionTypeLabel(row.sessionType),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { model.confirmSession(row, true) },
                            enabled = !model.busy,
                            shape = Pill, modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Potwierdź", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { model.confirmSession(row, false) },
                            enabled = !model.busy,
                            shape = Pill, modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text(
                                "Odrzuć",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
            }
        }
    }
    val activeStats = model.locationStats.filter {
        it.plannedSessions > 0 || it.volumeKg > 0 || it.attendanceMarked > 0
    }
    if (!model.salaMode && activeStats.isNotEmpty()) {
        item {
            CollapsibleHeader("trainer-day-location", "Frekwencja i objętość wg miejsca", count = activeStats.size, defaultOpen = false) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            activeStats.forEach { stat ->
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stat.locationLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Sesje ${stat.completedSessions}/${stat.plannedSessions} " +
                            "(${stat.completionPercent.toInt()}%) · objętość ${kg(stat.volumeKg)}" +
                            if (stat.attendanceMarked > 0) {
                                " · obecność ${stat.attendancePresent}/${stat.attendanceMarked} " +
                                    "(${stat.attendancePercent.toInt()}%)"
                            } else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
            }
        }
    }
            }
        }
    }
    if (!model.salaMode && model.programRealizations.isNotEmpty()) {
        item {
            CollapsibleHeader("trainer-day-programs", "Realizacja programów", count = model.programRealizations.size, defaultOpen = false) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            model.programRealizations.forEach { realization ->
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(realization.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Wykonane ${realization.done}/${realization.planned} " +
                            "(${realization.completionPercent.toInt()}%) · pominięte " +
                            "${realization.missed} · dodatkowe własne ${realization.extraSessions}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    LinearProgressIndicator(
                        progress = {
                            (realization.completionPercent / 100.0).toFloat().coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(Pill),
                    )
                    val current = realization.weekRows.firstOrNull { it.upcoming > 0 }
                        ?: realization.weekRows.lastOrNull()
                    current?.let { week ->
                        Text(
                            "Tydzień ${week.weekNo}: wykonane ${week.done}, pominięte " +
                                "${week.missed}, nadchodzące ${week.upcoming}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
            }
        }
    }
    if (!model.salaMode && model.alerts.isNotEmpty()) {
        item {
            CollapsibleHeader("trainer-day-alerts", "Alerty", count = model.alerts.size) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            model.alerts.forEach { alert ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = warningColor())
                    Column(Modifier.weight(1f)) {
                        Text(alert.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(alert.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
        }
    }
            }
        }
    }
    item {
        CollapsibleHeader("trainer-day-athletes", "Zawodnicy dziś", count = dash.athletes.size) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (dash.athletes.isEmpty()) {
            EmptyState(
                Icons.Filled.People,
                "Brak zawodników",
                "Dodaj zawodnika przyciskiem powyżej — konto powstanie od razu na telefonie.",
            )
        }
        dash.athletes.forEach { athlete ->
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(athlete.displayName)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        when {
                            !athlete.hasPlan -> "Bez planu na dziś"
                            else -> "${athlete.exerciseCount} ćwiczeń · serie ${athlete.setsDone}/${athlete.setsPlanned} · ${kg(athlete.volumeKg)}"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    if (athlete.hasPlan && athlete.setsPlanned > 0) {
                        LinearProgressIndicator(
                            progress = { (athlete.setsDone.toFloat() / athlete.setsPlanned).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(Pill),
                        )
                    }
                }
                Badge(statusLabel(athlete.status), statusColor(athlete.status))
            }
            AttendanceActions(model, athlete.athleteId)
            if (!athlete.hasPlan) {
                OutlinedButton(onClick = { model.assignAthleteId = athlete.athleteId }, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Przypisz plan", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
        }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun NewAthleteSheet(model: TrainerViewModel, onDismiss: () -> Unit) {
    var login by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var sex by remember { mutableStateOf("male") }
    var birth by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var groupIds by remember { mutableStateOf<List<String>>(emptyList()) }
    pl.cksslavia.slavsztanga.ui.MinimalSheet(title = "Nowy zawodnik", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedTextField(name, { name = it }, label = { Text("Imię i nazwisko") }, modifier = Modifier.fillMaxWidth())
            androidx.compose.material3.OutlinedTextField(login, { login = it }, label = { Text("Login") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { sex = "male" }, shape = Pill) { Text(if (sex == "male") "Mężczyzna ✓" else "Mężczyzna") }
                OutlinedButton(onClick = { sex = "female" }, shape = Pill) { Text(if (sex == "female") "Kobieta ✓" else "Kobieta") }
            }
            androidx.compose.material3.OutlinedTextField(birth, { birth = it }, label = { Text("Data urodzenia RRRR-MM-DD") }, modifier = Modifier.fillMaxWidth())
            androidx.compose.material3.OutlinedTextField(category, { category = it }, label = { Text("Kategoria wagowa") }, modifier = Modifier.fillMaxWidth())
            if (model.groups.isNotEmpty()) {
                Text("Grupy (można kilka, pierwsza jest główna)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    model.groups.forEach { group ->
                        val active = group.id in groupIds
                        OutlinedButton(
                            onClick = {
                                groupIds = pl.cksslavia.slavsztanga.util.AthleteGroups.toggle(groupIds, group.id)
                            },
                            shape = Pill,
                        ) {
                            Text(
                                group.name + if (groupIds.firstOrNull() == group.id) " · główna" else "",
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { model.createAthlete(login, name, sex, birth, category, groupIds) },
                enabled = login.isNotBlank() && name.isNotBlank() && !model.busy && model.createdPassword == null,
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Utwórz konto", fontWeight = FontWeight.Bold) }
            model.createdPassword?.let { password ->
                Text("Hasło tymczasowe (pokazujemy raz): $password", fontWeight = FontWeight.Bold)
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                OutlinedButton(
                    onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(password)) },
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Kopiuj hasło", fontWeight = FontWeight.Bold) }
                Button(onClick = onDismiss, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Gotowe", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AssignPlanSheet(model: TrainerViewModel, athleteId: String, onDismiss: () -> Unit) {
    pl.cksslavia.slavsztanga.ui.MinimalSheet(title = "Przypisz plan", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            model.plans.take(8).forEach { plan ->
                OutlinedButton(
                    onClick = {
                        model.assignPlan(plan.id, listOf(athleteId), model.dayDate)
                        onDismiss()
                    },
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(plan.name, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
internal fun StatCard(label: String, value: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = premiumCardBorder(),
        shadowElevation = premiumCardElevation(),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("$value", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------
// Zawodnicy
// ---------------------------------------------------------------------------
