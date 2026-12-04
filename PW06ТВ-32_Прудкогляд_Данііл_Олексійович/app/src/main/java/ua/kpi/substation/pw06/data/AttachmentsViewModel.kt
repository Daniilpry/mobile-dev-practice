package ua.kpi.substation.pw06.data

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.substation.pw06.logic.AttachKind
import ua.kpi.substation.pw06.logic.Attachment
import ua.kpi.substation.pw06.logic.AttachmentLogic
import ua.kpi.substation.pw06.logic.AttachmentStore
import ua.kpi.substation.pw06.logic.AttachSort
import ua.kpi.substation.pw06.logic.StationCatalog
import java.io.File

/** ViewModel фото та документів підстанцій (ПЗ 23, також приймає згенеровані PDF-звіти з ПЗ 24). */
class AttachmentsViewModel(app: Application) : AndroidViewModel(app) {
    val dir = File(app.filesDir, "attachments")
    val store = AttachmentStore(dir)

    private val _items = MutableStateFlow<List<Attachment>>(emptyList())
    val station = MutableStateFlow<String?>(null)        // фільтр за підстанцією
    val kind = MutableStateFlow<AttachKind?>(null)       // фільтр за типом
    val sort = MutableStateFlow(AttachSort.DATE)
    /** Підстанція, до якої прив'язуються нові вкладення. */
    val target = MutableStateFlow(StationCatalog.all.first().name)
    val message = MutableStateFlow("")

    val visible: StateFlow<List<Attachment>> =
        combine(_items, station, kind, sort) { a, s, k, so -> AttachmentLogic.apply(a, s, k, so) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val total: StateFlow<List<Attachment>> = _items

    init { refresh() }

    fun refresh() { viewModelScope.launch(Dispatchers.IO) { _items.value = store.list() } }

    private fun displayName(uri: Uri): String? =
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && i >= 0) c.getString(i) else null
        }

    /** Копіює файл, вибраний у системному пікері, у приватне сховище й прив'язує до підстанції. */
    fun addFromUri(uri: Uri, kind: AttachKind) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cr = getApplication<Application>().contentResolver
                val name = displayName(uri) ?: "${kind.title}_${System.currentTimeMillis()}"
                val ext = name.substringAfterLast('.', MimeTypeMap.getSingleton().getExtensionFromMimeType(cr.getType(uri)) ?: "")
                val input = cr.openInputStream(uri) ?: throw java.io.IOException("не вдалося відкрити файл")
                store.add(target.value, name.substringBeforeLast('.'), kind, ext, input, System.currentTimeMillis())
                _items.value = store.list()
                message.value = "Додано до ${target.value}: $name"
            } catch (e: Exception) { message.value = "Не вдалося додати файл: ${e.message}" }
        }
    }

    /** Копіює існуючий файл (наприклад, PDF-звіт з ПЗ 24) у сховище вкладень як документ. */
    fun addFile(f: File, kind: AttachKind) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                store.add(target.value, f.nameWithoutExtension, kind, f.extension, f.inputStream(), System.currentTimeMillis())
                _items.value = store.list()
                message.value = "Звіт ${f.name} додано до ${target.value}"
            } catch (e: Exception) { message.value = "Не вдалося додати: ${e.message}" }
        }
    }

    /** Файл, у який камера запише знімок (каталог доступний FileProvider). */
    fun newCameraFile(): File { dir.mkdirs(); return File(dir, "cam_${System.currentTimeMillis()}.jpg") }

    fun registerCameraFile(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (file.exists() && file.length() > 0) {
                store.register(target.value, "Знімок ${java.text.SimpleDateFormat("dd.MM HH.mm", java.util.Locale.ROOT).format(java.util.Date())}",
                    AttachKind.PHOTO, file, System.currentTimeMillis())
                _items.value = store.list()
                message.value = "Фото з камери збережено (${AttachmentLogic.formatSize(file.length())})"
            } else { file.delete(); message.value = "Знімок скасовано" }
        }
    }

    fun rename(id: Long, title: String) { viewModelScope.launch(Dispatchers.IO) { store.rename(id, title); _items.value = store.list() } }
    fun delete(id: Long) { viewModelScope.launch(Dispatchers.IO) { store.delete(id); _items.value = store.list() } }
}
