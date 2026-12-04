package ua.kpi.substation.pw06.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import ua.kpi.substation.pw06.logic.ReportLogic
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Стан генерації PDF. */
data class ReportUi(
    val busy: Boolean = false,
    val file: File? = null,
    val pages: Int = 0,
    val error: String? = null,
    val history: List<File> = emptyList(),
)

/** ViewModel звітів (ПЗ 24): генерація PdfDocument у фоновому потоці та список раніше створених файлів. */
class ReportViewModel(app: Application) : AndroidViewModel(app) {
    private val dir = File(app.filesDir, "reports")
    private val _ui = MutableStateFlow(ReportUi(history = listFiles()))
    val ui: StateFlow<ReportUi> = _ui

    private fun listFiles() = (dir.listFiles { f -> f.extension == "pdf" } ?: emptyArray()).sortedByDescending { it.lastModified() }

    fun generate(input: ReportInput) {
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true, error = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = LocalDateTime.now()
                val file = File(dir, ReportLogic.fileName(now.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))))
                val pages = PdfReportWriter.write(file, input.copy(generated = now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))))
                _ui.value = ReportUi(false, file, pages, null, listFiles())
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(busy = false, error = "Не вдалося створити PDF: ${e.message}")
            }
        }
    }

    fun select(f: File) { _ui.value = _ui.value.copy(file = f, pages = pageCount(f)) }

    private fun pageCount(f: File): Int = try {
        android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            android.graphics.pdf.PdfRenderer(fd).use { it.pageCount }
        }
    } catch (e: Exception) { 0 }
}
