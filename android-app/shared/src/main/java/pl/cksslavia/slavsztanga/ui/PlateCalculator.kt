package pl.cksslavia.slavsztanga.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.util.platesPerSide

/**
 * Etap 2 mobilny (wspólny :shared): plan startu na zawodach z talerzami na
 * pomoście i propozycje progresji do akceptacji trenera. Kolory z motywu —
 * akcent użytkownika i ciemny motyw trenera działają bez zmian.
 */

internal fun stage2KgLabel(value: Double?): String =
    value?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString().replace(".", ",") }
        ?: "—"

private fun plateColor(kg: Double): Color = when {
    kg >= 25 -> Color(0xFFE11D48)
    kg >= 20 -> Color(0xFF2563EB)
    kg >= 15 -> Color(0xFFEAB308)
    kg >= 10 -> Color(0xFF16A34A)
    kg >= 5 -> Color(0xFFF8FAFC)
    kg >= 2.5 -> Color(0xFFDC2626)
    kg >= 2 -> Color(0xFF3B82F6)
    kg >= 1.5 -> Color(0xFFFACC15)
    kg >= 1 -> Color(0xFF22C55E)
    else -> Color(0xFFE2E8F0)
}

@Composable
internal fun Stage2Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = glassCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
internal fun Pill(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Wizualizacja sztangi: gryf, talerze IWF na obie strony i zaciski. */
@Composable
fun PlateBarbell(kg: Double, barKg: Double = 20.0, collarKg: Double = 2.5) {
    val load = platesPerSide(kg, barKg, collarKg)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .semantics {
                    contentDescription =
                        "Sztanga ${stage2KgLabel(kg)} kg, na stronę " +
                            load.platesPerSide.joinToString(" + ") { stage2KgLabel(it) }
                },
        ) {
            // Lewa strona (od zewnątrz do środka), gryf, prawa strona.
            load.platesPerSide.reversed().forEach { plate ->
                Box(
                    Modifier
                        .width(if (plate >= 10) 10.dp else 7.dp)
                        .height((30 + minOf(plate, 25.0) * 1.8).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(plateColor(plate)),
                )
                Spacer(Modifier.width(2.dp))
            }
            if (collarKg > 0) {
                Box(
                    Modifier.width(6.dp).height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF9CA3AF)),
                )
                Spacer(Modifier.width(2.dp))
            }
            Box(
                Modifier.width(64.dp).height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFD1D5DB)),
            )
            Spacer(Modifier.width(2.dp))
            if (collarKg > 0) {
                Box(
                    Modifier.width(6.dp).height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF9CA3AF)),
                )
                Spacer(Modifier.width(2.dp))
            }
            load.platesPerSide.forEach { plate ->
                Box(
                    Modifier
                        .width(if (plate >= 10) 10.dp else 7.dp)
                        .height((30 + minOf(plate, 25.0) * 1.8).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(plateColor(plate)),
                )
                Spacer(Modifier.width(2.dp))
            }
        }
        Text(
            buildString {
                append(
                    if (load.platesPerSide.isEmpty()) {
                        "sam gryf ${stage2KgLabel(barKg)} kg"
                    } else {
                        "na stronę: ${load.platesPerSide.joinToString(" + ") { stage2KgLabel(it) }} kg"
                    },
                )
                if (collarKg > 0) append(" · zaciski ${stage2KgLabel(collarKg)} kg")
                if (!load.exact) {
                    append(" · brakuje ${stage2KgLabel(load.remainderKg)} kg (załadowano ${stage2KgLabel(load.loadedKg)} kg)")
                }
            },
            color = if (load.exact) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                warningColor()
            },
            fontSize = 12.sp,
        )
    }
}

/** Kalkulator talerzy na pomoście. */
@Composable
fun PlateCalculatorCard() {
    var kg by remember { mutableStateOf("100") }
    var bar by remember { mutableStateOf(20.0) }
    var collars by remember { mutableStateOf(true) }
    val value = kg.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it > 0 }
    Stage2Card {
        Text("Kalkulator talerzy na pomoście", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            "Wpisz ciężar próby — pokażemy talerze na jedną stronę w kolejności zakładania.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = kg,
                onValueChange = { kg = it },
                label = { Text("Ciężar (kg)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = bar == 20.0, onClick = { bar = 20.0 }, label = { Text("Gryf 20 kg") })
            FilterChip(selected = bar == 15.0, onClick = { bar = 15.0 }, label = { Text("Gryf 15 kg") })
            FilterChip(
                selected = collars,
                onClick = { collars = !collars },
                label = { Text("Zaciski 2,5 kg") },
            )
        }
        if (value != null) {
            PlateBarbell(value, bar, if (collars) 2.5 else 0.0)
        } else {
            Text("Podaj ciężar większy od zera.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------
// Plan startu na zawodach
// ---------------------------------------------------------------------------
