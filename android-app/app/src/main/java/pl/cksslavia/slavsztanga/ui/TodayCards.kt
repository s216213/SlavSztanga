package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.ScheduleSession
import pl.cksslavia.slavsztanga.data.ExerciseLite
import pl.cksslavia.slavsztanga.data.MyProgram
import pl.cksslavia.slavsztanga.data.OwnSessionItem
import pl.cksslavia.slavsztanga.util.Sessions
import pl.cksslavia.slavsztanga.util.parseKg
import java.time.LocalDate
import java.time.ZoneId

/** Plan tygodnia z cache: najbliższe sesje, czytelne także offline. */
@Composable
internal fun WeekPlanCard(sessions: List<ScheduleSession>) {
    val zone = ZoneId.of("Europe/Warsaw")
    val today = LocalDate.now(zone)
    val upcoming = sessions.filter {
        runCatching { LocalDate.parse(it.date) }.getOrNull()
            ?.let { date -> !date.isBefore(today) && date.isBefore(today.plusDays(7)) } == true
    }
    if (upcoming.isEmpty()) return
    SectionTitle("Treningi jednodniowe · tydzień")
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            upcoming.forEachIndexed { index, session ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            polishDate(session.date),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(session.planName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            session.items.take(3).joinToString(" · ") { it.exerciseName } +
                                if (session.items.size > 3) " +${session.items.size - 3}" else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    SessionBadge(session)
                }
            }
        }
    }
}

/** Karta bieżącego programu: blok, tydzień, cel, odliczanie do sprawdzianu. */
@Composable
internal fun MyProgramCard(program: MyProgram) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "PLAN DŁUGOTERMINOWY",
                        fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(program.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        "Tydzień ${program.currentWeek} z ${program.weeks}" +
                            (program.block?.let {
                                " · blok: ${it.name} (tyg. ${it.startWeek}–${it.endWeek})"
                            } ?: "") +
                            if (program.weekGoal.isNotBlank()) " · cel: ${program.weekGoal}" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    program.block?.goal?.takeIf { it.isNotBlank() }?.let { goal ->
                        Text(
                            "Cel bloku: $goal",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                    }
                }
                program.daysToTest?.let { days ->
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "$days",
                                fontWeight = FontWeight.ExtraBold, fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "dni do sprawdzianu",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = {
                    (program.currentWeek.toFloat() / program.weeks.coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}

/** Zawodnik: „Dodaj własny trening" — miejsce, godzina i ćwiczenia ze słownika. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OwnTrainingCard(model: TodayViewModel) {
    var open by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()) }
    var title by remember { mutableStateOf("") }
    var locationType by remember { mutableStateOf("public_gym") }
    var locationName by remember { mutableStateOf("") }
    var sessionType by remember { mutableStateOf("own") }
    var startsAtTime by remember { mutableStateOf("") }
    var pickedExercise by remember { mutableStateOf<ExerciseLite?>(null) }
    var setsText by remember { mutableStateOf("3") }
    var repsText by remember { mutableStateOf("5") }
    var loadText by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Pair<String, OwnSessionItem>>>(emptyList()) }
    var locationMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var exerciseMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Własny trening", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "Siłownia publiczna, dom albo inne miejsce. Sesję pozaklubową potwierdza trener.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
                OutlinedButton(
                    onClick = {
                        open = true
                        model.loadExercises()
                    },
                    shape = Pill,
                    modifier = Modifier.height(48.dp),
                ) { Text("Dodaj własny trening", fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (open) {
        ModalBottomSheet(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
            onDismissRequest = { open = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Własny trening", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                Text(
                    "Siłownia publiczna, dom albo inne miejsce. Sesję pozaklubową potwierdza trener.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                OutlinedTextField(
                    value = date, onValueChange = { date = it },
                    label = { Text("Data (RRRR-MM-DD)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Tytuł (opcjonalnie)") },
                    placeholder = { Text("np. Dodatkowa siłownia — przysiady") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { locationMenu = true }, shape = Pill, modifier = Modifier.fillMaxWidth()) {
                            Text(Sessions.locationLabel(locationType), fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = locationMenu, onDismissRequest = { locationMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
                            Sessions.locationTypes.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(Sessions.locationLabel(type)) },
                                    onClick = {
                                        locationType = type
                                        if (sessionType == "club" && type != "club") sessionType = "own"
                                        locationMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { typeMenu = true }, shape = Pill, modifier = Modifier.fillMaxWidth()) {
                            Text(Sessions.sessionTypeLabel(sessionType), fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
                            Sessions.sessionTypes.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(Sessions.sessionTypeLabel(type)) },
                                    onClick = { sessionType = type; typeMenu = false },
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = locationName, onValueChange = { locationName = it },
                        label = { Text(if (locationType == "other") "Nazwa miejsca (wymagana)" else "Nazwa miejsca") },
                        placeholder = { Text("np. FitPark") },
                        singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = startsAtTime, onValueChange = { startsAtTime = it },
                        label = { Text("Godzina") },
                        placeholder = { Text("19:30") },
                        singleLine = true, modifier = Modifier.width(120.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                items.forEachIndexed { index, (name, item) ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "$name · ${item.sets} × ${item.reps}" +
                                if (item.loadValue > 0) " · ${kgText(item.loadValue)}" else "",
                            fontSize = 14.sp, modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { items = items.filterIndexed { i, _ -> i != index } },
                            shape = Pill,
                        ) { Text("Usuń") }
                    }
                }
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { exerciseMenu = true }, shape = Pill, modifier = Modifier.fillMaxWidth()) {
                        Text(pickedExercise?.name ?: "Wybierz ćwiczenie ze słownika", fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = exerciseMenu, onDismissRequest = { exerciseMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
                        model.exercises.forEach { exercise ->
                            DropdownMenuItem(
                                text = { Text(exercise.name) },
                                onClick = { pickedExercise = exercise; exerciseMenu = false },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = setsText, onValueChange = { setsText = it },
                        label = { Text("Serie") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = repsText, onValueChange = { repsText = it },
                        label = { Text("Powt.") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = loadText, onValueChange = { loadText = it },
                        label = { Text("kg") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val exercise = pickedExercise ?: return@OutlinedButton
                            items = items + (exercise.name to OwnSessionItem(
                                exerciseId = exercise.id,
                                sets = setsText.toIntOrNull()?.coerceIn(1, 50) ?: 1,
                                reps = repsText.toIntOrNull()?.coerceIn(1, 100) ?: 1,
                                loadValue = parseKg(loadText) ?: 0.0,
                            ))
                        },
                        enabled = pickedExercise != null,
                        shape = Pill, modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text("Dodaj ćwiczenie", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            model.addOwnTraining(
                                date, title, locationType, locationName,
                                sessionType, startsAtTime, items.map { it.second },
                            )
                            open = false
                        },
                        enabled = !model.ownBusy,
                        shape = Pill, modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text(if (model.ownBusy) "Dodawanie…" else "Zapisz trening", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
