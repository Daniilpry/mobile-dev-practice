package ua.kpi.substation.pw01

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import ua.kpi.substation.pw01.ui.*

/** Пункт нижнього меню — по одному на кожне практичне заняття PW1. */
private data class Lesson(val title: String, val icon: ImageVector)

private val lessons = listOf(
    Lesson("ПЗ 1", Icons.Default.Bolt),
    Lesson("ПЗ 2", Icons.Default.Calculate),
    Lesson("ПЗ 3", Icons.Default.Tune),
    Lesson("ПЗ 4", Icons.Default.Lock)
)

/** Єдина Activity застосунку: Compose-інтерфейс із перемиканням між заняттями. */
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
            when (selected) {
                0 -> Lesson1Screen()
                1 -> Lesson2Screen()
                2 -> Lesson3Screen()
                else -> Lesson4Screen()
            }
        }
    }
}
