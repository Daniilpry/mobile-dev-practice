package ua.kpi.substation.pw06

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ua.kpi.substation.pw06.logic.AttachKind
import ua.kpi.substation.pw06.logic.Attachment
import ua.kpi.substation.pw06.logic.AttachmentLogic
import ua.kpi.substation.pw06.logic.AttachSort
import ua.kpi.substation.pw06.logic.AttachmentStore
import ua.kpi.substation.pw06.logic.Level
import ua.kpi.substation.pw06.logic.ResourceLogic

class ResourceLogicTest {
    @Test fun `percent з обмеженням`() {
        assertEquals(50, ResourceLogic.percent(50, 100)); assertEquals(0, ResourceLogic.percent(5, 0)); assertEquals(100, ResourceLogic.percent(500, 100))
    }
    @Test fun `рівні заповнення`() {
        assertEquals(Level.OK, ResourceLogic.levelUsed(69)); assertEquals(Level.WARN, ResourceLogic.levelUsed(70)); assertEquals(Level.CRIT, ResourceLogic.levelUsed(90))
    }
    @Test fun `рівні батареї враховують зарядку`() {
        assertEquals(Level.CRIT, ResourceLogic.levelBattery(10, false)); assertEquals(Level.WARN, ResourceLogic.levelBattery(30, false))
        assertEquals(Level.OK, ResourceLogic.levelBattery(5, true)); assertEquals(Level.OK, ResourceLogic.levelBattery(80, false))
    }
    @Test fun `formatBytes вибирає одиницю`() {
        assertEquals("512 Б", ResourceLogic.formatBytes(512)); assertEquals("2 КБ", ResourceLogic.formatBytes(2048))
        assertEquals("5 МБ", ResourceLogic.formatBytes(5L shl 20)); assertEquals("1.5 ГБ", ResourceLogic.formatBytes((1.5 * (1L shl 30)).toLong()))
    }
    @Test fun `cpuPercent нормалізує за ядрами`() {
        assertEquals(25, ResourceLogic.cpuPercent(1000, 1000, 4)); assertEquals(0, ResourceLogic.cpuPercent(10, 0, 4)); assertEquals(100, ResourceLogic.cpuPercent(9999, 100, 1))
    }
    @Test fun `ковзне середнє`() {
        val r = ResourceLogic.movingAverage(listOf(10, 20, 30, 40), 2)
        assertEquals(listOf(10.0, 15.0, 25.0, 35.0), r)
    }
}

class AttachmentLogicTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `sanitize прибирає небезпечні символи`() {
        assertEquals("a_b_c", AttachmentLogic.sanitize("a/b:c")); assertEquals("без_назви", AttachmentLogic.sanitize("   "))
        assertEquals(60, AttachmentLogic.sanitize("x".repeat(200)).length)
    }
    @Test fun `inSampleSize обирає степінь двійки`() {
        assertEquals(1, AttachmentLogic.inSampleSize(100, 100, 200, 200)); assertEquals(4, AttachmentLogic.inSampleSize(4000, 3000, 1000, 700))
        assertEquals(1, AttachmentLogic.inSampleSize(0, 0, 10, 10))
    }
    @Test fun `formatSize`() {
        assertEquals("900 Б", AttachmentLogic.formatSize(900)); assertEquals("1.5 КБ", AttachmentLogic.formatSize(1536)); assertEquals("2.0 МБ", AttachmentLogic.formatSize(2L shl 20))
    }
    private val items = listOf(
        Attachment(1, "A", "Б-фото", "f1", AttachKind.PHOTO, 100, 1), Attachment(2, "B", "А-док", "f2", AttachKind.DOC, 300, 1),
        Attachment(3, "A", "В-фото", "f3", AttachKind.PHOTO, 200, 1),
    )
    @Test fun `фільтри та сортування вкладень`() {
        assertEquals(listOf(2L, 3L, 1L), AttachmentLogic.apply(items, null, null, AttachSort.DATE).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), AttachmentLogic.apply(items, null, null, AttachSort.TYPE).map { it.id })   // спочатку фото (новіші першими), потім документи
        assertEquals(listOf(2L, 1L, 3L), AttachmentLogic.apply(items, null, null, AttachSort.NAME).map { it.id })
        assertEquals(listOf(1L, 3L), AttachmentLogic.apply(items, "A", null, AttachSort.DATE).map { it.id }.sorted())
        assertEquals(listOf(2L), AttachmentLogic.apply(items, null, AttachKind.DOC, AttachSort.DATE).map { it.id })
    }

    @Test fun `сховище вкладень - додавання, перейменування, видалення, індекс`() {
        val store = AttachmentStore(tmp.newFolder("att"))
        val a = store.add("ПС «Дарниця»", "Фото/щита", AttachKind.PHOTO, "jpg", "дані".byteInputStream(), 1000L)
        assertEquals("Фото_щита", a.title); assertTrue(store.fileOf(a).exists())
        store.rename(a.id, "Щит A1")
        assertEquals("Щит A1", AttachmentStore(tmp.root.resolve("att")).list().single().title)   // індекс читається з диска
        store.delete(a.id)
        assertTrue(store.list().isEmpty()); assertTrue(!store.fileOf(a).exists())
    }

    @Test fun `записи з відсутнім файлом ігноруються`() {
        val dir = tmp.newFolder("att2"); val store = AttachmentStore(dir)
        val a = store.add("A", "x", AttachKind.DOC, "pdf", "1".byteInputStream(), 1L)
        store.fileOf(a).delete()
        assertTrue(store.list().isEmpty())
    }
}
