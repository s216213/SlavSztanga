package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.SportEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Godzina wyjazdu na zawody: trener ustawia najwcześniej tydzień przed
 * zawodami, zapis obowiązkowo wysyła push do zgłoszonych zawodników.
 * Zawodnik widzi ustawiony wyjazd.
 */
@Composable
internal fun DepartureCard(event: SportEvent, manage: Boolean, model: EventsViewModel) {
    if (event.kind != "competition") return
    val eventDay = runCatching {
        Instant.parse(event.startsAt).atZone(WARSAW).toLocalDate()
    }.getOrNull() ?: return
    val opensDay = eventDay.minusDays(7)
    val today = LocalDate.now(WARSAW)
    val open = !today.isBefore(opensDay) && !today.isAfter(eventDay)

    val existing = event.departureAt?.let {
        runCatching { Instant.parse(it).atZone(WARSAW) }.getOrNull()
    }
    var dateText by remember(event.id, event.departureAt) {
        mutableStateOf((existing?.toLocalDate() ?: eventDay).toString())
    }
    var timeText by remember(event.id, event.departureAt) {
        mutableStateOf(
            existing?.format(DateTimeFormatter.ofPattern("HH:mm", PL)) ?: "06:30",
        )
    }
    var place by remember(event.id, event.departureAt) {
        mutableStateOf(event.departurePlace)
    }
    val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val parsedTime = runCatching { LocalTime.parse(timeText.trim()) }.getOrNull()
    val valid = parsedDate != null && parsedTime != null &&
        !parsedDate.isBefore(opensDay) && !parsedDate.isAfter(eventDay)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Wyjazd na zawody", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (event.departureAt != null) {
                Text(
                    eventWhen(event.departureAt) +
                        (if (event.departurePlace.isNotBlank()) {
                            " · zbiórka: ${event.departurePlace}"
                        } else {
                            ""
                        }),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            } else {
                Text(
                    if (open) {
                        "Godzina wyjazdu jeszcze nieustawiona."
                    } else {
                        "Godzinę wyjazdu trener ustawi od " +
                            opensDay.format(DateTimeFormatter.ofPattern("d MMMM yyyy", PL)) +
                            " (tydzień przed zawodami)."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (manage && open) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Data wyjazdu") },
                        placeholder = { Text("RRRR-MM-DD") },
                        isError = parsedDate == null,
                        modifier = Modifier.weight(1.3f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Godzina") },
                        placeholder = { Text("06:30") },
                        isError = parsedTime == null,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                OutlinedTextField(
                    value = place,
                    onValueChange = { place = it },
                    label = { Text("Miejsce zbiórki") },
                    placeholder = { Text("Np. hala CKS Slavia") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Button(
                    enabled = valid && !model.busy,
                    onClick = {
                        val iso = parsedDate!!.atTime(parsedTime!!)
                            .atZone(WARSAW).toInstant().toString()
                        model.setDeparture(event.id, iso, place.trim())
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Zapisz i wyślij push do zawodników") }
                if (event.departureAt != null) {
                    OutlinedButton(
                        enabled = !model.busy,
                        onClick = { model.setDeparture(event.id, "", "") },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Odwołaj wyjazd (push)") }
                }
                Text(
                    "Zapis, zmiana i odwołanie wyjazdu obowiązkowo wysyłają push " +
                        "do zgłoszonych zawodników.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}
