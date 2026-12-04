package ua.kpi.substation.pw01.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ua.kpi.substation.pw01.logic.AuthValidator

/**
 * Практичне заняття №4 — екрани авторизації та реєстрації оператора підстанції.
 * UI розділений на composable-функції; валідація — у AuthValidator.
 */
@Composable
fun Lesson4Screen() {
    var registerMode by rememberSaveable { mutableStateOf(false) }
    var welcome by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (registerMode) "Реєстрація оператора" else "Вхід в систему керування",
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)

        if (welcome != null) {
            Text(welcome!!, color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleMedium)
        }
        if (registerMode) {
            RegisterForm(onDone = { welcome = "Оператора «$it» зареєстровано"; registerMode = false })
        } else {
            LoginForm(onDone = { welcome = "Ласкаво просимо, $it!" })
        }
        TextButton(onClick = { registerMode = !registerMode; welcome = null }) {
            Text(if (registerMode) "Вже є акаунт? Увійти" else "Немає акаунта? Зареєструватися")
        }
    }
}

/** Форма входу: логін, пароль, повідомлення про помилки, індикатор завантаження. */
@Composable
private fun LoginForm(onDone: (String) -> Unit) {
    var login by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    // Помилки обчислюються з поточного стану — UI оновлюється автоматично.
    val loginError = if (submitted) AuthValidator.validateLogin(login) else null
    val passError = if (submitted) AuthValidator.validatePassword(password) else null

    // Імітація мережевого запиту: після натискання чекаємо 1 с.
    LaunchedEffect(loading) {
        if (loading) { delay(1000); loading = false; onDone(login) }
    }

    FormField("Логін", login, loginError, onChange = { login = it })
    FormField("Пароль", password, passError, secret = true, onChange = { password = it })
    SubmitButton("Увійти", loading) {
        submitted = true
        if (AuthValidator.validateLogin(login) == null && AuthValidator.validatePassword(password) == null) loading = true
    }
}

/** Форма реєстрації: ім'я, e-mail, пароль, підтвердження пароля. */
@Composable
private fun RegisterForm(onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val nameError = if (submitted) AuthValidator.validateLogin(name) else null
    val emailError = if (submitted) AuthValidator.validateEmail(email) else null
    val passError = if (submitted) AuthValidator.validatePassword(password) else null
    val confirmError = if (submitted) AuthValidator.validateConfirm(password, confirm) else null

    LaunchedEffect(loading) {
        if (loading) { delay(1000); loading = false; onDone(name) }
    }

    FormField("Ім'я оператора", name, nameError, onChange = { name = it })
    FormField("Електронна пошта", email, emailError, keyboard = KeyboardType.Email, onChange = { email = it })
    FormField("Пароль", password, passError, secret = true, onChange = { password = it })
    FormField("Підтвердження пароля", confirm, confirmError, secret = true, onChange = { confirm = it })
    SubmitButton("Зареєструватися", loading) {
        submitted = true
        val ok = listOf(AuthValidator.validateLogin(name), AuthValidator.validateEmail(email),
            AuthValidator.validatePassword(password), AuthValidator.validateConfirm(password, confirm)).all { it == null }
        if (ok) loading = true
    }
}

/** Універсальне текстове поле з підказкою про помилку. */
@Composable
private fun FormField(label: String, value: String, error: String?, secret: Boolean = false,
                      keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        isError = error != null, supportingText = { error?.let { Text(it) } },
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Кнопка відправки; під час «завантаження» показує індикатор і блокується. */
@Composable
private fun SubmitButton(text: String, loading: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(text)
    }
}
