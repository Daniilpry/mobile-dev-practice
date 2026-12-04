package ua.kpi.substation.pw06.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Опис розділу меню: маршрут навігації, номер заняття, назва та короткий опис. */
data class Section(val route: String, val number: Int, val title: String, val description: String)

val sections = listOf(
    Section("l21", 21, "Анімація та візуалізація даних", "animate*AsState, AnimatedVisibility, AnimatedContent, нескінченна пульсація, анімований графік"),
    Section("l22", 22, "CSV і JSON", "Запис/читання вимірювань, власний парсер CSV, org.json, SAF-імпорт/експорт, відбір за періодом"),
    Section("l23", 23, "Фото та документи", "Галерея, камера (FileProvider), вибір документів, прив'язка до підстанції"),
    Section("l24", 24, "PDF-звіт", "PdfDocument: текст, таблиця, графік, кілька сторінок; відкриття та поширення"),
    Section("l25", 25, "Тестування", "Unit-тести, Compose UI-тести, самоперевірка на пристрої"),
    Section("l26", 26, "Моніторинг ресурсів", "Батарея, пам'ять, сховище, мережа, CPU — у реальному часі через Flow"),
    Section("l27", 27, "Збірка, публікація, презентація", "Підпис release, R8, AAB/APK, кроки публікації, слайди проєкту"),
)

/** Стартовий екран-меню: сім розділів не вміщаються в нижню навігацію, тому вони подані списком карток. */
@Composable
fun MenuScreen(onOpen: (String) -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding()) {
            Text("Substation PW6", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
            Text("Підстанція з автоматизованим управлінням · варіант 17", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp, end = 16.dp))
            LazyColumn(Modifier.testTag("menuList"), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(sections, key = { it.route }) { s ->
                    Card(Modifier.fillMaxWidth().clickable { onOpen(s.route) }.testTag("menu_${s.route}")) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                                Text("${s.number}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.padding(start = 14.dp)) {
                                Text(s.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(s.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
