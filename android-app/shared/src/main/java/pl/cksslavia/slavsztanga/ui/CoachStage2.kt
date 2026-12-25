package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.GenerateProgressionBody
import pl.cksslavia.slavsztanga.data.ProgressionProposal
import pl.cksslavia.slavsztanga.data.SlavApi
import javax.inject.Inject

@HiltViewModel
class CoachStage2ViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var proposals by mutableStateOf<List<ProgressionProposal>>(emptyList())
    var loading by mutableStateOf(true)
    var busyId by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                // Generowanie propozycji z dziennika niczego samo nie zmienia
                // w planie — decyduje trener jednym tapnięciem.
                runCatching { api.generateProgression(GenerateProgressionBody()) }.getOrNull()
                proposals = api.progressionProposals("pending").proposals
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                loading = false
            }
        }
    }

    fun decide(proposal: ProgressionProposal, accept: Boolean) {
        if (busyId != null) return
        viewModelScope.launch {
            busyId = proposal.id
            try {
                val result = if (accept) {
                    api.acceptProposal(proposal.id)
                } else {
                    api.rejectProposal(proposal.id)
                }
                message = when {
                    !accept -> "Odrzucono propozycję. Plan bez zmian."
                    result.appliedAssignments > 0 ->
                        "Zaakceptowano. Zastosowano w ${result.appliedAssignments} przypisaniach na najbliższe 7 dni."
                    else -> "Zaakceptowano ciężar — wejdzie do kolejnych planów."
                }
                proposals = api.progressionProposals("pending").proposals
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                busyId = null
            }
        }
    }
}

/** Sekcja trenera: propozycje progresji. */
@Composable
fun CoachStage2Section(model: CoachStage2ViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { model.load() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Progresja", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        model.message?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Stage2Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Propozycje progresji", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (model.proposals.isNotEmpty()) {
                    Pill("${model.proposals.size} do decyzji", infoColor())
                }
            }
            Text(
                "Z zaliczonych i nieudanych serii dziennika z ostatnich 14 dni. Nic nie zmienia " +
                    "się samo — akceptacja stosuje ciężar w przypisaniach na najbliższe 7 dni.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            when {
                model.loading && model.proposals.isEmpty() ->
                    Text("Liczenie propozycji z dziennika…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                model.proposals.isEmpty() ->
                    Text(
                        "Brak propozycji do decyzji. Pojawią się po co najmniej 3 seriach roboczych ćwiczenia.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                else -> model.proposals.forEach { proposal ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(proposal.athleteName, fontWeight = FontWeight.Bold)
                                    Text(
                                        proposal.exerciseName,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                    )
                                }
                                Pill(
                                    when (proposal.direction) {
                                        "up" -> "Progresja"
                                        "deload" -> "Deload"
                                        else -> "Utrzymanie"
                                    },
                                    when (proposal.direction) {
                                        "up" -> successColor()
                                        "deload" -> MaterialTheme.colorScheme.error
                                        else -> warningColor()
                                    },
                                )
                            }
                            Text(
                                "${stage2KgLabel(proposal.currentKg)} → ${stage2KgLabel(proposal.proposedKg)} kg" +
                                    if (proposal.deltaKg != 0.0) {
                                        " (${if (proposal.deltaKg > 0) "+" else ""}${stage2KgLabel(proposal.deltaKg)} kg)"
                                    } else {
                                        ""
                                    },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(proposal.rationale, fontSize = 13.sp)
                            Text(
                                "Serie: ${proposal.successSets} zaliczonych, ${proposal.failedSets} nieudanych " +
                                    "(${(proposal.successRate * 100).toInt()}%)",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = model.busyId == null,
                                    onClick = { model.decide(proposal, true) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Akceptuj", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    enabled = model.busyId == null,
                                    onClick = { model.decide(proposal, false) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Odrzuć")
                                }
                            }
                        }
                    }
                }
            }
        }

        MonthlyReportCard(coach = true)
        PlateCalculatorCard()
    }
}
