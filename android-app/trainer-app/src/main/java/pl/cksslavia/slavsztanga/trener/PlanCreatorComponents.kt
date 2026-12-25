package pl.cksslavia.slavsztanga.trener

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.rememberReducedMotion
import pl.cksslavia.slavsztanga.ui.SlavTokens
import pl.cksslavia.slavsztanga.ui.glassCardBorder
import pl.cksslavia.slavsztanga.ui.glassCardElevation
import pl.cksslavia.slavsztanga.ui.isGlassStyle
import pl.cksslavia.slavsztanga.ui.successColor

@Composable
internal fun CreatorHero(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    // Glass: szklista półprzezroczysta karta w kolorze akcentu, nie pełna
    // czerwień marki. Standardowy: gradient czerwieni Slavii.
    val glass = isGlassStyle()
    val accent = MaterialTheme.colorScheme.primary
    val heroBrush = if (glass) Brush.linearGradient(
        listOf(accent.copy(alpha = 0.28f), MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)),
    ) else Brush.linearGradient(listOf(SlavTokens.BrandRed, SlavTokens.BrandRedDeep))
    val heroText = if (glass) MaterialTheme.colorScheme.onSurface else Color.White
    Surface(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent,
        border = glassCardBorder(),
        shadowElevation = glassCardElevation(),
    ) {
        Box(Modifier.background(heroBrush).padding(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(if (glass) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.FitnessCenter, contentDescription = null, tint = if (glass) accent else Color.White)
                    }
                    Text(title, color = heroText, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
                }
                Text(body, color = heroText.copy(alpha = 0.92f), fontSize = 14.sp)
                Button(
                    onClick = onAction,
                    shape = Pill,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = if (glass) accent else Color.White,
                        contentColor = if (glass) MaterialTheme.colorScheme.onPrimary else SlavTokens.BrandRed,
                    ),
                    modifier = Modifier.height(50.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
internal fun PlanCard(
    plan: PlanRow,
    busy: Boolean,
    onEdit: () -> Unit,
    onAssign: () -> Unit,
    onDuplicate: () -> Unit,
    onArchiveToggle: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }
    CreatorCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    plan.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${plan.itemCount} ${exerciseWord(plan.itemCount)}" +
                        if (plan.notes.isNotBlank()) " · ${plan.notes}" else "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CreatorBadge(
                when {
                    plan.archived -> "Archiwum"
                    plan.kind == "template" -> "Szablon"
                    else -> "Plan dnia"
                },
                if (plan.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Akcje planu")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
                    DropdownMenuItem(
                        text = { Text("Edytuj w kreatorze") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menu = false; onEdit() },
                    )
                    if (!plan.archived) {
                        DropdownMenuItem(
                            text = { Text("Przypisz zawodnikom") },
                            leadingIcon = { Icon(Icons.Filled.Send, contentDescription = null) },
                            onClick = { menu = false; onAssign() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Duplikuj") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (plan.archived) "Przywróć z archiwum" else "Archiwizuj") },
                        leadingIcon = {
                            Icon(
                                if (plan.archived) Icons.Filled.Restore else Icons.Filled.Archive,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menu = false
                            if (plan.archived) onArchiveToggle() else confirmArchive = true
                        },
                    )
                }
            }
        }
        if (!plan.archived) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onEdit,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edytuj", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onAssign,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Przypisz", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (confirmArchive) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirmArchive = false },
            title = { Text("Archiwizować plan?") },
            text = { Text("„${plan.name}” zniknie z aktywnej listy. Przypisane treningi zostaną, a plan przywrócisz z archiwum.") },
            confirmButton = {
                TextButton(onClick = { confirmArchive = false; onArchiveToggle() }) { Text("Archiwizuj") }
            },
            dismissButton = {
                TextButton(onClick = { confirmArchive = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
internal fun TemplateCard(
    template: WeekTemplateRow,
    busy: Boolean,
    onEdit: () -> Unit,
    onAssign: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    CreatorCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(template.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    template.days.sortedBy { it.weekday }.joinToString(" · ") { day ->
                        "${PlanEditorLogic.weekDayNames[day.weekday - 1].take(3)}: ${day.planName}"
                    }.ifBlank { "Brak dni" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CreatorBadge("${template.days.size} dni", successColor())
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Akcje szablonu")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
                    DropdownMenuItem(
                        text = { Text("Edytuj szablon") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Przypisz tydzień") },
                        leadingIcon = { Icon(Icons.Filled.Send, contentDescription = null) },
                        onClick = { menu = false; onAssign() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplikuj") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Usuń szablon") },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = { menu = false; confirmDelete = true },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onEdit,
                enabled = !busy,
                shape = Pill,
                modifier = Modifier.weight(1f).height(46.dp),
            ) { Text("Edytuj", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onAssign,
                enabled = !busy,
                shape = Pill,
                modifier = Modifier.weight(1f).height(46.dp),
            ) { Text("Przypisz tydzień", fontWeight = FontWeight.Bold) }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć szablon tygodnia?") },
            text = { Text("„${template.name}” zostanie usunięty. Plany dni i już przypisane treningi zostaną.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") }
            },
        )
    }
}

internal fun exerciseWord(count: Int): String = when {
    count == 1 -> "ćwiczenie"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "ćwiczenia"
    else -> "ćwiczeń"
}

@Composable
internal fun CreatorCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = glassCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = glassCardElevation(standard = 1.dp),
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
internal fun CreatorBadge(text: String, color: Color) {
    Surface(shape = Pill, color = color.copy(alpha = 0.15f)) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
internal fun CreatorEmpty(title: String, body: String, cta: String? = null, onCta: (() -> Unit)? = null) {
    CreatorCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(58.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, textAlign = TextAlign.Center)
            Text(
                body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            if (cta != null && onCta != null) {
                Button(onClick = onCta, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Text(cta, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun CreatorSkeleton() {
    val reducedMotion = rememberReducedMotion()
    val alpha by animateFloatAsState(
        targetValue = 0.45f,
        animationSpec = if (reducedMotion) tween(0) else tween(700),
        label = "creatorSkeleton",
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
        modifier = Modifier.fillMaxWidth().height(104.dp),
    ) {}
}

// ---------------------------------------------------------------------------
// Edytor planu
// ---------------------------------------------------------------------------
