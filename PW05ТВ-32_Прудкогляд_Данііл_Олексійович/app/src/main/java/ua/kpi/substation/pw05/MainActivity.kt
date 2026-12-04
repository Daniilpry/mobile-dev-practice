package ua.kpi.substation.pw05

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import ua.kpi.substation.pw05.notify.Notifier
import ua.kpi.substation.pw05.ui.*

/** Пункт нижнього меню — по одному на кожне практичне заняття PW5 (17–20). */
private data class Lesson(val title: String, val icon: ImageVector)

private val lessons = listOf(
    Lesson("ПЗ 17", Icons.Default.Dashboard),
    Lesson("ПЗ 18", Icons.Default.Notifications),
    Lesson("ПЗ 19", Icons.Default.Insights),
    Lesson("ПЗ 20", Icons.Default.Speed)
)

/** Єдина Activity: Compose-інтерфейс із нижньою навігацією; відкриває вкладку з extra «tab» зі сповіщення. */
class MainActivity : ComponentActivity() {
    private var requestedTab by mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannels(this) // канали сповіщень створюються при старті (ідемпотентно)
        requestedTab = intent.getIntExtra(Notifier.EXTRA_TAB, -1)
        setContent { SubstationTheme { SubstationApp(requestedTab) { requestedTab = -1 } } }
    }

    // launchMode: Intent від сповіщення приходить у вже запущену Activity
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requestedTab = intent.getIntExtra(Notifier.EXTRA_TAB, -1)
    }
}

@Composable
fun SubstationApp(requestedTab: Int, onTabConsumed: () -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    // перехід на вкладку, запитану зі сповіщення (побічний ефект — у LaunchedEffect, не в композиції)
    LaunchedEffect(requestedTab) {
        if (requestedTab in lessons.indices) { selected = requestedTab; onTabConsumed() }
    }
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
            // TelemetryViewModel створюється в області Activity — спільний для всіх вкладок
            when (selected) {
                0 -> Lesson17Screen()
                1 -> Lesson18Screen()
                2 -> Lesson19Screen()
                else -> Lesson20Screen()
            }
        }
    }
}
