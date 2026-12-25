package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.foundation.clickable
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

/** Pasek tytułu zwijanej sekcji z małą strzałką. */
@Composable
fun CollapsibleHeader(id: String, title: String, count: Int? = null, content: @Composable () -> Unit) {
    val (open, toggle) = rememberSectionOpen(id)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { toggle() }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = if (open) "Zwiń $title" else "Rozwiń $title",
            modifier = Modifier.rotate(if (open) 90f else 0f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        if (count != null) {
            Text(
                "  $count",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
            )
        }
    }
    if (open) content()
}
