package ua.kpi.substation.pw04

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import ua.kpi.substation.pw04.ui.*

/** Пункт нижнього меню — по одному на кожне практичне заняття PW4 (13–16). */
private data class Lesson(val title: String, val icon: ImageVector)

private val lessons = listOf(
    Lesson("ПЗ 13", Icons.AutoMirrored.Filled.ShowChart),
    Lesson("ПЗ 14", Icons.AutoMirrored.Filled.ViewList),
    Lesson("ПЗ 15", Icons.Default.FilterList),
    Lesson("ПЗ 16", Icons.Default.Place)
)

/** Єдина Activity застосунку: Compose-інтерфейс із нижньою навігацією між заняттями. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SubstationTheme { SubstationApp() } }
    }
}

@Composable
fun SubstationApp() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                lessons.forEachIndexed { index, lesson ->
                    NavigationBarItem(selected = selected == index, onClick = { selected = index },
                        icon = { Icon(lesson.icon, contentDescription = lesson.title) },
                        label = { Text(lesson.title) })
                }
            }
        }
    ) { padding ->
        Surface(Modifier.padding(padding).statusBarsPadding(), color = MaterialTheme.colorScheme.background) {
            // ViewModel-и створюються в області Activity, тому стан зберігається при перемиканні вкладок
            when (selected) {
                0 -> Lesson13Screen()
                1 -> Lesson14Screen()
                2 -> Lesson15Screen()
                else -> Lesson16Screen()
            }
        }
    }
}
