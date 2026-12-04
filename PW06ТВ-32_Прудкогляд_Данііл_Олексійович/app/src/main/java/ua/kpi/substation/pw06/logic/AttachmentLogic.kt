package ua.kpi.substation.pw06.logic

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

/** Тип вкладення об'єкта підстанції. */
enum class AttachKind(val title: String) { PHOTO("Фото"), DOC("Документ") }

/** Запис індексу: файл у приватному сховищі, прив'язаний до підстанції. */
data class Attachment(
    val id: Long,
    val station: String,
    val title: String,        // відображувана назва (можна редагувати)
    val fileName: String,     // фактичне ім'я файлу у сховищі (стабільне)
    val kind: AttachKind,
    val addedMillis: Long,
    val sizeBytes: Long,
)

enum class AttachSort(val title: String) { DATE("За датою"), TYPE("За типом"), NAME("За назвою") }

object AttachmentLogic {
    /** Прибирає з імені небезпечні для файлової системи символи, обрізає довжину. */
    fun sanitize(name: String): String =
        name.trim().replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").take(60).ifBlank { "без_назви" }

    /**
     * Коефіцієнт зменшення для BitmapFactory.inSampleSize (степінь двійки):
     * зображення зменшується доти, поки обидві сторони залишаються ≥ потрібних.
     */
    fun inSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var s = 1
        if (width <= 0 || height <= 0 || reqWidth <= 0 || reqHeight <= 0) return s
        while (width / (s * 2) >= reqWidth && height / (s * 2) >= reqHeight) s *= 2
        return s
    }

    /** Фільтр за підстанцією/типом ("усі" = null) та сортування (новіші першими для DATE). */
    fun apply(all: List<Attachment>, station: String?, kind: AttachKind?, sort: AttachSort): List<Attachment> {
        val f = all.filter { (station == null || it.station == station) && (kind == null || it.kind == kind) }
        return when (sort) {
            AttachSort.DATE -> f.sortedByDescending { it.addedMillis }
            AttachSort.TYPE -> f.sortedWith(compareBy<Attachment> { it.kind }.thenByDescending { it.addedMillis })
            AttachSort.NAME -> f.sortedBy { it.title.lowercase() }
        }
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes Б"
        bytes < 1024 * 1024 -> "%.1f КБ".format(java.util.Locale.ROOT, bytes / 1024.0)
        else -> "%.1f МБ".format(java.util.Locale.ROOT, bytes / 1048576.0)
    }
}

/**
 * Сховище вкладень: файли лежать у каталозі [dir], метадані — у index.json.
 * Усі зміни одразу записуються в індекс, тому стан переживає перезапуск застосунку.
 */
class AttachmentStore(private val dir: File) {
    private val index get() = File(dir, "index.json")

    fun fileOf(a: Attachment) = File(dir, a.fileName)

    fun list(): List<Attachment> {
        if (!index.exists()) return emptyList()
        return try {
            val arr = JSONArray(index.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Attachment(o.getLong("id"), o.getString("station"), o.getString("title"), o.getString("fileName"),
                    AttachKind.valueOf(o.getString("kind")), o.getLong("added"), o.getLong("size"))
            }.filter { File(dir, it.fileName).exists() }   // відсутні файли ігноруємо
        } catch (e: Exception) { emptyList() }
    }

    private fun save(items: List<Attachment>) {
        dir.mkdirs()
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("station", it.station).put("title", it.title)
                .put("fileName", it.fileName).put("kind", it.kind.name).put("added", it.addedMillis).put("size", it.sizeBytes))
        }
        index.writeText(arr.toString())
    }

    /** Копіює вміст із [source] у приватний файл і додає запис до індексу. */
    fun add(station: String, title: String, kind: AttachKind, ext: String, source: InputStream, nowMillis: Long): Attachment {
        dir.mkdirs()
        val items = list()
        val id = (items.maxOfOrNull { it.id } ?: 0L) + 1
        val fileName = "att_${id}_${nowMillis}.${ext.ifBlank { "bin" }}"
        val file = File(dir, fileName)
        source.use { input -> file.outputStream().use { input.copyTo(it) } }
        val a = Attachment(id, station, AttachmentLogic.sanitize(title), fileName, kind, nowMillis, file.length())
        save(items + a)
        return a
    }

    /** Реєструє вже існуючий файл (наприклад, знімок камери або згенерований PDF). */
    fun register(station: String, title: String, kind: AttachKind, file: File, nowMillis: Long): Attachment {
        val items = list()
        val id = (items.maxOfOrNull { it.id } ?: 0L) + 1
        val a = Attachment(id, station, AttachmentLogic.sanitize(title), file.name, kind, nowMillis, file.length())
        save(items + a)
        return a
    }

    fun rename(id: Long, newTitle: String) =
        save(list().map { if (it.id == id) it.copy(title = AttachmentLogic.sanitize(newTitle)) else it })

    fun delete(id: Long) {
        val items = list()
        items.firstOrNull { it.id == id }?.let { File(dir, it.fileName).delete() }
        save(items.filter { it.id != id })
    }
}
