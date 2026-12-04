package ua.kpi.substation.pw06.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.substation.pw06.logic.CheckResult
import ua.kpi.substation.pw06.logic.SelfCheck

/** Перелік тестових наборів проєкту (відповідає файлам у src/test та src/androidTest). */
private val suites = listOf(
    "CsvCodecTest — CSV: лапки, коми, помилкові рядки, заголовок" to "unit",
    "JsonCodecTest — JSON: кругова перевірка, чужий формат, обірваний файл" to "unit",
    "MeasurementLogicTest — відбір, сортування, агрегація, сховище" to "unit",
    "ReportLogicTest — підсумки, вердикт, таблиця, перенос слів" to "unit",
    "ResourceLogicTest / AttachmentLogicTest — відсотки, рівні, inSampleSize" to "unit",
    "AnimationViewModelTest — потік станів на віртуальному часі (coroutines-test)" to "unit",
    "MenuAndNavigationTest — меню з 7 розділами, перехід і повернення" to "UI",
    "LessonScreensTest — форма запису, генерація PDF, самоперевірка, ресурси, збірка" to "UI",
)

/**
 * ПЗ 25. Центр якості: перелік тестових наборів та запуск самоперевірки логіки на пристрої.
 * Повні результати запусків (JUnit, Compose UI test на емуляторі) наведено у звіті та README.
 */
@Composable
fun Lesson25Screen(onBack: () -> Unit) {
    var results by remember { mutableStateOf<List<CheckResult>?>(null) }
    LessonScaffold("ПЗ 25 · Тестування", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionCard("Тестові набори проєкту") {
                suites.forEach { (name, kind) ->
                    Row { Text("[$kind] ", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary); Text(name, fontSize = 12.sp) }
                }
                Text("Запуск: ./gradlew test (unit), ./gradlew connectedDebugAndroidTest (UI на емуляторі).", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard("Самоперевірка на пристрої") {
                Button({ results = SelfCheck.run() }, modifier = Modifier.testTag("btnSelfCheck")) { Text("Запустити перевірки") }
                results?.let { list ->
                    val ok = list.count { it.passed }
                    Text("Пройдено: $ok із ${list.size}", fontWeight = FontWeight.Bold,
                        color = if (ok == list.size) StatusColors.ok else StatusColors.crit, modifier = Modifier.testTag("selfCheckSummary"))
                    list.forEach { r ->
                        Column {
                            Text((if (r.passed) "✔ " else "✘ ") + r.name, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                color = if (r.passed) StatusColors.ok else StatusColors.crit)
                            Text(r.detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
