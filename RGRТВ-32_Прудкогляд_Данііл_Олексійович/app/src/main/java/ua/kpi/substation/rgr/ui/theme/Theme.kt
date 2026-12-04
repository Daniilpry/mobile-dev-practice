package ua.kpi.substation.rgr.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ua.kpi.substation.rgr.domain.Severity

private val Light = lightColorScheme(
    primary = Color(0xFF0D47A1), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3FF), onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF00695C), secondaryContainer = Color(0xFFB2DFDB),
    surface = Color(0xFFF8F9FC), surfaceVariant = Color(0xFFE3E7EF), background = Color(0xFFF3F5F9)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFA9C7FF), onPrimary = Color(0xFF003063),
    primaryContainer = Color(0xFF00468B), secondary = Color(0xFF80CBC4)
)

/** Кольори станів (узгоджені з галузевою практикою мнемосхем). */
object StatusColors {
    val normal = Color(0xFF2E7D32)
    val warning = Color(0xFFF9A825)
    val alarm = Color(0xFFC62828)
    val off = Color(0xFF9E9E9E)
    val energized = Color(0xFFD32F2F)     // шини під напругою — червоні
    val deenergized = Color(0xFF66BB6A)   // знеструмлені — зелені
    val t1 = Color(0xFF1565C0)
    val t2 = Color(0xFFEF6C00)

    fun of(s: Severity) = when (s) { Severity.INFO -> normal; Severity.WARNING -> warning; Severity.ALARM -> alarm }
}

@Composable
fun SubstationTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
