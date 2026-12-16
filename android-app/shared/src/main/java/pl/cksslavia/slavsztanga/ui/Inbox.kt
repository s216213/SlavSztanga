package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.data.PlanRequestBody
import pl.cksslavia.slavsztanga.data.PresenceBody
import pl.cksslavia.slavsztanga.data.QuestionBody
import pl.cksslavia.slavsztanga.data.ReadBody
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.WellbeingBody
import javax.inject.Inject

@HiltViewModel
class InboxViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var items by mutableStateOf<List<NotificationRow>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var info by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                items = api.notifications().notifications
                error = null
            } catch (_: Exception) {
                error = "Nie udało się wczytać powiadomień."
            } finally {
                loading = false
            }
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            runCatching { api.readNotifications(ReadBody()) }
            load()
        }
    }

    private fun send(block: suspend () -> Unit, ok: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            info = null
            error = null
            try {
                block()
                info = ok
            } catch (e: retrofit2.HttpException) {
                error = when (e.code()) {
                    422 -> "Za dużo zgłoszeń na dziś albo niepoprawne dane. Spróbuj później."
                    else -> "Nie udało się wysłać (${e.code()})."
                }
            } catch (_: Exception) {
                error = "Brak połączenia z serwerem."
            } finally {
                busy = false
            }
        }
    }

    fun requestPlan() = send({ api.planRequest(PlanRequestBody()) }, "Prośba o plan wysłana do trenera.")
    fun presence(present: Boolean) = send(
        { api.presence(PresenceBody(present)) },
        if (present) "Trener wie, że będziesz." else "Trener wie, że Cię nie będzie.",
    )
    fun wellbeing(note: String) = send({ api.wellbeing(WellbeingBody(note = note)) }, "Zgłoszenie wysłane do trenera.")
    fun question(body: String) = send({ api.question(QuestionBody(body)) }, "Pytanie wysłane do trenera.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(onBack: () -> Unit, model: InboxViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { model.load() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Powiadomienia", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                },
                actions = {
                    if (model.items.any { it.readAt == null }) {
                        OutlinedButton(onClick = { model.markAllRead() }, shape = Pill) {
                            Text("Przeczytane", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            model.error?.let { AuthErrorBanner(it) }
            if (model.loading) {
                Text("Ładowanie…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (model.items.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("Brak powiadomień", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Wiadomości od trenera i systemu pojawią się tutaj.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            } else {
                model.items.forEach { item ->
                    val unread = item.readAt == null
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (unread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                if (unread) Text("nowe", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Text(item.body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            Text(item.createdAt.take(16).replace("T", " "), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Akcje zawodnika do trenera: prośba o plan, obecność, samopoczucie, pytanie. */
@Composable
fun CoachContactCard(model: InboxViewModel = hiltViewModel()) {
    var note by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { mode = "wellbeing" }, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Ból / zmęczenie", color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(onClick = { mode = "question" }, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Pytanie", color = MaterialTheme.colorScheme.primary)
                }
            }
            if (mode != null) {
                OutlinedTextField(
                    note,
                    { note = it },
                    label = { Text(if (mode == "wellbeing") "Co się dzieje?" else "Twoje pytanie") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
                )
                Button(
                    onClick = {
                        if (note.isNotBlank()) {
                            if (mode == "wellbeing") model.wellbeing(note.trim()) else model.question(note.trim())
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
