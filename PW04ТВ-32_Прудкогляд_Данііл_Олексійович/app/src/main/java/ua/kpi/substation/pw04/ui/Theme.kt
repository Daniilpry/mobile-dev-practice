package ua.kpi.substation.pw04.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ua.kpi.substation.pw04.data.SubState

private val Light = lightColorScheme(
    primary = Color(0xFF1565C0), secondary = Color(0xFFFFB300),
    tertiary = Color(0xFF2E7D32), background = Color(0xFFF4F7FB)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF90CAF9), secondary = Color(0xFFFFCA28), tertiary = Color(0xFF81C784)
)

/** Тема Material 3 застосунку «Підстанція»: світла/темна залежно від системи. */
@Composable
fun SubstationTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Колір індикатора стану підстанції (спільний для списку, мапи та деталей). */
fun stateColor(s: SubState): Color = when (s) {
    SubState.NORMAL -> Color(0xFF2E7D32)
    SubState.WARNING -> Color(0xFFF9A825)
    SubState.ALARM -> Color(0xFFC62828)
    SubState.OFFLINE -> Color(0xFF757575)
}
