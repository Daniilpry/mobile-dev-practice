package ua.kpi.substation.pw05.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw05.logic.Level

private val Light = lightColorScheme(
    primary = Color(0xFF1565C0), secondary = Color(0xFFFFB300),
    tertiary = Color(0xFF2E7D32), background = Color(0xFFF4F7FB)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF90CAF9), secondary = Color(0xFFFFCA28), tertiary = Color(0xFF81C784)
)

/** Тема Material 3 застосунку: світла/темна залежно від системи. */
@Composable
fun SubstationTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Колір рівня небезпеки (єдиний для карток, графіків, приладів). */
fun levelColor(l: Level): Color = when (l) {
    Level.NORMAL -> Color(0xFF2E7D32)
    Level.WARNING -> Color(0xFFF9A825)
    Level.ALARM -> Color(0xFFC62828)
}

/** Заголовок екрана з підзаголовком. */
@Composable
fun ScreenTitle(text: String, sub: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Картка-секція із заголовком. */
@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
