package ua.kpi.substation.pw01.logic

/**
 * Валідація форм авторизації та реєстрації оператора підстанції.
 * Кожна функція повертає текст помилки або null, якщо дані коректні.
 */
object AuthValidator {
    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateLogin(login: String): String? = when {
        login.isBlank() -> "Введіть логін"
        login.length < 3 -> "Логін має містити щонайменше 3 символи"
        else -> null
    }

    fun validateEmail(email: String): String? = when {
        email.isBlank() -> "Введіть електронну пошту"
        !EMAIL.matches(email.trim()) -> "Некоректний формат електронної пошти"
        else -> null
    }

    fun validatePassword(password: String): String? = when {
        password.isEmpty() -> "Введіть пароль"
        password.length < 6 -> "Пароль має містити щонайменше 6 символів"
        !password.any { it.isDigit() } -> "Пароль має містити хоча б одну цифру"
        else -> null
    }

    fun validateConfirm(password: String, confirm: String): String? =
        if (password != confirm) "Паролі не збігаються" else null
}
