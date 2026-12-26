package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
internal class ExtraSessionsViewModel @Inject constructor(
    private val api: TrainerApi,
) : ViewModel() {
    var rows by mutableStateOf<List<ExtraSessionRow>?>(null)
        private set
    fun load() {
        viewModelScope.launch {
            rows = runCatching { api.extraSessions().sessions }.getOrDefault(emptyList())
        }
    }
}

@Composable
internal fun ExtraSessionsPage(model: ExtraSessionsViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { model.load() }
    val rows = model.rows
    when {
        rows == null -> Text("Ładowanie…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.isEmpty() -> EmptyState(
            Icons.Filled.FitnessCenter,
            "Brak treningów dodatkowych",
            "Własne treningi zawodników pojawią się tutaj, a nie w planach.",
        )
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { row ->
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${row.displayName} · ${row.planName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${row.date}" + (row.startsAtTime?.let { " · $it" } ?: "") +
                                " · ${row.locationLabel}" +
                                (row.locationName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") +
                                " · ${row.sessionTypeLabel}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                        if (row.confirmationStatus == "pending") {
                            Text("Do potwierdzenia", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        }
                        if (row.exercises.isEmpty()) {
                            Text("Bez wpisanych ćwiczeń.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        }
                        row.exercises.forEach { ex ->
                            Text(
                                "${ex.exerciseName}: ${ex.sets} × ${ex.reps}" +
                                    if (ex.loadValue > 0) " · ${ex.loadValue}" + if (ex.loadType == "percent") "% rekordu" else " kg" else "",
                                fontSize = 14.sp,
                            )
                        }
                        if (row.performedSets.isNotEmpty()) {
                            Text("Wykonane serie", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            row.performedSets.forEach { s ->
                                Text(
                                    "${s.exerciseName} — seria ${s.setIndex + 1}: ${s.reps} × ${s.weightKg} kg" +
                                        if (s.skipped) " (pominięta)" else if (!s.success) " (niezaliczona)" else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
