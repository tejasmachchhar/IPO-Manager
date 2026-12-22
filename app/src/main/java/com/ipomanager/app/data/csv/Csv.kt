package com.ipomanager.app.data.csv

/** RFC-4180-style CSV parser/serialiser with UTF-8 friendly output. */
object Csv {
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val s = text.removePrefix("\uFEFF")
        fun endField() {
            row += field.toString()
            field.setLength(0)
        }
        fun endRow() {
            endField()
            if (row.any { it.isNotBlank() } || row.size > 1) rows += row
            row = mutableListOf()
        }
        while (i < s.length) {
            val c = s[i]
            when {
                inQuotes && c == '"' && i + 1 < s.length && s[i + 1] == '"' -> {
                    field.append('"'); i++
                }
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == ',' -> endField()
                !inQuotes && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++
                    endRow()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    fun escape(value: String?): String {
        val v = value.orEmpty()
        return if (v.contains(',') || v.contains('"') || v.contains('\n') || v.contains('\r')) {
            "\"" + v.replace("\"", "\"\"") + "\""
        } else v
    }

    fun serialize(headers: List<String>, rows: List<List<String?>>): String {
        val sb = StringBuilder()
        sb.append(headers.joinToString(",") { escape(it) }).append("\r\n")
        for (r in rows) {
            sb.append(r.joinToString(",") { escape(it) }).append("\r\n")
        }
        return sb.toString()
    }

    fun headerMap(headers: List<String>, row: List<String>): Map<String, String> {
        val map = linkedMapOf<String, String>()
        headers.forEachIndexed { idx, h ->
            map[h.trim().lowercase()] = row.getOrElse(idx) { "" }.trim()
        }
        return map
    }
}
