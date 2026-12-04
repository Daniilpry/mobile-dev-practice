package ua.kpi.substation.pw03

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ua.kpi.substation.pw03.ui.*

/** Пункт нижнього меню — по одному на кожне практичне заняття PW3. */
private data class Lesson(val title: String, val icon: ImageVector)

private val lessons = listOf(
    Lesson("ПЗ 9", Icons.Default.Storage),
    Lesson("ПЗ 10", Icons.Default.Cloud),
    Lesson("ПЗ 11", Icons.Default.Lock),
    Lesson("ПЗ 12", Icons.Default.ErrorOutline)
)

/**
 * Тримач DI-контейнера. Це ViewModel, тому контейнер (кеш, токен, мок-сервер) переживає
 * поворот екрана і не створюється заново.
 */
class AppHolder(app: Application) : AndroidViewModel(app) { val container = AppContainer(app) }

/** Єдина Activity застосунку: Compose-інтерфейс із перемиканням між заняттями. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SubstationTheme { SubstationApp() } }
    }
}

@Composable
fun SubstationApp(holder: AppHolder = viewModel()) {
    val c = holder.container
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
            // ViewModel кожного заняття створюється фабрикою з залежностями з контейнера.
            when (selected) {
                0 -> Lesson9Screen(viewModel(factory = viewModelFactory { initializer { RepositoryViewModel(c.substations) } }))
                1 -> Lesson10Screen(viewModel(factory = viewModelFactory { initializer { RestViewModel(c.substations, c) } }))
                2 -> Lesson11Screen(viewModel(factory = viewModelFactory { initializer { AuthViewModel(c.auth, c.telemetry, c.tokenStorage, c) } }))
                else -> Lesson12Screen(viewModel(factory = viewModelFactory { initializer { ErrorHandlingViewModel(c.substations, c) } }))
            }
        }
    }
}
