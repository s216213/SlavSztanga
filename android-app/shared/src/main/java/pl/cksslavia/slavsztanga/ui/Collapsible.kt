package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Stan zwinięcia sekcji zapamiętany lokalnie (SharedPreferences). */
@Composable
fun rememberSectionOpen(id: String, defaultOpen: Boolean = true): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("collapsed-sections", Context.MODE_PRIVATE) }
    var open by remember(id) { mutableStateOf(prefs.getBoolean(id, defaultOpen)) }
    return open to {
        open = !open
        prefs.edit().putBoolean(id, open).apply()
    }
}

/**
 * Pasek tytułu zwijanej sekcji z małą strzałką. Każdy duży element ekranu
 * z nagłówkiem może się zwinąć do samego tytułu; stan pamięta urządzenie.
 */
@Composable
fun CollapsibleHeader(
    id: String,
    title: String,
    count: Int? = null,
    subtitle: String? = null,
    defaultOpen: Boolean = true,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val (open, toggle) = rememberSectionOpen(id, defaultOpen)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CollapsibleHeaderRow(open, toggle, title, count, subtitle, action)
        if (open) content()
    }
}

/** Sam wiersz nagłówka — do list LazyColumn, gdzie treść to osobne itemy. */
@Composable
fun CollapsibleHeaderRow(
    open: Boolean,
    toggle: () -> Unit,
    title: String,
    count: Int? = null,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable { toggle() }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (open) "Zwiń $title" else "Rozwiń $title",
                    modifier = Modifier.rotate(if (open) 90f else 0f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (count != null) {
                            Text(
                                "  $count",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            subtitle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            action?.invoke()
        }
}

/** Alias czytelniejszy przy owijaniu całych sekcji ekranu. */
@Composable
fun CollapsibleSection(
    id: String,
    title: String,
    count: Int? = null,
    subtitle: String? = null,
    defaultOpen: Boolean = true,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) = CollapsibleHeader(id, title, count, subtitle, defaultOpen, action, content)
