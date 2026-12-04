package ua.kpi.substation.pw03.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.substation.pw03.domain.UiState

/**
 * ПЗ 10. REST API + JSON. Дані приходять через Retrofit з мок-інтерсептора, Gson розбирає
 * JSON у DTO, Repository перетворює їх на доменні моделі. Екран має фільтр за класом напруги,
 * сортування та перемикач «сирого» JSON відповіді.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Lesson10Screen(vm: RestViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val visible by vm.visible.collectAsStateWithLifecycle()
    val filter by vm.voltageFilter.collectAsStateWithLifecycle()
    val sort by vm.sortBy.collectAsStateWithLifecycle()
    val raw by vm.rawJson.collectAsStateWithLifecycle()
    var showRaw by rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 12.dp)) {
        item { ScreenTitle("ПЗ 10", "REST API + JSON (Retrofit + Gson)") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.load() }) { Text("GET /substations") }
                FilterChip(selected = showRaw, onClick = { showRaw = !showRaw }, label = { Text("Сирий JSON") })
            }
        }
        if (showRaw) item {
            Card(Modifier.fillMaxWidth()) {
                Text(raw.take(900).ifBlank { "(запитів ще не було)" }, fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                    modifier = Modifier.padding(8.dp).heightIn(max = 220.dp).verticalScroll(rememberScrollState()))
            }
        }
        item {
            // Фільтр за класом напруги (значення беруться з отриманих даних).
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filter == null, onClick = { vm.voltageFilter.value = null }, label = { Text("Усі") })
                listOf(330, 150, 110, 35).forEach { kv ->
                    FilterChip(selected = filter == kv, onClick = { vm.voltageFilter.value = kv }, label = { Text("$kv") })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SortBy.entries.forEach {
                    FilterChip(selected = sort == it, onClick = { vm.sortBy.value = it }, label = { Text(it.title) })
                }
            }
        }
        when (val s = state) {
            UiState.Loading -> item { LoadingBox("Завантаження…") }
            is UiState.Error -> item { ErrorCard(s.error, onRetry = { vm.load() }) }
            is UiState.Success -> {
                item { Text("Отримано записів: ${s.data.size}, після фільтра: ${visible.size}", style = MaterialTheme.typography.bodySmall) }
                items(visible, key = { it.id }) { SubstationCard(it) }
            }
        }
    }
}
