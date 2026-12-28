package pl.cksslavia.slavsztanga.trener

import pl.cksslavia.slavsztanga.ui.CollapsibleHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.ui.Pill

@Composable
internal fun GroupsContent(model: TrainerViewModel) {
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GroupLite?>(null) }
    var renameText by remember { mutableStateOf("") }
    var membersTarget by remember { mutableStateOf<GroupLite?>(null) }
    var deleteTarget by remember { mutableStateOf<GroupLite?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.groups.isEmpty()) {
            EmptyState(
                Icons.Filled.Groups,
                "Brak grup",
                "Utwórz pierwszą grupę, np. według kategorii wagowej albo poziomu, i przypisz do niej zawodników.",
            )
        }
        model.groups.forEach { group ->
            val members = model.athletes.filter { it.userId in group.athleteIds.orEmpty() }
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(group.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            when (group.athleteCount) {
                                0 -> "Brak zawodników"
                                1 -> "1 zawodnik"
                                else -> "${group.athleteCount} zawodników"
                            } + if (members.isNotEmpty()) {
                                " · " + members.joinToString { it.displayName }
                            } else {
                                ""
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    IconButton(
                        onClick = {
                            renameTarget = group
                            renameText = group.name
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Zmień nazwę grupy ${group.name}")
                    }
                    IconButton(onClick = { deleteTarget = group }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Usuń grupę ${group.name}",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { membersTarget = group },
                    enabled = !model.busy,
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Przypisz zawodników", fontWeight = FontWeight.Bold) }
            }
        }
        CollapsibleHeader("trainer-new-group", "Nowa grupa") {
        Card {
            OutlinedTextField(
                newName,
                { newName = it },
                label = { Text("Nazwa grupy") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    model.createGroup(newName)
                    newName = ""
                },
                enabled = !model.busy && newName.trim().length >= 2,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = Pill,
            ) { Text("Utwórz grupę", fontWeight = FontWeight.Bold) }
        }
        }
    }
    renameTarget?.let { group ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { renameTarget = null },
            title = { Text("Nazwa grupy") },
            text = {
                OutlinedTextField(
                    renameText,
                    { renameText = it },
                    label = { Text("Nazwa") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.renameGroup(group.id, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.trim().length >= 2,
                ) { Text("Zapisz") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Anuluj") }
            },
        )
    }
    membersTarget?.let { group ->
        var selected by remember(group.id) {
            mutableStateOf(group.athleteIds.orEmpty().toSet())
        }
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { membersTarget = null },
            title = { Text("Skład grupy „${group.name}”") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (model.athletes.isEmpty()) {
                        Text(
                            "Brak zawodników do przypisania.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    model.athletes.forEach { athlete ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (athlete.userId in selected) {
                                        selected - athlete.userId
                                    } else {
                                        selected + athlete.userId
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = athlete.userId in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) {
                                        selected + athlete.userId
                                    } else {
                                        selected - athlete.userId
                                    }
                                },
                            )
                            Column {
                                Text(athlete.displayName, fontWeight = FontWeight.Medium)
                                pl.cksslavia.slavsztanga.util.AthleteGroups.names(athlete.groupNames, athlete.groupName)
                                    .filter { it != group.name }
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { other ->
                                    Text(
                                        "też w: ${other.joinToString(", ")}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "Zawodnik może być w kilku grupach naraz. Odznaczeni zostaną wypisani tylko z tej grupy — inne grupy, konta i dzienniki zostają bez zmian.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    model.setGroupMembers(group.id, selected.toList())
                    membersTarget = null
                }) { Text("Zapisz skład") }
            },
            dismissButton = {
                TextButton(onClick = { membersTarget = null }) { Text("Anuluj") }
            },
        )
    }
    deleteTarget?.let { group ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { deleteTarget = null },
            title = { Text("Usunąć grupę „${group.name}”?") },
            text = {
                Text(
                    "Zawodnicy (${group.athleteCount}) nie zostaną usunięci — stracą tylko przypisanie do tej grupy. Planów i dzienników to nie rusza.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteGroup(group.id)
                    deleteTarget = null
                }) {
                    Text("Usuń grupę", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Anuluj") }
            },
        )
    }
}
