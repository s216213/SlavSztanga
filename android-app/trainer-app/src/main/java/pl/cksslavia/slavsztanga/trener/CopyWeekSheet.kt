package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.successColor
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CopyWeekSheet(model: PlanCreatorViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val today = LocalDate.now(ZoneId.of("Europe/Warsaw"))
    var from by remember { mutableStateOf(today.minusDays((today.dayOfWeek.value - 1).toLong())) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Kopiuj tydzień przypisań", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                "Przypisania z wybranego tygodnia zostaną skopiowane o 7 dni do przodu dla zaznaczonych zawodników. Istniejące przypisania nie będą dublowane.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedButton(
                onClick = { showPicker = true },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Tydzień od ${polishCreatorDate(from)}", fontWeight = FontWeight.Bold)
            }
            LazyColumn(
                Modifier.fillMaxWidth().height(300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(model.athletes, key = { it.userId }) { athlete ->
                    val checked = athlete.userId in selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable {
                                selected = if (checked) selected - athlete.userId else selected + athlete.userId
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selected = if (checked) selected - athlete.userId else selected + athlete.userId
                            },
                            modifier = Modifier.size(48.dp),
                        )
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (checked) CreatorBadge("Wybrany", successColor())
                    }
                }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            val copied = model.copyWeek(from, selected.toList())
                            model.toast(
                                if (copied > 0) {
                                    "Skopiowano $copied przypisań na następny tydzień."
                                } else {
                                    "Brak przypisań do skopiowania w tym tygodniu."
                                },
                            )
                            onDismiss()
                        } catch (e: Exception) {
                            error = ApiErrors.message(e)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && selected.isNotEmpty(),
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("Kopiuj na następny tydzień", fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (showPicker) {
        CreatorDatePicker(
            initial = from,
            onDismiss = { showPicker = false },
            onPick = { picked ->
                from = picked.minusDays((picked.dayOfWeek.value - 1).toLong())
                showPicker = false
            },
        )
    }
}
