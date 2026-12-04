package ua.kpi.substation.pw06.data

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.substation.pw06.logic.CsvCodec
import ua.kpi.substation.pw06.logic.JsonCodec
import ua.kpi.substation.pw06.logic.Measurement
import ua.kpi.substation.pw06.logic.MeasurementLogic
import ua.kpi.substation.pw06.logic.MeasurementQuery
import ua.kpi.substation.pw06.logic.MeasurementStore
import ua.kpi.substation.pw06.logic.ParseResult
import ua.kpi.substation.pw06.logic.Validation
import java.io.File
import java.time.LocalDateTime

/** Формат файлу з вимірюваннями. */
enum class FileFormat(val title: String, val mime: String, val ext: String) {
    CSV("CSV", "text/csv", "csv"), JSON("JSON", "application/json", "json")
}

/**
 * Спільна ViewModel вимірювань (ПЗ 22 та 24): список у StateFlow, критерії відбору,
 * збереження/читання CSV та JSON у filesDir, імпорт/експорт через SAF.
 */
class MeasurementsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = MeasurementStore(File(app.filesDir, "data"))

    private val _all = MutableStateFlow<List<Measurement>>(emptyList())
    val all: StateFlow<List<Measurement>> = _all
    private val _query = MutableStateFlow(MeasurementQuery())
    val query: StateFlow<MeasurementQuery> = _query
    /** Повідомлення користувачу про результат останньої операції (успіх чи список помилок). */
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message
    /** Фрагмент тексту останнього збереженого/прочитаного файлу — «перегляд результату». */
    private val _preview = MutableStateFlow("")
    val preview: StateFlow<String> = _preview
    private val _format = MutableStateFlow(FileFormat.CSV)
    val format: StateFlow<FileFormat> = _format

    /** Відібрані й відсортовані записи — перераховуються при зміні даних або критеріїв. */
    val visible: StateFlow<List<Measurement>> = combine(_all, _query) { a, q -> MeasurementLogic.apply(a, q) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val r = store.loadCsv()
            if (r.items.isNotEmpty()) {
                _all.value = r.items
                _message.value = "Завантажено ${r.items.size} записів з measurements.csv" + errorsSuffix(r)
            } else {
                // Перший запуск: створюємо демонстраційні дані й зберігаємо їх у обох форматах.
                val seed = MeasurementLogic.sampleData(LocalDateTime.now())
                _all.value = seed
                store.saveCsv(seed); store.saveJson(seed)
                _message.value = "Створено демонстраційні дані (${seed.size} записів)"
            }
            _preview.value = runCatching { store.csvFile.readText().take(900) }.getOrDefault("")
        }
    }

    private fun errorsSuffix(r: ParseResult) = if (r.ok) "" else "\nПропущено помилкових рядків: ${r.errors.size}\n" + r.errors.take(3).joinToString("\n")

    fun setQuery(transform: (MeasurementQuery) -> MeasurementQuery) = _query.update(transform)
    fun setFormat(f: FileFormat) { _format.value = f }

    /** Додає запис із форми (після перевірки) і зберігає обидва файли. Повертає текст помилки або null. */
    fun add(m: Measurement): String? {
        try { Validation.check(m) } catch (e: IllegalArgumentException) { return e.message }
        _all.update { it + m }
        persist("Запис додано")
        return null
    }

    fun nextId(): Long = MeasurementLogic.nextId(_all.value)

    fun delete(id: Long) { _all.update { l -> l.filter { it.id != id } }; persist("Запис видалено") }

    /** Записує поточний список у measurements.csv та measurements.json у фоновому потоці. */
    private fun persist(msg: String) {
        val snapshot = _all.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val f = if (_format.value == FileFormat.CSV) store.saveCsv(snapshot) else store.saveJson(snapshot)
                if (_format.value == FileFormat.CSV) store.saveJson(snapshot) else store.saveCsv(snapshot)
                _preview.value = f.readText().take(900)
                _message.value = "$msg · збережено у ${f.name} (${f.length()} Б)"
            } catch (e: java.io.IOException) {
                _message.value = "Помилка запису: ${e.message}"
            }
        }
    }

    /** Перечитує дані з внутрішнього файлу вибраного формату (замінює список у пам'яті). */
    fun reload(format: FileFormat = _format.value) {
        viewModelScope.launch(Dispatchers.IO) {
            val r = if (format == FileFormat.CSV) store.loadCsv() else store.loadJson()
            if (r.items.isNotEmpty() || r.errors.isEmpty()) _all.value = r.items
            val f = if (format == FileFormat.CSV) store.csvFile else store.jsonFile
            _preview.value = runCatching { f.readText().take(900) }.getOrDefault("")
            _message.value = if (r.items.isNotEmpty()) "Прочитано ${r.items.size} записів з ${f.name}" + errorsSuffix(r)
            else "Не вдалося прочитати: " + r.errors.joinToString("; ")
        }
    }

    /** Експорт у довільний файл, обраний користувачем (SAF CreateDocument). */
    fun exportTo(uri: Uri, format: FileFormat) {
        val data = _all.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val text = if (format == FileFormat.CSV) CsvCodec.encode(data) else JsonCodec.encode(data)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                _message.value = "Експортовано ${data.size} записів (${format.title}) у вибраний файл"
            } catch (e: Exception) { _message.value = "Помилка експорту: ${e.message}" }
        }
    }

    /** Імпорт із файлу, обраного користувачем (SAF OpenDocument); формат визначається за вмістом. */
    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                try {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    if (text.trimStart().startsWith("{")) JsonCodec.decode(text) else CsvCodec.decode(text)
                } catch (e: Exception) { ParseResult(emptyList(), listOf("помилка читання: ${e.message}")) }
            }
            if (r.items.isNotEmpty()) {
                _all.value = r.items
                val tail = if (r.ok) "" else ", пропущено ${r.errors.size} (" + r.errors.first() + ")"
                persist("Імпортовано ${r.items.size} записів$tail")
            } else _message.value = "Імпорт не виконано: " + r.errors.take(3).joinToString("; ")
        }
    }

    /** Відновлює демонстраційний набір (для перевірки після експериментів із файлами). */
    fun resetSample() { _all.value = MeasurementLogic.sampleData(LocalDateTime.now()); persist("Відновлено демонстраційні дані") }
}
