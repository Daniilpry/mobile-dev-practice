package ua.kpi.substation.pw02.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ua.kpi.substation.pw02.logic.GridStatus

private val Light = lightColorScheme(
    primary = Color(0xFF1565C0),
    secondary = Color(0xFFFFB300),
    tertiary = Color(0xFF2E7D32),
    background = Color(0xFFF4F7FB)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF90CAF9),
    secondary = Color(0xFFFFCA28),
    tertiary = Color(0xFF81C784)
)

/** Тема Material 3 для застосунку «Підстанція»: світла/темна залежно від системи. */
@Composable
fun SubstationTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Колір індикатора статусу: зелений / бурштиновий / червоний. */
fun statusColor(status: GridStatus): Color = when (status) {
    GridStatus.NORMAL -> Color(0xFF2E7D32)
    GridStatus.WARNING -> Color(0xFFF9A825)
    GridStatus.ALARM -> Color(0xFFC62828)
}
