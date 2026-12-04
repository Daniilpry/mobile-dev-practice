package ua.kpi.substation.pw03.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import ua.kpi.substation.pw03.domain.*

/**
 * ПЗ 11. Автентифікація через mock-API: форма входу → JWT → сесія. Після входу доступні
 * захищені ресурси; інтерфейс адаптується до ролі з токена: оператор бачить кнопки керування
 * вимикачем, спостерігач — лише телеметрію.
 */
@Composable
fun Lesson11Screen(vm: AuthViewModel) {
    val session by vm.session.collectAsStateWithLifecycle()
    val loginState by vm.loginState.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val short by vm.shortToken.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0)) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenTitle("ПЗ 11", "Автентифікація (mock JWT)")
            val s = session
            if (s == null) {
                LoginForm(loginState, short, onShort = vm::setShortToken, onLogin = vm::login)
                // Захищений запит без токена: клієнтська перевірка одразу дає 401.
                OutlinedButton(onClick = vm::loadTelemetry) { Text("Запит телеметрії без токена") }
                (telemetry as? UiState.Error)?.let { ErrorCard(it.error, null) }
            } else {
                SessionCard(s, onLogout = vm::logout)
                Button(onClick = vm::loadTelemetry) { Text("GET /substations/1/telemetry (захищений)") }
                when (val t = telemetry) {
                    UiState.Loading -> LoadingBox("Запит телеметрії…")
                    is UiState.Error -> ErrorCard(t.error, onRetry = vm::loadTelemetry)
                    is UiState.Success -> TelemetryCard(t.data)
                    null -> {}
                }
                // Адаптація UI до ролі: керування бачить лише OPERATOR.
                if (s.role.canControl) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Керування вимикачем ПС Північна (лише оператор)", fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { vm.setBreaker(true) }) { Text("Увімкнути") }
                                Button(onClick = { vm.setBreaker(false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Вимкнути") }
                            }
                        }
                    }
                } else {
                    Text("Роль «${s.role.title}»: керування вимикачем недоступне.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = vm::tamperToken) { Text("Пошкодити токен (тест 401)") }
            }
        }
    }
}

@Composable
private fun LoginForm(state: UiState<Session>?, short: Boolean, onShort: (Boolean) -> Unit, onLogin: (String, String) -> Unit) {
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(user, { user = it }, label = { Text("Логін") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Пароль") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(short, onShort); Spacer(Modifier.width(8.dp)); Text("Короткий токен (15 с)")
            }
            Button(onClick = { onLogin(user, pass) }, enabled = state != UiState.Loading) { Text("Увійти") }
            Text("Тестові облікові записи: operator / operator123, viewer / viewer123", style = MaterialTheme.typography.bodySmall)
            when (state) {
                UiState.Loading -> LoadingBox("Вхід…")
                is UiState.Error -> ErrorCard(state.error, null)
                else -> {}
            }
        }
    }
}

/** Картка сесії: користувач, роль та зворотний відлік терміну дії токена (з payload JWT). */
@Composable
private fun SessionCard(s: Session, onLogout: () -> Unit) {
    var left by remember { mutableLongStateOf((s.expiresAtMs - System.currentTimeMillis()) / 1000) }
    LaunchedEffect(s) { while (true) { left = (s.expiresAtMs - System.currentTimeMillis()) / 1000; delay(1000) } }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Користувач: ${s.username} · роль: ${s.role.title}", fontWeight = FontWeight.Bold)
            Text(if (left > 0) "Токен дійсний ще $left с" else "Токен прострочено — виконайте вхід повторно")
            Text("JWT: ${s.token.take(24)}…", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onLogout) { Text("Вийти") }
        }
    }
}

@Composable
private fun TelemetryCard(t: Telemetry) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Телеметрія ПС №${t.substationId}", fontWeight = FontWeight.SemiBold)
            Text("U = %.1f кВ · I = %.0f А · f = %.2f Гц".format(t.voltageKv, t.currentA, t.frequencyHz))
            Text("T трансформатора = %.1f °C · S = %.1f МВ·А".format(t.transformerTempC, t.apparentMva))
            Text(t.timestamp, style = MaterialTheme.typography.bodySmall)
        }
    }
}
