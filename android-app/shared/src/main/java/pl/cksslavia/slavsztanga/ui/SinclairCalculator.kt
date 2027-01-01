package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.util.Sinclair
import pl.cksslavia.slavsztanga.util.SinclairSex
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import java.util.Locale

/**
 * Kalkulator Sinclair (wspólny dla aplikacji zawodnika i trenera).
 * W rankingu zajmuje tylko jedną kartę; formularz otwiera się w arkuszu,
 * zgodnie z minimalizmem — wynik i scenariusze liczą się na żywo, lokalnie,
 * tym samym wzorem co backend (cykl 2025–2028).
 */
@Composable
fun SinclairCalculatorCard() {
    var open by rememberSaveable { mutableStateOf(false) }
    var sexName by rememberSaveable { mutableStateOf(SinclairSex.Male.name) }
    var bodyInput by rememberSaveable { mutableStateOf("") }
    var snatchInput by rememberSaveable { mutableStateOf("") }
    var cleanInput by rememberSaveable { mutableStateOf("") }
    var totalInput by rememberSaveable { mutableStateOf("") }

    PremiumAccentCard(onClick = { open = true }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Calculate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Kalkulator Sinclair", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Punkty z płci, masy ciała i dwuboju — także scenariusze „co jeśli”",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = "Otwórz kalkulator Sinclair",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (!open) return
    MinimalSheet(title = "Kalkulator Sinclair", onDismiss = { open = false }) {
        val sex = SinclairSex.valueOf(sexName)
        val body = parseKg(bodyInput)
        val snatch = parseKg(snatchInput)
        val clean = parseKg(cleanInput)
        val derivedTotal = if (snatch != null && clean != null) snatch + clean else null
        val total = Sinclair.effectiveTotal(snatch, clean, parseKg(totalInput))
        val points = if (total != null && body != null) Sinclair.points(total, body, sex) else null

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = sex == SinclairSex.Male,
                onClick = { sexName = SinclairSex.Male.name },
                label = { Text("Mężczyzna") },
            )
            FilterChip(
                selected = sex == SinclairSex.Female,
                onClick = { sexName = SinclairSex.Female.name },
                label = { Text("Kobieta") },
            )
        }
        SinclairField(
            value = bodyInput,
            onValueChange = { bodyInput = sanitizeDecimalInput(it) },
            label = "Masa ciała (kg)",
            placeholder = "np. 64,5",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SinclairField(
                value = snatchInput,
                onValueChange = { snatchInput = sanitizeDecimalInput(it) },
                label = "Rwanie (kg)",
                placeholder = "opcjonalnie",
                modifier = Modifier.weight(1f),
            )
            SinclairField(
                value = cleanInput,
                onValueChange = { cleanInput = sanitizeDecimalInput(it) },
                label = "Podrzut (kg)",
                placeholder = "opcjonalnie",
                modifier = Modifier.weight(1f),
            )
        }
        SinclairField(
            value = derivedTotal?.let { formatKgInput(it) } ?: totalInput,
            onValueChange = { totalInput = sanitizeDecimalInput(it) },
            label = "Dwubój (kg)",
            placeholder = "albo wpisz rwanie i podrzut",
            enabled = derivedTotal == null,
            supportingText = derivedTotal?.let { "Suma rwania i podrzutu: ${insightKg(it)}" },
        )

        if (points == null || total == null || body == null) {
            Text(
                "Uzupełnij masę ciała i dwubój (albo rwanie i podrzut), a wynik pojawi się od razu.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        String.format(Locale.forLanguageTag("pl"), "%.2f", points),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 36.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "pkt Sinclair · dwubój ${insightKg(total)} · masa ${insightKg(body)}",
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                    )
                    Text(
                        "Współczynnik ${String.format(Locale.forLanguageTag("pl"), "%.4f", Sinclair.coefficient(body, sex))} · cykl 2025–2028",
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                    )
                }
            }
            Text("Scenariusze „co jeśli”", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Sinclair.scenarios(total, body, sex).forEach { scenario ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(scenario.label, modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Text(
                        String.format(Locale.forLanguageTag("pl"), "%.1f pkt", scenario.points),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    Text(
                        String.format(Locale.forLanguageTag("pl"), "%+.1f", scenario.deltaPoints),
                        color = if (scenario.deltaPoints >= 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            }
        }
        HorizontalDivider()
        TextButton(onClick = { open = false }, modifier = Modifier.fillMaxWidth()) {
            Text("Zamknij", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SinclairField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value,
        onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        supportingText = supportingText?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    )
}
