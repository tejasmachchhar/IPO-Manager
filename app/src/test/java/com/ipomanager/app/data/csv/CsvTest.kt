package com.ipomanager.app.data.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTest {

    @Test
    fun parseHandlesQuotesCommasNewlinesAndCrlf() {
        val text = "\uFEFFcode,name,remarks\r\nIPO0001,\"Alpha, Ltd\",\"say \"\"hi\"\"\"\r\nIPO0002,\"Line1\nLine2\",plain\r\n\r\n"
        val rows = Csv.parse(text)
        assertEquals(3, rows.size)
        assertEquals(listOf("code", "name", "remarks"), rows[0])
        assertEquals(listOf("IPO0001", "Alpha, Ltd", "say \"hi\""), rows[1])
        assertEquals(listOf("IPO0002", "Line1\nLine2", "plain"), rows[2])
    }

    @Test
    fun escapeAndSerializeRoundTrip() {
        val headers = listOf("a", "b", "c")
        val data = listOf(
            listOf("plain", "with,comma", "with \"quote\""),
            listOf("line\nbreak", "", null),
            listOf("₹1,23,456.78", " trailing ", "x"),
        )
        val encoded = Csv.serialize(headers, data)
        assertEquals("a,b,c\r\n", encoded.lineSequence().first() + "\r\n")
        assertTrue(encoded.contains("\"with,comma\""))
        assertTrue(encoded.contains("\"with \"\"quote\"\"\""))
        val parsed = Csv.parse(encoded)
        assertEquals(4, parsed.size)
        assertEquals(listOf("plain", "with,comma", "with \"quote\""), parsed[1])
        assertEquals(listOf("line\nbreak", "", ""), parsed[2])
        assertEquals(listOf("₹1,23,456.78", " trailing ", "x"), parsed[3])
    }

    @Test
    fun headerMapNormalisesHeadersAndPadsShortRows() {
        val map = Csv.headerMap(listOf(" Code ", "NAME", "Remarks"), listOf("IPO0001", "Alpha"))
        assertEquals("IPO0001", map["code"])
        assertEquals("Alpha", map["name"])
        assertEquals("", map["remarks"])
    }

    @Test
    fun emptyAndBlankInputProduceNoRows() {
        assertTrue(Csv.parse("").isEmpty())
        assertTrue(Csv.parse("\r\n\r\n").isEmpty())
        assertEquals("", Csv.escape(null))
        assertFalse(Csv.escape("abc").contains("\""))
    }

    @Test
    fun everyImportDatasetHasUniqueHeadersAndRequiredCodeField() {
        for (ds in ImportDataset.entries) {
            assertTrue("${ds.name} must have a code column", "code" in ds.headers)
            assertEquals("${ds.name} duplicate headers", ds.headers.size, ds.headers.distinct().size)
            val csv = Csv.serialize(ds.headers, listOf(ds.headers.map { "" }))
            val header = Csv.parse(csv).first()
            assertEquals(ds.headers, header)
        }
    }
}
