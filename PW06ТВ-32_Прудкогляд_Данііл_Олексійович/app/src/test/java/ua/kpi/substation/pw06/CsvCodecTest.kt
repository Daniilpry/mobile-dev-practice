package ua.kpi.substation.pw06

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.pw06.TestData.m
import ua.kpi.substation.pw06.logic.CsvCodec

/** Тести власного парсера CSV: поля в лапках, помилкові рядки, заголовок, кругова перевірка. */
class CsvCodecTest {
    @Test fun `parseLine розбиває прості поля`() =
        assertEquals(listOf("a", "b", "c"), CsvCodec.parseLine("a,b,c"))

    @Test fun `parseLine зберігає коми в лапках`() =
        assertEquals(listOf("ПС, Північна", "10"), CsvCodec.parseLine("\"ПС, Північна\",10"))

    @Test fun `parseLine розкриває подвоєні лапки`() =
        assertEquals(listOf("say \"hi\"", "x"), CsvCodec.parseLine("\"say \"\"hi\"\"\",x"))

    @Test fun `parseLine зберігає порожні поля`() =
        assertEquals(listOf("", "", ""), CsvCodec.parseLine(",,"))

    @Test(expected = IllegalArgumentException::class)
    fun `parseLine кидає виняток при незакритих лапках`() { CsvCodec.parseLine("\"abc,1") }

    @Test fun `escape додає лапки лише за потреби`() {
        assertEquals("abc", CsvCodec.escape("abc"))
        assertEquals("\"a,b\"", CsvCodec.escape("a,b"))
        assertEquals("\"q\"\"q\"", CsvCodec.escape("q\"q"))
    }

    @Test fun `кругова перевірка encode-decode`() {
        val items = TestData.sample + m(9, station = "ПС, \"Тест\"")
        val r = CsvCodec.decode(CsvCodec.encode(items))
        assertTrue(r.errors.toString(), r.ok)
        assertEquals(items, r.items)
    }

    @Test fun `decode відхиляє невірний заголовок`() {
        val r = CsvCodec.decode("a,b,c\n1,2,3")
        assertTrue(r.items.isEmpty()); assertFalse(r.ok)
    }

    @Test fun `decode відхиляє порожній файл`() {
        assertFalse(CsvCodec.decode("").ok)
        assertFalse(CsvCodec.decode("\n\n").ok)
    }

    @Test fun `decode пропускає помилкові рядки та повідомляє їх номери`() {
        val good = CsvCodec.encode(TestData.sample)
        val text = good + "5,2025-03-10T10:00,ПС,110,abc,1,1,1\n" +   // не число
            "6,не-дата,ПС,110,1,1,1,1\n" +                              // дата
            "7,2025-03-10T10:00,ПС,110\n"                               // мало полів
        val r = CsvCodec.decode(text)
        assertEquals(4, r.items.size)
        assertEquals(3, r.errors.size)
        assertTrue(r.errors[0].startsWith("рядок 6"))
    }

    @Test fun `decode відхиляє значення поза фізичним діапазоном`() {
        val r = CsvCodec.decode(CsvCodec.HEADER.joinToString(",") + "\n1,2025-03-10T10:00,ПС,110,5000,1,1,1\n")
        assertEquals(0, r.items.size); assertEquals(1, r.errors.size)
    }

    @Test fun `decode терпимий до порожніх рядків і пробілів у числах`() {
        val r = CsvCodec.decode(CsvCodec.HEADER.joinToString(",") + "\n\n1,2025-03-10T10:00,ПС,110, 110.5 ,100,50,5\n\n")
        assertTrue(r.ok); assertEquals(110.5, r.items.single().voltageKv, 1e-9)
    }
}
