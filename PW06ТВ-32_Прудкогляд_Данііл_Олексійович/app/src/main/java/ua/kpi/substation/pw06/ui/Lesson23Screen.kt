@file:OptIn(ExperimentalLayoutApi::class)

package ua.kpi.substation.pw06.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.kpi.substation.pw06.data.AttachmentsViewModel
import ua.kpi.substation.pw06.data.BitmapLoader
import ua.kpi.substation.pw06.logic.AttachKind
import ua.kpi.substation.pw06.logic.Attachment
import ua.kpi.substation.pw06.logic.AttachmentLogic
import ua.kpi.substation.pw06.logic.AttachSort
import ua.kpi.substation.pw06.logic.StationCatalog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** URI файлу вкладення через FileProvider (прямий file:// доступ для інших застосунків заборонено). */
fun fileUri(ctx: android.content.Context, file: File) =
    FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)

/**
 * ПЗ 23. Фото та документи об'єктів підстанції:
 *  - PickVisualMedia — вибір фото з галереї (без дозволів), TakePicture + FileProvider — камера;
 *  - OpenDocument — вибір документа (PDF/DOCX/TXT); файли копіюються у приватне сховище;
 *  - прив'язка до підстанції, перейменування, видалення, сортування за датою/типом/назвою, фільтри;
 *  - мініатюри декодуються зі стисненням (inSampleSize), PDF показується через PdfRenderer.
 */
@Composable
fun Lesson23Screen(vm: AttachmentsViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val items by vm.visible.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val target by vm.target.collectAsStateWithLifecycle()
    val stationFilter by vm.station.collectAsStateWithLifecycle()
    val kindFilter by vm.kind.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Attachment?>(null) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    // Файл, у який зараз знімає камера (зберігається між поворотом екрана).
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.addFromUri(uri, AttachKind.PHOTO)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraPath?.let { File(it) }
        if (f != null) { if (ok) vm.registerCameraFile(f) else { f.delete(); vm.message.value = "Знімок скасовано" } }
        cameraPath = null
    }
    val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addFromUri(uri, AttachKind.DOC)
    }

    LessonScaffold("ПЗ 23 · Фото та документи", onBack) {
        LazyColumn(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Об'єкт:", fontSize = 13.sp)
                        Box {
                            OutlinedButton({ menu = true }, modifier = Modifier.testTag("targetPick")) { Text(target, fontSize = 13.sp) }
                            DropdownMenu(menu, { menu = false }) {
                                StationCatalog.all.forEach { s -> DropdownMenuItem(text = { Text(s.name) }, onClick = { vm.target.value = s.name; menu = false }) }
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button({ pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.testTag("btnGallery")) { Text("Фото з галереї") }
                        Button({
                            val f = vm.newCameraFile(); cameraPath = f.path
                            try { takePhoto.launch(fileUri(ctx, f)) } catch (e: ActivityNotFoundException) { vm.message.value = "Камера недоступна на пристрої" }
                        }, modifier = Modifier.testTag("btnCamera")) { Text("Зробити фото") }
                        Button({ pickDoc.launch(arrayOf("application/pdf", "text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword")) },
                            modifier = Modifier.testTag("btnDoc")) { Text("Додати документ") }
                    }
                    if (message.isNotBlank()) Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("attMessage"))
                    Text("Фільтр і сортування", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(kindFilter == null, { vm.kind.value = null }, label = { Text("Усі типи") })
                        AttachKind.entries.forEach { k -> FilterChip(kindFilter == k, { vm.kind.value = k }, label = { Text(k.title) }) }
                        FilterChip(stationFilter != null, { vm.station.value = if (stationFilter == null) target else null },
                            label = { Text(if (stationFilter != null) "Лише: ${stationFilter}" else "Лише обраний об'єкт") })
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AttachSort.entries.forEach { s -> FilterChip(sort == s, { vm.sort.value = s }, label = { Text(s.title) }, modifier = Modifier.testTag("sort_${s.name}")) }
                    }
                    Text("Файлів: ${items.size} із ${total.size}", fontSize = 12.sp, modifier = Modifier.testTag("attCount"))
                }
            }
            if (items.isEmpty()) item {
                Text("Вкладень поки немає. Додайте фото або документ.", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(items, key = { it.id }) { a ->
                AttachmentRow(a, vm.store.fileOf(a),
                    onOpen = { viewing = a }, onRename = { renaming = a }, onDelete = { vm.delete(a.id) })
            }
        }
    }

    renaming?.let { a ->
        var text by remember(a.id) { mutableStateOf(a.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Перейменувати") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.testTag("renameField")) },
            confirmButton = { TextButton({ vm.rename(a.id, text); renaming = null }, modifier = Modifier.testTag("renameOk")) { Text("Зберегти") } },
            dismissButton = { TextButton({ renaming = null }) { Text("Скасувати") } },
        )
    }
    viewing?.let { a ->
        val file = vm.store.fileOf(a)
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text(a.title, maxLines = 1) },
            text = {
                val bmp by produceState<Bitmap?>(null, a.id) {
                    value = withContext(Dispatchers.IO) {
                        if (file.extension.equals("pdf", true)) BitmapLoader.renderPdfFirstPage(file, 800) else BitmapLoader.decodeSampled(file, 1000, 1000)
                    }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    bmp?.let { Image(it.asImageBitmap(), a.title, Modifier.fillMaxWidth()) }
                        ?: Text("Попередній перегляд недоступний для цього типу файлу (${file.extension}). Відкрийте у зовнішньому застосунку.")
                    Text("${a.station} · ${AttachmentLogic.formatSize(a.sizeBytes)}", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton({
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(fileUri(ctx, file), mimeFor(file))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    } catch (e: ActivityNotFoundException) { vm.message.value = "Немає застосунку для відкриття .${file.extension}" }
                }) { Text("Відкрити у…") }
            },
            dismissButton = { TextButton({ viewing = null }, modifier = Modifier.testTag("viewClose")) { Text("Закрити") } },
        )
    }
}

private fun mimeFor(f: File) = when (f.extension.lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "pdf" -> "application/pdf"; "txt" -> "text/plain"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"; else -> "*/*"
}

@Composable
private fun AttachmentRow(a: Attachment, file: File, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    // Мініатюра декодується у фоні зі стисненням до ~160 px; для документів — значок типу.
    val thumb by produceState<Bitmap?>(null, a.id) {
        value = if (a.kind == AttachKind.PHOTO) withContext(Dispatchers.IO) { BitmapLoader.decodeSampled(file, 160, 160) } else null
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onOpen).padding(8.dp).testTag("att_${a.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            val t = thumb
            if (t != null) Image(t.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(file.extension.uppercase().ifBlank { "DOC" }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(a.title, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
            Text("${a.kind.title} · ${a.station}", fontSize = 12.sp)
            Text("${SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.ROOT).format(Date(a.addedMillis))} · ${AttachmentLogic.formatSize(a.sizeBytes)}",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column {
            TextButton(onRename, modifier = Modifier.testTag("rename_${a.id}")) { Text("Змінити", fontSize = 12.sp) }
            TextButton(onDelete) { Text("Видалити", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
        }
    }
}
