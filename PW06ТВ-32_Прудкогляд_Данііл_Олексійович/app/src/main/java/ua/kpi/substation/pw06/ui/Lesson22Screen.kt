@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package ua.kpi.substation.pw06.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw06.data.FileFormat
import ua.kpi.substation.pw06.data.MeasurementsViewModel
import ua.kpi.substation.pw06.logic.Measurement
import ua.kpi.substation.pw06.logic.MeasurementLogic
import ua.kpi.substation.pw06.logic.SortField
import ua.kpi.substation.pw06.logic.StationCatalog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/**
 * ПЗ 22. CSV та JSON: форма додавання вимірювання, збереження у внутрішнє сховище (filesDir/data),
 * перегляд тексту файлу, імпорт/експорт через системний файловий пікер (SAF),
 * відбір за періодом і класом напруги, сортування та графік середнього добового навантаження.
 */
@Composable
fun Lesson22Screen(vm: MeasurementsViewModel, onBack: () -> Unit) {
    val visible by vm.visible.collectAsStateWithLifecycle()
    val all by vm.all.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val format by vm.format.collectAsStateWithLifecycle()
    var showForm by rememberSaveable { mutableStateOf(false) }
    var showRaw by rememberSaveable { mutableStateOf(false) }
    var showRange by rememberSaveable { mutableStateOf(false) }

    // SAF: користувач сам обирає, куди зберегти файл і який файл імпортувати.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(format.mime)) { uri -> if (uri != null) vm.exportTo(uri, format) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importFrom(uri) }

    LessonScaffold("ПЗ 22 · CSV і JSON", onBack) {
        LazyColumn(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Формат:", fontSize = 13.sp)
                        FileFormat.entries.forEach { f ->
                            FilterChip(format == f, { vm.setFormat(f) }, label = { Text(f.title) }, modifier = Modifier.testTag("fmt_${f.title}"))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button({ vm.reload(format) }, modifier = Modifier.testTag("btnReload")) { Text("Прочитати файл") }
                        OutlinedButton({ exportLauncher.launch("substation_measurements.${format.ext}") }, modifier = Modifier.testTag("btnExport")) { Text("Експорт…") }
                        OutlinedButton({ importLauncher.launch(arrayOf("text/*", "application/json", "*/*")) }, modifier = Modifier.testTag("btnImport")) { Text("Імпорт…") }
                        TextButton({ showForm = !showForm }, modifier = Modifier.testTag("btnForm")) { Text(if (showForm) "Сховати форму" else "Додати запис") }
                        TextButton({ showRaw = !showRaw }, modifier = Modifier.testTag("btnRaw")) { Text(if (showRaw) "Сховати файл" else "Показати файл") }
                    }
                    Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("message"))
                }
            }
            if (showRaw) item {
                SectionCard("Початок файлу (${format.title})") {
                    Text(preview.ifBlank { "(порожньо)" }, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 14, modifier = Modifier.testTag("rawPreview"))
                }
            }
            if (showForm) item { AddForm(vm) }

            item {
                SectionCard("Відбір і сортування") {
                    Text("Період", fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val today = LocalDate.now()
                        listOf("Усі" to null, "3 доби" to 3L, "7 діб" to 7L).forEach { (t, d) ->
                            val sel = if (d == null) query.from == null && query.to == null else query.from == today.minusDays(d) && query.to == null
                            FilterChip(sel, { vm.setQuery { it.copy(from = d?.let { x -> today.minusDays(x) }, to = null) } }, label = { Text(t) })
                        }
                        FilterChip(query.to != null, { showRange = true }, label = { Text(if (query.to != null) "${query.from} … ${query.to}" else "Власний…") }, modifier = Modifier.testTag("chipRange"))
                    }
                    Text("Клас напруги, кВ", fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StationCatalog.voltageClasses.forEach { c ->
                            FilterChip(c in query.classes, { vm.setQuery { q -> q.copy(classes = if (c in q.classes) q.classes - c else q.classes + c) } }, label = { Text("$c") }, modifier = Modifier.testTag("cls_$c"))
                        }
                    }
                    Text("Сортування", fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                        SortField.entries.forEach { f ->
                            FilterChip(query.sort == f, { vm.setQuery { it.copy(sort = f) } }, label = { Text(f.title) })
                        }
                        OutlinedButton({ vm.setQuery { it.copy(descending = !it.descending) } }) { Text(if (query.descending) "↓ спадання" else "↑ зростання") }
                    }
                }
            }
            item {
                SectionCard("Середнє навантаження за добу, МВт") { DailyChart(MeasurementLogic.dailyAverageLoad(visible), Modifier.fillMaxWidth().height(110.dp)) }
            }
            item { Text("Записів: ${visible.size} із ${all.size}", fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("count")) }
            items(visible, key = { it.id }) { m -> MeasurementRow(m, onDelete = { vm.delete(m.id) }) }
            item { Box(Modifier.height(16.dp)) }
        }
    }

    if (showRange) {
        val st = rememberDateRangePickerState()
        AlertDialog(
            onDismissRequest = { showRange = false },
            confirmButton = {
                TextButton({
                    val a = st.selectedStartDateMillis; val b = st.selectedEndDateMillis
                    if (a != null && b != null) vm.setQuery {
                        it.copy(from = Instant.ofEpochMilli(a).atZone(ZoneOffset.UTC).toLocalDate(), to = Instant.ofEpochMilli(b).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showRange = false
                }) { Text("Застосувати") }
            },
            dismissButton = { TextButton({ showRange = false }) { Text("Скасувати") } },
            text = { DateRangePicker(st, Modifier.height(480.dp), title = { Text("Період вимірювань", Modifier.padding(16.dp)) }, showModeToggle = false) },
        )
    }
}

/** Форма нового вимірювання: підстанція зі списку + числові поля; помилки перевірки показуються під формою. */
@Composable
private fun AddForm(vm: MeasurementsViewModel) {
    var station by rememberSaveable { mutableStateOf(StationCatalog.all[1].name) }
    var menu by remember { mutableStateOf(false) }
    var u by rememberSaveable { mutableStateOf("") }
    var i by rememberSaveable { mutableStateOf("") }
    var t by rememberSaveable { mutableStateOf("") }
    var p by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    SectionCard("Нове вимірювання") {
        Box {
            OutlinedButton({ menu = true }, modifier = Modifier.testTag("stationPick")) { Text(station) }
            DropdownMenu(menu, { menu = false }) {
                StationCatalog.all.forEach { s -> DropdownMenuItem(text = { Text("${s.name} · ${s.voltageClass} кВ") }, onClick = { station = s.name; menu = false }) }
            }
        }
        val kb = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(u, { u = it }, label = { Text("U, кВ") }, keyboardOptions = kb, singleLine = true, modifier = Modifier.weight(1f).testTag("fU"))
            OutlinedTextField(i, { i = it }, label = { Text("I, А") }, keyboardOptions = kb, singleLine = true, modifier = Modifier.weight(1f).testTag("fI"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(t, { t = it }, label = { Text("T, °C") }, keyboardOptions = kb, singleLine = true, modifier = Modifier.weight(1f).testTag("fT"))
            OutlinedTextField(p, { p = it }, label = { Text("P, МВт") }, keyboardOptions = kb, singleLine = true, modifier = Modifier.weight(1f).testTag("fP"))
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.testTag("formError"))
        Button({
            val st = StationCatalog.byName(station)!!
            val nums = listOf(u, i, t, p).map { it.replace(',', '.').toDoubleOrNull() }
            if (nums.any { it == null }) { error = "Заповніть усі поля числами"; return@Button }
            val m = Measurement(vm.nextId(), LocalDateTime.now().withSecond(0).withNano(0), station, st.voltageClass, nums[0]!!, nums[1]!!, nums[2]!!, nums[3]!!)
            val err = vm.add(m)
            error = err ?: ""
            if (err == null) { u = ""; i = ""; t = ""; p = "" }
        }, modifier = Modifier.testTag("btnAdd")) { Text("Зберегти запис") }
    }
}

/** Рядок вимірювання: колір індикатора відповідає стану. */
@Composable
private fun MeasurementRow(m: Measurement, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(StatusColors.of(m.status), CircleShape))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("${m.station} · ${m.voltageClass} кВ", fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(
                "${m.time.toString().replace('T', ' ')}  U=${f(m.voltageKv)} кВ  I=${f(m.currentA)} А  T=${f(m.tempC)} °C  P=${f(m.loadMw)} МВт",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onDelete) { Icon(Icons.Default.Delete, contentDescription = "Видалити") }
    }
}

private fun f(v: Double) = String.format(Locale.ROOT, "%.1f", v)

/** Стовпчастий графік середнього добового навантаження за відібраний період. */
@Composable
private fun DailyChart(data: List<Pair<LocalDate, Double>>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface
    if (data.isEmpty()) { Text("Немає даних для відображення", fontSize = 12.sp); return }
    Canvas(modifier) {
        val max = data.maxOf { it.second }.coerceAtLeast(1.0).toFloat()
        val bw = size.width / data.size
        data.forEachIndexed { idx, (_, v) ->
            val h = (v.toFloat() / max) * (size.height - 6.dp.toPx())
            drawRect(color, Offset(idx * bw + bw * 0.15f, size.height - h), Size(bw * 0.7f, h))
        }
        drawLine(textColor.copy(alpha = 0.4f), Offset(0f, size.height), Offset(size.width, size.height), 1f)
    }
}
