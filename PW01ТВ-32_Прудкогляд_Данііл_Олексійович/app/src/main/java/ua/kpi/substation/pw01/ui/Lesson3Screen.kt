package ua.kpi.substation.pw01.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw01.R

/**
 * Практичне заняття №3 — основи Jetpack Compose: composable-функції, layout,
 * текст, зображення, кнопки. Панель керування вимикачем і режимом підстанції.
 */
@Composable
fun Lesson3Screen() {
    var breakerOn by rememberSaveable { mutableStateOf(true) }
    var autoMode by rememberSaveable { mutableStateOf(true) }
    var log by remember { mutableStateOf(listOf("Система запущена")) }

    // Допоміжна лямбда для запису подій у журнал (останні 5).
    fun addLog(text: String) { log = (listOf(text) + log).take(5) }

    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelHeader()
        Image(painterResource(R.drawable.ic_substation), contentDescription = "Підстанція",
            modifier = Modifier.size(96.dp))
        StatusRow("Вимикач 110 кВ", if (breakerOn) "УВІМКНЕНО" else "ВИМКНЕНО", breakerOn)
        StatusRow("Режим керування", if (autoMode) "АВТОМАТИЧНИЙ" else "РУЧНИЙ", autoMode)

        // Кілька кнопок у Row (середній рівень складності).
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                breakerOn = !breakerOn
                addLog(if (breakerOn) "Вимикач увімкнено" else "Вимикач вимкнено")
            }, enabled = !autoMode) { Text(if (breakerOn) "Вимкнути" else "Увімкнути") }
            OutlinedButton(onClick = {
                autoMode = !autoMode
                addLog(if (autoMode) "Увімкнено автоматичний режим" else "Увімкнено ручний режим")
            }) { Text(if (autoMode) "Перейти на ручний" else "Перейти на авто") }
        }
        if (autoMode) Text("У автоматичному режимі ручне керування вимикачем заблоковане.",
            style = MaterialTheme.typography.bodySmall)

        HorizontalDivider()
        Text("Журнал подій", fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
        log.forEach { Text("• $it", modifier = Modifier.align(Alignment.Start)) }
    }
}

/** Заголовок екрана (окрема composable-функція). */
@Composable
private fun PanelHeader() {
    Text("Панель керування підстанцією", style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary)
}

/** Рядок «назва — значення» з кольоровим індикатором. */
@Composable
private fun StatusRow(title: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title)
        Text(value, fontWeight = FontWeight.Bold,
            color = if (ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
    }
}
