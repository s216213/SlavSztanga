package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.shared.BuildConfig

/**
 * Wspólny premium układ ekranów logowania i ustawiania hasła: poświata
 * w tle, znak z ikoną sztangi, tytuł w kolorze onSurface (w ciemnym
 * motywie jasny — wcześniej dziedziczył czerń i znikał na tle), karta
 * formularza i dyskretna wersja aplikacji na dole. Formularz przewija
 * się nad klawiaturą (imePadding + scroll).
 */
@Composable
fun AuthLayout(
    subtitle: String,
    tagline: String,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.background, colors.primaryContainer.copy(alpha = 0.35f), colors.background),
                ),
            ),
    ) {
        // Miękka czerwona poświata za nagłówkiem.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 90.dp, y = (-110).dp)
                .size(300.dp)
                .background(
                    Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.22f), Color.Transparent)),
                    CircleShape,
                ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Wstecz",
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
                StaggeredItem(0) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.primary,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "SlavSztanga",
                                color = colors.onSurface,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                ".",
                                color = colors.primary,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Surface(shape = Pill, color = colors.primaryContainer) {
                            Text(
                                subtitle,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                color = colors.onPrimaryContainer,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(tagline, color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
                StaggeredItem(1) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.6f)),
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) { content() }
                    }
                }
                StaggeredItem(2) {
                    Text(
                        "SlavSztanga ${BuildConfig.VERSION_NAME} · dziennik treningowy dwuboju olimpijskiego",
                        color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun AuthErrorBanner(message: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.error.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            color = colors.error,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LoginScreen(
    model: LoginViewModel = hiltViewModel(),
    allowedRoles: Set<String>? = null,
    deniedMessage: String? = null,
    deniedMessages: Map<String, String> = emptyMap(),
    subtitle: String = "Aplikacja zawodnika",
) {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loginTouched by remember { mutableStateOf(false) }
    var passwordTouched by remember { mutableStateOf(false) }
    val loginError = if (loginTouched && login.isBlank()) "Wpisz login" else null
    val passwordError = if (passwordTouched && password.isEmpty()) "Wpisz hasło" else null

    fun submit() {
        loginTouched = true
        passwordTouched = true
        if (!model.busy && login.isNotBlank() && password.isNotEmpty()) {
            model.submit(login, password, allowedRoles, deniedMessage, deniedMessages)
        }
    }

    AuthLayout(
        subtitle = subtitle,
        tagline = "Zaloguj się kontem założonym przez trenera.",
    ) {
        model.error?.let { AuthErrorBanner(it) }
        OutlinedTextField(
            login,
            { login = it },
            label = { Text("Login") },
            modifier = Modifier.fillMaxWidth().autofillField(AutofillType.Username) { login = it },
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            isError = loginError != null,
            supportingText = loginError?.let { { Text(it) } },
            enabled = !model.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        )
        PasswordField(
            password,
            { password = it },
            label = "Hasło",
            onImeAction = { submit() },
            isError = passwordError != null,
            supportingText = passwordError,
            autofillType = AutofillType.Password,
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
                Text("Logowanie…", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("Zaloguj się", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Nie masz konta albo zapomniałeś hasła? Zgłoś się do trenera — konta zakłada trener, nie ma publicznej rejestracji.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
