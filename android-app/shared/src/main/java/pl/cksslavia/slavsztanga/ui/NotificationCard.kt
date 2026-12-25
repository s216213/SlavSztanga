package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.data.NotificationRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationCard(
    item: NotificationRow,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit,
    onAssignPlan: () -> Unit,
    onReply: () -> Unit,
) {
    val unread = item.readAt == null
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onDelete()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Usuń", color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.ExtraBold)
                    Icon(Icons.Filled.Delete, contentDescription = "Usuń powiadomienie", tint = MaterialTheme.colorScheme.onError)
                }
            }
        },
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (unread) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            ),
            modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        ) {
            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(kindColor(item.kind).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(kindIcon(item.kind), contentDescription = null, tint = kindColor(item.kind), modifier = Modifier.size(24.dp))
                }
                Column(
                    Modifier.weight(1f).alpha(if (unread) 1f else 0.72f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            kindLabel(item.kind),
                            color = kindColor(item.kind),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                        )
                        Text(
                            relativeTimePl(item.createdAt),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        if (unread) {
                            Box(
                                Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                    Text(
                        item.title,
                        fontWeight = if (unread) FontWeight.ExtraBold else FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.body.isNotBlank()) {
                        Text(
                            item.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        if (item.kind == "plan_request") {
                            Button(onClick = onAssignPlan, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Text("Przypisz plan", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        if (item.kind in requestKinds && item.entityId != null) {
                            OutlinedButton(onClick = onReply, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Text("Odpowiedz", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        if (unread) {
                            OutlinedButton(onClick = onMarkRead, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Przeczytane", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Usuń powiadomienie",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}


/** Akcje zawodnika do trenera: prośba o plan, obecność, pytanie. */
@Composable
fun CoachContactCard(model: InboxViewModel = hiltViewModel()) {
    var note by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = glassCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Kontakt z trenerem", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            model.info?.let { Text(it, color = successColor(), fontWeight = FontWeight.Medium, fontSize = 14.sp) }
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium, fontSize = 14.sp) }
            Button(
                onClick = { model.requestPlan() },
                enabled = !model.busy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = Pill,
            ) { Text("Poproś o plan", fontWeight = FontWeight.Bold) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { model.presence(true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Będę", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { model.presence(false) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Nie będzie mnie", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(onClick = { mode = "question" }, shape = Pill, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                Text("Pytanie", color = MaterialTheme.colorScheme.primary)
            }
            if (mode != null) {
                OutlinedTextField(
                    note,
                    { note = it },
                    label = { Text("Twoje pytanie") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
                )
                Button(
                    onClick = {
                        if (note.isNotBlank()) {
                            model.question(note.trim())
                            note = ""
                            mode = null
                        }
                    },
                    enabled = !model.busy && note.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = Pill,
                ) { Text("Wyślij do trenera", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
