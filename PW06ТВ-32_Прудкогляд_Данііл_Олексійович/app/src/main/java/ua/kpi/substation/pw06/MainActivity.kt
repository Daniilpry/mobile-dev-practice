package ua.kpi.substation.pw06

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ua.kpi.substation.pw06.data.AnimationViewModel
import ua.kpi.substation.pw06.data.AttachmentsViewModel
import ua.kpi.substation.pw06.data.MeasurementsViewModel
import ua.kpi.substation.pw06.data.ReportViewModel
import ua.kpi.substation.pw06.data.ResourceViewModel
import ua.kpi.substation.pw06.data.SettingsRepository
import ua.kpi.substation.pw06.data.ThemeMode
import ua.kpi.substation.pw06.ui.Lesson21Screen
import ua.kpi.substation.pw06.ui.Lesson22Screen
import ua.kpi.substation.pw06.ui.Lesson23Screen
import ua.kpi.substation.pw06.ui.Lesson24Screen
import ua.kpi.substation.pw06.ui.Lesson25Screen
import ua.kpi.substation.pw06.ui.Lesson26Screen
import ua.kpi.substation.pw06.ui.Lesson27Screen
import ua.kpi.substation.pw06.ui.MenuScreen

/**
 * Єдина Activity застосунку. Навігація — Navigation Compose: стартовий екран «menu» зі списком із 7 розділів
 * (за заняттями 21–27) і окремий маршрут для кожного розділу; кнопка «Назад» є і в панелі розділу, і системна.
 * ViewModel створюються на рівні Activity, тому дані (вимірювання, вкладення, звіти) спільні між розділами.
 */
class MainActivity : ComponentActivity() {
    private val measurements: MeasurementsViewModel by viewModels()
    private val attachments: AttachmentsViewModel by viewModels()
    private val reports: ReportViewModel by viewModels()
    private val animation: AnimationViewModel by viewModels()
    private val resources_: ResourceViewModel by viewModels()
    private val settings by lazy { SettingsRepository(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by settings.theme.collectAsStateWithLifecycle()
            val dark = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
            // Кольори значків системних панелей узгоджуємо з темою застосунку (а не лише з системною).
            androidx.compose.runtime.LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            SubstationTheme(dark) { AppNav() }
        }
    }

    @Composable
    private fun AppNav() {
        val nav = rememberNavController()
        val back = { nav.popBackStack(); Unit }
        NavHost(nav, startDestination = "menu") {
            composable("menu") { MenuScreen(onOpen = { nav.navigate(it) }) }
            composable("l21") { Lesson21Screen(animation, back) }
            composable("l22") { Lesson22Screen(measurements, back) }
            composable("l23") { Lesson23Screen(attachments, back) }
            composable("l24") { Lesson24Screen(reports, measurements, attachments, back) }
            composable("l25") { Lesson25Screen(back) }
            composable("l26") { Lesson26Screen(resources_, settings, back) }
            composable("l27") { Lesson27Screen(back) }
        }
    }
}

/** Тема Material 3 зі світлою та темною схемами (колір акценту — синій «енергетичний»). */
@Composable
fun SubstationTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(primary = Color(0xFF90CAF9), primaryContainer = Color(0xFF0D3C6E))
    else lightColorScheme(primary = Color(0xFF0D47A1), primaryContainer = Color(0xFFD6E4FF))
    MaterialTheme(colorScheme = scheme, content = content)
}
