package ua.kpi.substation.pw06

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.pw06.logic.JsonCodec

/** Тести серіалізації JSON (org.json): структура, кругова перевірка, некоректні дані. */
class JsonCodecTest {
    @Test fun `encode містить метадані та масив`() {
        val json = JsonCodec.encode(TestData.sample)
        assertTrue(json.contains("\"format\": \"substation-measurements\""))
        assertTrue(json.contains("\"count\": 4"))
        assertTrue(json.contains("\"status\": \"ALARM\""))
    }

    @Test fun `кругова перевірка encode-decode`() {
        val r = JsonCodec.decode(JsonCodec.encode(TestData.sample))
        assertTrue(r.errors.toString(), r.ok)
        assertEquals(TestData.sample, r.items)
    }

    @Test fun `порожній список кодується й читається`() {
        val r = JsonCodec.decode(JsonCodec.encode(emptyList()))
        assertTrue(r.ok); assertTrue(r.items.isEmpty())
    }

    @Test fun `обірваний JSON не кидає виняток`() {
        val r = JsonCodec.decode("{\"format\": \"substation-meas")
        assertFalse(r.ok); assertTrue(r.items.isEmpty())
    }

    @Test fun `чужий формат відхиляється`() = assertFalse(JsonCodec.decode("{\"x\":1}").ok)

    @Test fun `відсутній масив measurements`() =
        assertFalse(JsonCodec.decode("{\"format\":\"substation-measurements\"}").ok)

    @Test fun `помилковий елемент пропускається, інші читаються`() {
        val text = """{"format":"substation-measurements","measurements":[
            {"id":1,"time":"2025-03-10T10:00","station":"ПС","voltageClass":110,"voltageKv":110,"currentA":100,"tempC":50,"loadMw":5},
            {"id":2,"time":"2025-03-10T10:00","station":"ПС","voltageClass":110,"voltageKv":"abc","currentA":100,"tempC":50,"loadMw":5},
            {"id":3,"time":"2025-03-10T10:00","station":"ПС","voltageClass":110}]}"""
        val r = JsonCodec.decode(text)
        assertEquals(1, r.items.size); assertEquals(2, r.errors.size)
    }
}
