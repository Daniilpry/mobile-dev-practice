package ua.kpi.substation.pw02.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw02.logic.Stations
import ua.kpi.substation.pw02.ui.components.ScreenScaffold
import ua.kpi.substation.pw02.ui.components.SectionCard

/**
 * Розділ ПЗ 5: демонстрація навігації. Показує аргумент, отриманий з меню, поточний стек переходів
 * (back stack) і дві різні дії повернення: popBackStack() та popUpTo(menu).
 *
 * @param backStack список маршрутів у стеку (від початку до поточного)
 */
@Composable
fun InfoScreen(
    stationId: String,
    backStack: List<String>,
    onBack: () -> Unit,
    onToMenu: () -> Unit,
    onOpenSelf: () -> Unit
) {
    val station = Stations.byId(stationId)
    ScreenScaffold(title = "Навігація та back stack", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.widthIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionCard("Аргумент маршруту «station»") {
                    Text("id = ${station.id}", fontFamily = FontFamily.Monospace)
                    Text("${station.name}, ${station.nominalKv.toInt()} кВ, ${station.ratedMva.toInt()} МВА")
                }
                SectionCard("Стек переходів (back stack)") {
                    backStack.forEachIndexed { i, route ->
                        Text("${i + 1}. $route" + if (i == backStack.lastIndex) "  ← поточний" else "",
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                SectionCard("Керування стеком") {
                    Text("«Назад» виконує popBackStack(); «У меню» — navigate(menu) з popUpTo(menu), що очищає все зверху.",
                        style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onBack, Modifier.weight(1f)) { Text("Назад") }
                        Button(onClick = onToMenu, Modifier.weight(1f)) { Text("У меню") }
                    }
                    OutlinedButton(onClick = onOpenSelf, Modifier.fillMaxWidth()) { Text("Відкрити ще одну копію екрана") }
                }
            }
        }
    }
}
