package com.jnuspro.kasir.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Sel tebal (judul / total). */
data class Bold(val value: Any?)

/** Sel tanggal-jam: epoch millis waktu lokal, ditampilkan sebagai tanggal Excel. */
data class DateCell(val millis: Long)

/**
 * Penulis file Excel .xlsx minimal (Office Open XML) tanpa pustaka luar, agar APK tetap kecil.
 * Mendukung teks, angka (format ribuan), tanggal, huruf tebal, lebar kolom, dan baris judul beku.
 */
class XlsxWriter {
    private class Sheet(val name: String, val widths: List<Int>, val rows: List<List<Any?>>, val freezeRow: Int)
    private val sheets = mutableListOf<Sheet>()

    fun sheet(name: String, widths: List<Int>, rows: List<List<Any?>>, freezeRow: Int = 1) {
        val clean = name.replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(31)
        sheets += Sheet(clean, widths, rows, freezeRow)
    }

    fun write(out: OutputStream) {
        ZipOutputStream(out).use { z ->
            fun put(path: String, xml: String) { z.putNextEntry(ZipEntry(path)); z.write(xml.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""")
                append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
                append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
                sheets.indices.forEach { append("""<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""") }
                append("</Types>")
            })
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
                sheets.forEachIndexed { i, s -> append("""<sheet name="${esc(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
                append("</sheets></workbook>")
            })
            put("xl/_rels/workbook.xml.rels", buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                sheets.indices.forEach { append("""<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""") }
                append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            })
            put("xl/styles.xml", STYLES)
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s)) }
        }
    }

    private fun sheetXml(s: Sheet) = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (s.freezeRow > 0) append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="${s.freezeRow}" topLeftCell="A${s.freezeRow + 1}" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        if (s.widths.isNotEmpty()) {
            append("<cols>")
            s.widths.forEachIndexed { i, w -> append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
            append("</cols>")
        }
        append("<sheetData>")
        s.rows.forEachIndexed { r, row ->
            append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, v -> cell(this, colName(c) + (r + 1), v, r < s.freezeRow) }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun cell(sb: StringBuilder, ref: String, value: Any?, header: Boolean) {
        var v = value
        var bold = header
        if (v is Bold) { bold = true; v = v.value }
        when (v) {
            null -> {}
            is Number -> {
                val d = v.toDouble()
                val integral = d == Math.rint(d) && !d.isInfinite()
                val style = when { bold && integral -> 4; bold -> 5; integral -> 2; else -> 3 }
                val txt = if (integral) d.toLong().toString() else "%.4f".format(java.util.Locale.US, d).trimEnd('0').trimEnd('.')
                sb.append("""<c r="$ref" s="$style"><v>$txt</v></c>""")
            }
            is DateCell -> sb.append("""<c r="$ref" s="6"><v>${excelDate(v.millis)}</v></c>""")
            else -> sb.append("""<c r="$ref" t="inlineStr" s="${if (bold) 1 else 0}"><is><t xml:space="preserve">${esc(v.toString())}</t></is></c>""")
        }
    }

    companion object {
        fun colName(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }; return sb.toString() }

        fun esc(t: String) = buildString {
            t.forEach { ch ->
                when {
                    ch == '&' -> append("&amp;"); ch == '<' -> append("&lt;"); ch == '>' -> append("&gt;"); ch == '"' -> append("&quot;")
                    ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> {}
                    else -> append(ch)
                }
            }
        }

        /** Nomor seri tanggal Excel (1900) dalam zona waktu lokal. */
        fun excelDate(ms: Long): String {
            val local = ms + java.util.TimeZone.getDefault().getOffset(ms)
            val serial = local / 86_400_000.0 + 25569.0
            return "%.6f".format(java.util.Locale.US, serial)
        }

        // 0 biasa, 1 tebal+isian, 2 #,##0, 3 #,##0.00, 4 tebal #,##0, 5 tebal #,##0.00, 6 tanggal-jam
        private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="dd/mm/yyyy hh:mm"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF6E7DF"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="7"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="3" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="4" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="3" fontId="1" fillId="2" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/><xf numFmtId="4" fontId="1" fillId="2" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
    }
}
