package ua.kpi.substation.pw04.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw04.data.GeoPoint
import ua.kpi.substation.pw04.logic.GeoMath

/** Центр Києва — використовується лише як явно позначена тестова позиція, якщо GPS недоступний. */
private val KYIV = GeoPoint(50.4501, 30.5234)

/**
 * ПЗ 16: GPS та мапа. Runtime-запит дозволу, оновлення позиції через LocationManager (Flow),
 * відстань до підстанцій (Location.distanceBetween), найближча підстанція, схематична мапа.
 */
@Composable
fun Lesson16Screen(vm: SubstationsViewModel = viewModel()) {
    val context = LocalContext.current
    val tracker = remember { LocationTracker(context) }
    val all by vm.all.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(tracker.hasPermission()) }
    var providerOn by remember { mutableStateOf(tracker.providerEnabled()) }
    var location by remember { mutableStateOf<GeoPoint?>(null) }
    var simulated by remember { mutableStateOf(false) }

    // Системний діалог запиту дозволу (точний + приблизний)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res.values.any { it }
    }
    // Слухаємо позицію лише поки екран видимий (STARTED) і дозвіл надано
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            providerOn = tracker.providerEnabled()
            if (providerOn) {
                try {
                    tracker.updates().collect { location = it; simulated = false }
                } catch (e: SecurityException) { granted = false }
            }
        }
    }

    // Відстані рахуємо системним Location.distanceBetween
    val distances = remember(location, all) {
        location?.let { GeoMath.sortedByDistance(it, all, LocationTracker::androidDistance) } ?: emptyList()
    }
    val nearest = distances.firstOrNull()
    val selected = all.firstOrNull { it.id == selectedId }
    val listState = rememberLazyListState()
    // Коли з'являється перша позиція, список переупорядковується за відстанню — повертаємось угору.
    LaunchedEffect(location != null) { listState.scrollToItem(0) }

    Column {
        ScreenTitle("Геолокація та мапа", "LocationManager • Location.distanceBetween • Canvas-мапа")
        Card(Modifier.fillMaxWidth().height(250.dp).padding(horizontal = 16.dp)) {
            SubstationMap(all, selectedId, location, onMarkerClick = vm::select)
        }
        StatusCard(granted, providerOn, location, simulated, nearest?.let { it.first.name to GeoMath.formatDistance(it.second) },
            onRequest = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
            onSimulate = { location = KYIV; simulated = true })
        if (selected != null) {
            OutlinedButton(onClick = { openGeo(context, selected) }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("Відкрити «${selected.name}» у зовнішніх мапах")
            }
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 12.dp), verticalArrangement = ListSpacing) {
            val rows = if (distances.isNotEmpty()) distances else all.sortedBy { it.name }.map { it to Double.NaN }
            items(rows, key = { it.first.id }) { (s, d) ->
                SubstationCard(s, s.id == selectedId, onClick = { vm.select(if (s.id == selectedId) null else s.id) },
                    extra = if (d.isNaN()) null else "Відстань: ${GeoMath.formatDistance(d)}" +
                        if (s.id == nearest?.first?.id) "  • найближча" else "")
            }
        }
    }
}

/** Картка стану геолокації: дозвіл / GPS вимкнено / очікування сигналу / координати + найближча ПС. */
@Composable
private fun StatusCard(
    granted: Boolean, providerOn: Boolean, location: GeoPoint?, simulated: Boolean,
    nearest: Pair<String, String>?, onRequest: () -> Unit, onSimulate: () -> Unit
) {
    Card(Modifier.fillMaxWidth().padding(16.dp, 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                !granted -> {
                    Text("Потрібен дозвіл на геолокацію", fontWeight = FontWeight.Bold)
                    Text("Він потрібен, щоб показати вашу позицію та відстань до підстанцій.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequest) { Text("Надати дозвіл") }
                        OutlinedButton(onClick = onSimulate) { Text("Тестова позиція") }
                    }
                }
                !providerOn && location == null -> {
                    Text("Геолокацію вимкнено в налаштуваннях пристрою", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = onSimulate) { Text("Тестова позиція (Київ)") }
                }
                location == null -> {
                    Text("Очікування сигналу GPS…", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = onSimulate) { Text("Тестова позиція (Київ)") }
                }
                else -> {
                    Text("Ваша позиція${if (simulated) " (тестова)" else ""}", fontWeight = FontWeight.Bold)
                    Text(String.format("Широта %.5f, довгота %.5f", location.lat, location.lon))
                    nearest?.let {
                        Text("Найближча підстанція: ${it.first} — ${it.second}", color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
