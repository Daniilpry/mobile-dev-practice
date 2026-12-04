package ua.kpi.substation.pw03.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw03.data.mock.FailureMode
import ua.kpi.substation.pw03.domain.UiState

/**
 * ПЗ 12. Обробка помилок мережевих запитів. Режим збою мок-сервера перемикається чіпами;
 * UI відображає стани Loading / Success / Error, номер спроби при автоповторі, кешовані дані,
 * Snackbar із повідомленням, діалог для 401 та журнал помилок.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Lesson12Screen(vm: ErrorHandlingViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val auto by vm.autoRetry.collectAsStateWithLifecycle()
    val log by vm.errorLog.collectAsStateWithLifecycle()
    val authDialog by vm.showAuthDialog.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    // Snackbar з кнопкою «Повторити»: ViewModel лише емітить текст, UI вирішує, як його показати.
    LaunchedEffect(Unit) {
        vm.snack.collect {
            if (snackbar.showSnackbar(it, actionLabel = "Повторити", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) vm.load()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0)) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp)) {
            item { ScreenTitle("ПЗ 12", "Обробка помилок мережі") }
            item { Text("Режим збою мок-сервера:", style = MaterialTheme.typography.labelLarge) }
            item {
                // Чіпи у кілька рядків: FlowRow (експериментальний) замінено двома Row.
                val all = FailureMode.entries
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(all.take(4), all.drop(4)).forEach { rowModes ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowModes.forEach { m ->
                                FilterChip(selected = mode == m, onClick = { vm.setMode(m) }, label = { Text(m.title, fontSize = 12.sp) })
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(auto, vm::setAutoRetry); Text("Автоповтор (3 спроби)")
                    Spacer(Modifier.weight(1f))
                    Button(onClick = vm::load) { Text("Запит") }
                }
            }
            item {
                when (val st = ui.state) {
                    null -> Text("Оберіть режим і натисніть «Запит».", style = MaterialTheme.typography.bodySmall)
                    UiState.Loading -> LoadingBox(ui.attempt?.let { "Завантаження… спроба ${it.first} з ${it.second}" } ?: "Завантаження…")
                    is UiState.Error -> ErrorCard(st.error, onRetry = vm::load)
                    is UiState.Success -> Text("Успіх: отримано ${st.data.size} підстанцій", fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary)
                }
            }
            if (ui.stale.isNotEmpty()) {
                item { Text("Офлайн-режим: показано кешовані дані (${ui.stale.size})", style = MaterialTheme.typography.labelLarge) }
                items(ui.stale.take(2), key = { it.id }) { SubstationCard(it) }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Журнал помилок (${log.size})", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = vm::clearLog) { Text("Очистити") }
                }
            }
            items(log.take(6)) { e ->
                Text("${e.time}  ${e.error}  ${e.context}", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
        }
    }
    if (authDialog) AlertDialog(onDismissRequest = vm::dismissAuthDialog, title = { Text("Потрібен повторний вхід") },
        text = { Text("Сервер відхилив токен (HTTP 401). Виконайте вхід на вкладці «ПЗ 11».") },
        confirmButton = { TextButton(onClick = vm::dismissAuthDialog) { Text("Зрозуміло") } })
}
