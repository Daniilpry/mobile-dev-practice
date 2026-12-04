@file:OptIn(ExperimentalLayoutApi::class)

package ua.kpi.substation.pw06.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.kpi.substation.pw06.data.AttachmentsViewModel
import ua.kpi.substation.pw06.data.BitmapLoader
import ua.kpi.substation.pw06.data.MeasurementsViewModel
import ua.kpi.substation.pw06.data.ReportInput
import ua.kpi.substation.pw06.data.ReportViewModel
import ua.kpi.substation.pw06.logic.AttachKind
import ua.kpi.substation.pw06.logic.AttachmentLogic
import ua.kpi.substation.pw06.logic.ReportLogic

/**
 * ПЗ 24. Генерація PDF-звіту про стан мережі: користувач вводить автора та коментар, обирає розділи
 * (графік, таблиця); звіт будується PdfDocument у фоні, зберігається у filesDir/reports,
 * показується першою сторінкою (PdfRenderer) і може бути відкритий/надісланий через FileProvider.
 */
@Composable
fun Lesson24Screen(reports: ReportViewModel, data: MeasurementsViewModel, attachments: AttachmentsViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ui by reports.ui.collectAsStateWithLifecycle()
    val visible by data.visible.collectAsStateWithLifecycle()
    var author by rememberSaveable { mutableStateOf("Прудкогляд Д. О.") }
    var comment by rememberSaveable { mutableStateOf("Огляд проведено за регламентом. Рекомендовано контроль температури Т-1.") }
    var chart by rememberSaveable { mutableStateOf(true) }
    var table by rememberSaveable { mutableStateOf(true) }
    var info by rememberSaveable { mutableStateOf("") }

    LessonScaffold("ПЗ 24 · PDF-звіт", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionCard("Параметри звіту") {
                val s = ReportLogic.summarize(visible)
                Text("Джерело: ${visible.size} вимірювань (з урахуванням відбору в ПЗ 22). ${ReportLogic.verdict(s)}", fontSize = 12.sp)
                OutlinedTextField(author, { author = it }, label = { Text("Автор") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("author"))
                OutlinedTextField(comment, { comment = it }, label = { Text("Коментар оператора") }, minLines = 2, modifier = Modifier.fillMaxWidth().testTag("comment"))
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(chart, { chart = it }); Text("  Графік навантаження") }
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(table, { table = it }); Text("  Таблиця вимірювань") }
                Button({
                    reports.generate(ReportInput("Звіт про стан мережі", author, comment, "", visible, chart, table))
                }, enabled = !ui.busy && visible.isNotEmpty(), modifier = Modifier.testTag("btnGenerate")) {
                    if (ui.busy) CircularProgressIndicator(Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
                    Text("Сформувати PDF")
                }
                ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
            ui.file?.let { f ->
                SectionCard("Результат") {
                    Text("${f.name}", fontWeight = FontWeight.Medium, modifier = Modifier.testTag("pdfName"))
                    Text("Розмір: ${AttachmentLogic.formatSize(f.length())} · сторінок: ${ui.pages}", fontSize = 12.sp, modifier = Modifier.testTag("pdfInfo"))
                    val page by produceState<Bitmap?>(null, f.path, f.length()) {
                        value = withContext(Dispatchers.IO) { BitmapLoader.renderPdfFirstPage(f, 700) }
                    }
                    page?.let { Image(it.asImageBitmap(), "Перша сторінка звіту", Modifier.fillMaxWidth()) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton({
                            try { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(fileUri(ctx, f), "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                            catch (e: ActivityNotFoundException) { info = "Немає PDF-переглядача на пристрої" }
                        }, modifier = Modifier.testTag("btnOpenPdf")) { Text("Відкрити") }
                        OutlinedButton({
                            val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, fileUri(ctx, f))
                                .putExtra(Intent.EXTRA_SUBJECT, "Звіт про стан мережі").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            ctx.startActivity(Intent.createChooser(send, "Поділитися звітом"))
                        }, modifier = Modifier.testTag("btnShare")) { Text("Поділитися") }
                        OutlinedButton({
                            attachments.addFile(f, AttachKind.DOC); info = "Звіт додано до документів об'єкта (ПЗ 23)"
                        }, modifier = Modifier.testTag("btnToDocs")) { Text("До документів") }
                    }
                    if (info.isNotBlank()) Text(info, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (ui.history.isNotEmpty()) SectionCard("Раніше створені звіти (${ui.history.size})") {
                ui.history.take(5).forEach { h ->
                    TextButton({ reports.select(h) }) { Text("${h.name} · ${AttachmentLogic.formatSize(h.length())}", fontSize = 12.sp) }
                }
            }
        }
    }
}
