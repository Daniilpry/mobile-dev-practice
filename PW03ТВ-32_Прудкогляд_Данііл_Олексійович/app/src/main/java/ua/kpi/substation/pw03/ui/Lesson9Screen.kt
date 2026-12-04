package ua.kpi.substation.pw03.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw03.domain.Origin
import ua.kpi.substation.pw03.domain.Substation

/**
 * ПЗ 9. Екран показує роботу Repository над двома джерелами: записи сервера (кеш) та записи,
 * доданi оператором локально. UI підписаний на StateFlow ViewModel і оновлюється автоматично
 * після будь-якої операції CRUD; пошук і агрегована статистика теж реактивні.
 */
@Composable
fun Lesson9Screen(vm: RepositoryViewModel) {
    val list by vm.items.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showForm by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Substation?>(null) }

    // Одноразові повідомлення ViewModel показуємо у Snackbar.
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0)) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp)) {
            item { ScreenTitle("ПЗ 9", "Repository та Data Source") }
            // Агрегація: сумарне/середнє навантаження та кількість перевантажених.
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Усього: ${stats.count} · сумарне навантаження %.1f МВт".format(stats.totalLoadMw))
                        Text("Середнє завантаження: %.0f %% · перевантажених: ${stats.overloaded}".format(stats.avgLoadPercent))
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = query, onValueChange = { vm.query.value = it }, singleLine = true,
                        label = { Text("Пошук за назвою") }, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.refresh() }, enabled = !loading) { Icon(Icons.Default.Refresh, "Оновити з сервера") }
                    IconButton(onClick = { showForm = !showForm }) { Icon(Icons.Default.Add, "Додати") }
                }
            }
            if (loading) item { LoadingBox("Синхронізація з сервером…") }
            if (showForm) item { AddForm(onAdd = { n, v, l, c -> vm.add(n, v, l, c).also { if (it == null) showForm = false } }) }
            items(list, key = { it.id }) { s ->
                SubstationCard(s) {
                    IconButton(onClick = { editing = s }) { Icon(Icons.Default.Edit, "Змінити навантаження") }
                    // Видалення доступне лише для локальних записів (правило в Repository).
                    if (s.origin == Origin.LOCAL) IconButton(onClick = { vm.delete(s.id) }) { Icon(Icons.Default.Delete, "Видалити") }
                }
            }
        }
    }
    editing?.let { s -> EditLoadDialog(s, onDismiss = { editing = null }, onSave = { vm.updateLoad(s.id, it).also { e -> if (e == null) editing = null } }) }
}

/** Форма додавання з відображенням помилки валідації, повернутої Repository. */
@Composable
private fun AddForm(onAdd: (String, String, String, String) -> String?) {
    var name by rememberSaveable { mutableStateOf("") }
    var kv by rememberSaveable { mutableStateOf("") }
    var load by rememberSaveable { mutableStateOf("") }
    var cap by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Назва") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(kv, { kv = it }, label = { Text("кВ") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                OutlinedTextField(load, { load = it }, label = { Text("Навант., МВт") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                OutlinedTextField(cap, { cap = it }, label = { Text("Потужн., МВт") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { error = onAdd(name, kv, load, cap) }) { Text("Додати підстанцію") }
        }
    }
}

@Composable
private fun EditLoadDialog(s: Substation, onDismiss: () -> Unit, onSave: (String) -> String?) {
    var value by remember { mutableStateOf(s.loadMw.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(s.name) },
        text = {
            OutlinedTextField(value, { value = it }, label = { Text("Навантаження, МВт") }, singleLine = true, isError = error != null,
                supportingText = { error?.let { Text(it) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        },
        confirmButton = { TextButton(onClick = { error = onSave(value) }) { Text("Зберегти") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати") } })
}
