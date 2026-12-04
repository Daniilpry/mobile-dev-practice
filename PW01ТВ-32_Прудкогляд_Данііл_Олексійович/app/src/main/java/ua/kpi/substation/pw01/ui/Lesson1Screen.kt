package ua.kpi.substation.pw01.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

/**
 * Практичне заняття №1 — перший «Hello World» застосунок.
 * Показує заголовок, два показники (напруга та температура трансформатора),
 * кнопку оновлення та анімацію зміни значень (просунутий рівень).
 */
@Composable
fun Lesson1Screen() {
    // Стан (State): при зміні значень Compose автоматично перемальовує UI.
    var voltage by remember { mutableFloatStateOf(110f) }
    var temperature by remember { mutableFloatStateOf(55f) }

    // Плавна анімація переходу між старим і новим значенням.
    val animatedVoltage by animateFloatAsState(voltage, tween(600), label = "voltage")
    val animatedTemp by animateFloatAsState(temperature, tween(600), label = "temp")
    // Колір температури змінюється при перегріві (> 75 °C).
    val tempColor by animateColorAsState(
        if (temperature > 75f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
        label = "tempColor"
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Hello, Substation!", fontSize = 28.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text("Підстанція з автоматизованим управлінням", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))

        // Два показники розташовані в одному рядку (Row).
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MetricCard("Напруга", "%.1f кВ".format(animatedVoltage), MaterialTheme.colorScheme.primary)
            MetricCard("Температура", "%.1f °C".format(animatedTemp), tempColor)
        }
        Spacer(Modifier.height(24.dp))

        Button(onClick = {
            // Симуляція динаміки: випадкові значення в робочому діапазоні.
            voltage = 108f + Random.nextFloat() * 6f
            temperature = 40f + Random.nextFloat() * 50f
        }) { Text("Оновити показники") }
    }
}

/** Картка з назвою та значенням показника. */
@Composable
private fun MetricCard(title: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    Card(elevation = CardDefaults.cardElevation(4.dp)) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
        }
    }
}
