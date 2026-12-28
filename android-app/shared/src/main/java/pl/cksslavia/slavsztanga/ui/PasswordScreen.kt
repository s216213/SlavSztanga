package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.PasswordBody
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.util.normalizePasswordInput
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class PasswordViewModel @Inject constructor(
    private val api: SlavApi,
    private val session: SessionStore,
) : ViewModel() {
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var done by mutableStateOf(false)

    // current == null tylko przy wymuszonej zmianie hasła tymczasowego.
    fun submit(current: String?, next: String, repeat: String) {
        if (busy) return
        if (next != repeat) {
            error = "Nowe hasła nie są takie same"
            return
        }
        if (next.length !in 10..128 || next.none { it in 'a'..'z' || it in 'A'..'Z' } || next.none { it.isDigit() }) {
            error = "Hasło ma mieć 10–128 znaków, literę i cyfrę"
            return
        }
        viewModelScope.launch {
            busy = true
            error = null
            try {
                val result = api.changePassword(PasswordBody(current?.let(::normalizePasswordInput), normalizePasswordInput(next)))
                session.save(result.accessToken, result.refreshToken, false, result.user.id, result.user.role)
                done = true
            } catch (_: IOException) {
                error = "Brak połączenia z serwerem"
            } catch (_: Exception) {
                error = if (current == null) {
                    "Nie udało się ustawić hasła. Hasło ma mieć 10–128 znaków, literę i cyfrę."
                } else {
                    "Nie udało się zmienić hasła. Sprawdź obecne hasło; nowe ma mieć 10–128 znaków, literę i cyfrę."
                }
            } finally {
                busy = false
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PasswordScreen(
    mustChange: Boolean,
    onDone: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    model: PasswordViewModel = hiltViewModel(),
) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(model.done) {
        if (model.done) onDone()
    }
    fun submit() {
        touched = true
        if (!model.busy) model.submit(if (mustChange) null else current, next, repeat)
    }
    val currentError = if (touched && !mustChange && current.isEmpty()) "Wpisz obecne hasło" else null
    val nextError = when {
        touched && next.isEmpty() -> "Wpisz nowe hasło"
        touched && (next.length !in 10..128 || next.none { it in 'a'..'z' || it in 'A'..'Z' } || next.none { it.isDigit() }) ->
            "Hasło ma mieć 10–128 znaków, literę i cyfrę"
        else -> null
    }
    val repeatError = when {
        touched && repeat.isEmpty() -> "Powtórz nowe hasło"
        touched && repeat != next -> "Nowe hasła nie są takie same"
        else -> null
    }
    AuthLayout(
        subtitle = if (mustChange) "Pierwsze logowanie" else "Konto zawodnika",
        tagline = if (mustChange) {
            "Ustaw własne hasło. Hasło tymczasowe od trenera nie będzie już potrzebne i nie musisz go wpisywać ponownie."
        } else {
            "Podaj obecne hasło i ustaw nowe."
        },
        onBack = onBack,
    ) {
        Text(
            if (mustChange) "Ustaw hasło" else "Zmień hasło",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        model.error?.let { AuthErrorBanner(it) }
        if (!mustChange) {
            PasswordField(
                current,
                { current = it },
                label = "Obecne hasło",
                imeAction = ImeAction.Next,
                isError = currentError != null,
                supportingText = currentError,
                autofillType = AutofillType.Password,
                enabled = !model.busy,
            )
        }
        PasswordField(
            next,
            { next = it },
            label = "Nowe hasło",
            imeAction = ImeAction.Next,
            isError = nextError != null,
            supportingText = nextError ?: "10–128 znaków, litera i cyfra.",
            autofillType = AutofillType.NewPassword,
            enabled = !model.busy,
        )
        PasswordField(
            repeat,
            { repeat = it },
            label = "Powtórz nowe hasło",
            onImeAction = { submit() },
            isError = repeatError != null,
            supportingText = repeatError,
            autofillType = AutofillType.NewPassword,
            enabled = !model.busy,
        )
        Button(
            onClick = { submit() },
            enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = Pill,
        ) {
            if (model.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text("Zapisywanie…", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("Zapisz", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
