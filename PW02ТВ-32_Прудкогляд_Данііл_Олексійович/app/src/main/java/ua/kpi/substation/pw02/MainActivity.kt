package ua.kpi.substation.pw02

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ua.kpi.substation.pw02.ui.SubstationTheme
import ua.kpi.substation.pw02.ui.nav.AppNavigation

/**
 * Єдина Activity застосунку: у ній лише тема та навігаційний граф ([AppNavigation]).
 * Усі екрани (меню, форма, моніторинг, сховище) — composable-функції всередині NavHost.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SubstationTheme { AppNavigation() } }
    }
}
