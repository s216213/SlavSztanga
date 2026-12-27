package pl.cksslavia.slavsztanga.trener

import pl.cksslavia.slavsztanga.ui.CollapsibleHeader
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.util.Clubs
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.AccentSelector
import pl.cksslavia.slavsztanga.ui.ThemeModeSelector
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.ui.PlayManualUpdateDialog

@Composable
internal fun AppearancePage() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
CollapsibleHeader("trainer-appearance-theme", "Motyw") {
    Card { ThemeModeSelector() }
}
CollapsibleHeader("trainer-appearance-accent", "Akcent aplikacji") {
    Card { AccentSelector() }
}
Card {
    Text(
        "Aplikacja trenera domyślnie startuje w ciemnym motywie. Systemowy podąża za ustawieniem telefonu, a wybór zapisuje się na tym urządzeniu.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
}
    }
}

@Composable
internal fun ProfilePage(model: TrainerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
Card {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(model.me?.user?.displayName ?: "Trener")
        Column(Modifier.weight(1f)) {
            Text(model.me?.user?.displayName ?: "Trener", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                listOfNotNull(
                    model.me?.user?.login,
                    when (model.me?.user?.role) {
                        "superadmin" -> "Superadmin"
                        "coach" -> "Trener"
                        else -> model.me?.user?.role
                    },
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
    Text("Wersja ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    Button(
        onClick = { model.checkAndInstall() },
        enabled = !model.updating,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = Pill,
    ) { Text(if (model.updating) "Aktualizacja…" else "Sprawdź aktualizację", fontWeight = FontWeight.Bold) }
    model.updateMessage?.let { message ->
        Text(
            message,
            color = if (message.contains("nie powiodła") || message.contains("Nie udało")) MaterialTheme.colorScheme.error else successColor(),
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
        )
    }
    OutlinedButton(onClick = { model.logout() }, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Icon(Icons.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(8.dp))
        Text("Wyloguj się", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
    }
}

    }
    model.playUpdateOffer?.let { offer ->
        PlayManualUpdateDialog(
            offer = offer,
            localVersion = BuildConfig.VERSION_NAME,
            onDismiss = { model.dismissPlayUpdate() },
        )
    }
}

// ---------------------------------------------------------------------------
// ---------------------------------------------------------------------------
// Panel klubu: trenerzy, grupy i zawodnicy klubu, role klubowe.
// Zakres egzekwuje backend: trener widzi tylko swoich zawodników i grupy,
// admin klubu cały klub i może tworzyć konta trenerskie oraz zapraszać.
// ---------------------------------------------------------------------------

@Composable
internal fun ClubPage(model: TrainerViewModel) {
    val detail = model.clubDetail
    var coachName by remember { mutableStateOf("") }
    var coachLogin by remember { mutableStateOf("") }
    var coachIsAdmin by remember { mutableStateOf(false) }
    var inviteLogin by remember { mutableStateOf("") }
    var removeCoach by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.clubs.size > 1) {
            CollapsibleHeader("club-context", "Kontekst klubu", count = model.clubs.size) {
            Card {
                model.clubs.forEach { club ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().clickable { model.selectClub(club.id) }
                            .padding(vertical = 6.dp),
                    ) {
                        Icon(
                            if (club.id == detail?.club?.id) Icons.Filled.Check
                            else Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(club.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                Clubs.roleLabel(club.myRole),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
            }
        }

        if (detail == null) {
            EmptyState(
                Icons.Filled.Groups,
                "Brak klubu",
                "Twoje konto nie należy jeszcze do żadnego klubu. Admin klubu albo superadmin może dopisać Cię do klubu.",
            )
            return@Column
        }

        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(detail.club.name, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    val place = listOf(detail.club.city, detail.club.address)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (place.isNotBlank()) {
                        Text(place, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
                Badge(
                    Clubs.roleLabel(detail.club.myRole),
                    if (detail.canManage) successColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                Clubs.scopeHint(detail.club.myRole, detail.canManage),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Trenerzy", detail.counts.coaches, Modifier.weight(1f))
                StatCard("Zawodnicy", detail.counts.athletes, Modifier.weight(1f))
                StatCard("Grupy", detail.counts.groups, Modifier.weight(1f))
            }
        }

        model.clubTempPassword?.let { note ->
            Card {
                Text(note, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Przekaż je właścicielowi konta; przy pierwszym logowaniu ustawi własne hasło.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        CollapsibleHeader("club-coaches", "Trenerzy klubu", count = detail.coaches.size) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (detail.coaches.isEmpty()) {
            Text("Brak trenerów w klubie.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        detail.coaches.forEach { coach ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(coach.displayName, size = 44)
                    Column(Modifier.weight(1f)) {
                        Text(coach.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "@${coach.login} · ${coach.athleteCount} zawodników · ${coach.groupCount} grup" +
                                if (coach.blocked) " · konto zablokowane" else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    if (coach.hidden) Badge("Ukryte", warningColor())
                    Badge(
                        Clubs.roleLabel(coach.clubRole),
                        if (coach.clubRole == "club_admin") successColor()
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (detail.canManage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                model.changeClubRole(
                                    coach.userId,
                                    if (coach.clubRole == "club_admin") "coach" else "club_admin",
                                )
                            },
                            enabled = !model.busy,
                        ) {
                            Text(
                                if (coach.clubRole == "club_admin") "Zmień na trenera"
                                else "Mianuj adminem klubu",
                            )
                        }
                        OutlinedButton(
                            onClick = { removeCoach = coach.userId to coach.displayName },
                            enabled = !model.busy,
                        ) {
                            Text("Usuń z klubu")
                        }
                    }
                }
            }
        }

        }
        }
        CollapsibleHeader("club-groups", "Grupy", count = detail.groups.size) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (detail.groups.isEmpty()) {
            Text("Brak grup w tym widoku.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        detail.groups.forEach { group ->
            Card {
                Text(group.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "Trener: ${group.coachName} · ${group.athleteCount} zawodników",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        }
        }
        CollapsibleHeader("club-athletes", "Zawodnicy", count = detail.athletes.size) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (detail.athletes.isEmpty()) {
            Text("Brak zawodników w tym widoku.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        detail.athletes.forEach { athlete ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(athlete.displayName, size = 40)
                    Column(Modifier.weight(1f)) {
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Trener: ${athlete.coachName}" +
                                (pl.cksslavia.slavsztanga.util.AthleteGroups.label(athlete.groupNames, athlete.groupName)?.let { " · $it" } ?: " · bez grupy") +
                                (athlete.weightCategory?.let { " · kat. $it" } ?: ""),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    if (athlete.hidden) Badge("Ukryte", warningColor())
                }
            }
        }

        }
        }
        if (detail.canManage) {
            CollapsibleHeader("club-new-coach", "Nowe konto trenerskie") {
            Card {
                OutlinedTextField(
                    value = coachName,
                    onValueChange = { coachName = it },
                    label = { Text("Imię i nazwisko trenera") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = coachLogin,
                    onValueChange = { coachLogin = it },
                    label = { Text("Login") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = coachIsAdmin, onCheckedChange = { coachIsAdmin = it })
                    Text("Admin klubu (widzi cały klub)", fontSize = 14.sp)
                }
                Button(
                    onClick = {
                        model.createClubCoach(
                            coachLogin,
                            coachName,
                            if (coachIsAdmin) "club_admin" else "coach",
                        )
                        coachName = ""
                        coachLogin = ""
                        coachIsAdmin = false
                    },
                    enabled = !model.busy && coachName.trim().length >= 2 && coachLogin.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Utwórz konto trenera")
                }
            }

            }
            CollapsibleHeader("club-invite-coach", "Zaproszenie istniejącego konta") {
            Card {
                OutlinedTextField(
                    value = inviteLogin,
                    onValueChange = { inviteLogin = it },
                    label = { Text("Login istniejącego konta trenera") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        model.inviteClubMember(inviteLogin, "coach")
                        inviteLogin = ""
                    },
                    enabled = !model.busy && inviteLogin.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Dopisz trenera do klubu")
                }
            }
            }
        }
    }

    removeCoach?.let { (userId, name) ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { removeCoach = null },
            title = { Text("Usunąć z klubu?") },
            text = {
                Text(
                    "Konto $name straci przynależność do tego klubu. Konto i dziennik zostają. " +
                        "Trenera z zawodnikami w klubie najpierw trzeba odciążyć.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    model.removeClubMember(userId)
                    removeCoach = null
                }) { Text("Usuń z klubu") }
            },
            dismissButton = {
                TextButton(onClick = { removeCoach = null }) { Text("Anuluj") }
            },
        )
    }
}

// Grupy: tworzenie, zmiana nazwy, skład i usuwanie (zawodnicy zostają).
// ---------------------------------------------------------------------------
