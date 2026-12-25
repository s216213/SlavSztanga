package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.ui.AchievementsList
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.infoColor
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.ui.warningColor
import java.util.Locale

/** Suma Sinclair drużyny: suma pkt, sklasyfikowani X/Y i wkłady zawodników. */
@Composable
internal fun TeamSinclairSection(model: TrainerViewModel) {
    val team = model.teamSinclair
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Suma Sinclair drużyny", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(
                    if (team != null) {
                        "Sklasyfikowani ${team.classifiedCount}/${team.athletesCount} zawodników"
                    } else {
                        "Brak danych — suma pojawi się po połączeniu z serwerem."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (team != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "%.1f".format(Locale("pl"), team.totalSinclair),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                    )
                    Text("pkt Sinclair", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
        if (team != null) {
            val contributions = team.rows.filter { it.sinclair != null }
                .sortedByDescending { it.sinclair }
            if (contributions.isEmpty()) {
                Text(
                    "Nikt nie jest jeszcze sklasyfikowany — wkłady pojawią się, " +
                        "gdy zawodnicy będą mieli rekordy dwuboju i masę ciała.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            } else {
                contributions.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(row.displayName, size = 36)
                        Column(Modifier.weight(1f)) {
                            Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                "Dwubój ${kg(row.total)} · masa ${kg(row.bodyWeightKg)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        Text(
                            "+%.1f pkt".format(Locale("pl"), row.sinclair),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

/** Osiągnięcia wybranego zawodnika — ta sama premium lista co u zawodnika. */
@Composable
internal fun AchievementsPage(model: TrainerViewModel) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = model.athletes.firstOrNull { it.userId == selectedId }
        ?: model.athletes.firstOrNull()
    LaunchedEffect(selected?.userId) {
        selected?.let { model.loadAthleteMedals(it.userId) }
    }
    var manage by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !manage,
                onClick = { manage = false },
                label = { Text("Medale zawodnika", fontWeight = FontWeight.Bold) },
                shape = Pill,
                modifier = Modifier.height(44.dp),
            )
            FilterChip(
                selected = manage,
                onClick = { manage = true },
                label = { Text("Zarządzaj odznakami", fontWeight = FontWeight.Bold) },
                shape = Pill,
                modifier = Modifier.height(44.dp),
            )
        }
        if (manage) {
            AchievementsAdminSection()
        } else if (model.athletes.isEmpty()) {
            EmptyState(
                Icons.Filled.EmojiEvents,
                "Brak zawodników",
                "Osiągnięcia pojawią się, gdy będziesz mieć zawodników z kontami.",
            )
        } else {
            Text(
                "Wybierz zawodnika, żeby zobaczyć jego medale i najbliższe cele.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                model.athletes.forEach { athlete ->
                    FilterChip(
                        selected = athlete.userId == selected?.userId,
                        onClick = { selectedId = athlete.userId },
                        label = {
                            Text(
                                athlete.displayName +
                                    if (athlete.hidden) " · ukryte" else "",
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            // Lista ma własny scroll — ograniczona wysokość, bo strona
            // siedzi w LazyColumn zakładki Więcej.
            AchievementsList(
                medals = model.athleteMedals,
                loading = model.athleteMedalsLoading,
                modifier = Modifier.fillMaxWidth().height(520.dp),
            )
        }
    }
}

@Composable
internal fun AnnouncementPage(model: TrainerViewModel) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var confirmAnnouncement by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
Card {
    Text(
        "Odbiorcy: ${model.athletes.size} zawodników (push + skrzynka w aplikacji).",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
    OutlinedTextField(title, { title = it }, label = { Text("Tytuł") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true)
    OutlinedTextField(body, { body = it }, label = { Text("Treść") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), minLines = 3)
    Button(
        onClick = { confirmAnnouncement = true },
        enabled = !model.busy && title.isNotBlank() && body.isNotBlank() && model.athletes.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = Pill,
    ) { Text("Wyślij ogłoszenie", fontWeight = FontWeight.Bold) }
    if (model.athletes.isEmpty()) {
        Text("Brak zawodników — ogłoszenie nie ma odbiorców.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}
    }
    if (confirmAnnouncement) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirmAnnouncement = false },
            title = { Text("Wysłać ogłoszenie?") },
            text = { Text("„${title.trim()}” trafi do ${model.athletes.size} zawodników (push + skrzynka).") },
            confirmButton = {
                TextButton(onClick = {
                    model.announcement(title.trim(), body.trim())
                    title = ""
                    body = ""
                    confirmAnnouncement = false
                }) { Text("Wyślij") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAnnouncement = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
internal fun AttendancePage(model: TrainerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { model.shiftDay(-1) }, shape = Pill, modifier = Modifier.height(42.dp)) { Text("←") }
            Text(model.dayDate, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { model.shiftDay(1) }, shape = Pill, modifier = Modifier.height(42.dp)) { Text("→") }
        }
        OutlinedButton(onClick = { model.markAllPresent() }, shape = Pill, modifier = Modifier.fillMaxWidth().height(42.dp)) {
            Text("Wszyscy obecni", fontWeight = FontWeight.Bold)
        }
        if (model.attendance.isEmpty()) {
            EmptyState(
                Icons.Filled.EventAvailable,
                "Brak listy obecności",
                "Zawodnicy pojawią się tutaj, gdy będą mieli konta i plany.",
            )
        }
        model.attendance.forEach { row ->
            val autoAbsence = row.auto && row.present == false && row.excused != true
            Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(row.displayName, size = 40)
                    Column(Modifier.weight(1f)) {
                        Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            when {
                                row.present == true -> "Obecny"
                                row.excused == true -> "Usprawiedliwiony"
                                row.present == false -> "Nieobecny"
                                else -> "Brak oznaczenia"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Badge(
                            when {
                                row.present == true -> "Obecny"
                                row.excused == true -> "Uspraw."
                                row.present == false -> "Nieobecny"
                                else -> "Do oznaczenia"
                            },
                            when {
                                row.present == true -> successColor()
                                row.excused == true -> infoColor()
                                row.present == false -> MaterialTheme.colorScheme.error
                                else -> warningColor()
                            },
                        )
                        if (autoAbsence) {
                            Badge("auto", warningColor())
                        }
                    }
                }
                if (autoAbsence) {
                    Text(
                        "Nieobecność oznaczona automatycznie po treningu z harmonogramu. " +
                            "Jeśli zawodnik był obecny albo ma usprawiedliwienie, " +
                            "zmień oznaczenie przyciskami poniżej.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                AttendanceActions(model, row.athleteId)
            }
        }
    }
}
